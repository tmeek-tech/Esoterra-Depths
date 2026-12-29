package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * A Pitchblende Hollow in the Ash Hollows, the Wasteland's refuge (0.48.6; Taran, 2026-12-29: "Can you please move the
 * Pitchblende Hollow to the Ash Hollows in the wasteland?"; before that in the Deep Gardens and, first, the Blue Reaches):
 * one room to each {@link #CELL} by {@link #CELL} blocks, hollowed out round a meeting of the refuge's own quiet tunnels, so
 * those are its doorways, and round a pool sunk in the middle.
 *
 * <p>The ash lies round it ({@link #ash}; 0.48.8, Taran, 2026-12-29: "Can you make it so that every ash hollow is guaranteed
 * one reactor pool? I think it makes sense because the pool explains why there's no plant life growing there."): the reactor
 * is chosen first and the refuge is the ground it has killed, one patch in one piece round each. Before, the ash was a noise
 * of its own, and three patches in four had no pool.
 *
 * <p>Where it lies is a pure function of the seed. It reads only the tunnels' sheets, never a column of
 * {@link WastelandField}, whose ash, block pass, fluids and biomes ask for it. It lies on a sheet between the lowest, which has
 * the lava pools and the ways into the Galleries, and the rows under the Deep Gardens that the vents' throats come out in
 * ({@link GardensExits}), so nothing over it or under it has to give way.
 *
 * <p>Rows are the world's.
 */
public final class PitchblendeHollow implements ElementDecor.Room {
    static final int CELL = 500;
    /** How far into the rock its own stone reaches, and how far from its rim anything of it can be. */
    static final double SKIN = 9, PAD = 14;
    /** Places tried in a cell, the search ending at the first as good as {@link #GOOD}. */
    private static final int TRIES = 900;
    private static final double GOOD = 3.5;
    /** Its middle's least distance from its cell's sides: two of them never lie nearer than twice that. */
    private static final double MARGIN = 78;
    /** How far the ash reaches from its middle, how much of that its edge wanders, and the Wasteland kept between two patches. */
    private static final double ASH_MIN = 60, ASH_MAX = 98, ASH_WANDER = 0.55, ASH_APART = 14;
    /** How fast the ash's climate falls a block, about as fast as the noise it was before (WastelandField#ashClimate). */
    private static final double ASH_SLOPE = 0.045;
    /** Rock kept over its vault, under the tunnels of the next sheet, and under its pool, over those of the last. */
    private static final double OVER = 5.5, UNDER = 6;

    final WastelandField field;
    /** The sheet of tunnels it lies on. */
    final int k;
    final double x, z, rx, rz, cos, sin, h, lakeE;
    /** The first row over the water; the pool's bed at its deepest is {@link #DEEP} under it. */
    final int lakeRow;
    static final double DEEP = 4.4;
    private final long hash;
    private final double ashR;
    private final Perlin edge, ore, rough, patch, ashEdge;

    private PitchblendeHollow(WastelandField field, long hash, int k, double x, double z, double[] s, int lakeRow) {
        this.field = field;
        this.hash = hash;
        this.k = k;
        this.x = x;
        this.z = z;
        this.rx = s[0];
        this.rz = s[1];
        this.cos = Math.cos(s[2]);
        this.sin = Math.sin(s[2]);
        this.h = s[3];
        this.lakeE = s[4];
        this.lakeRow = lakeRow;
        edge = new Perlin(Hashing.mix(hash, 71, 0, 0));
        ore = new Perlin(Hashing.mix(hash, 72, 0, 0));
        rough = new Perlin(Hashing.mix(hash, 73, 0, 0));
        patch = new Perlin(Hashing.mix(hash, 74, 0, 0));
        ashEdge = new Perlin(Hashing.mix(hash, 75, 0, 0));
        ashR = r(hash, 8, ASH_MIN, ASH_MAX);
    }

    // ------------------------------------------------------------------------------------------------ where they lie
    /** The hollow of a cell, or null where none fits, which leaves the cell without ash too. */
    static PitchblendeHollow of(WastelandField f, int cx, int cz) {
        long seed = Hashing.mix(f.seed, 0x70697463L, cx, cz);
        WastelandSheets.Cells c = new WastelandSheets.Cells();
        // clear of the rows the Galleries share, and of those the vents' throats come out in
        int low = f.bot + Join.REACH + 1, high = f.base.shape.bottom(Terrain.GARDENS) - GardensExits.E_OFF - 1;
        PitchblendeHollow best = null;
        double least = 1e9;
        for (int i = 0; i < TRIES && least > GOOD; i++) {
            long h = Hashing.mix(seed, i, 0, 0);
            double rx = r(h, 1, 22, 33), rz = rx * r(h, 2, 0.74, 0.9);
            double x = cx * CELL + r(h, 4, MARGIN, CELL - MARGIN), z = cz * CELL + r(h, 5, MARGIN, CELL - MARGIN);
            double turn = r(h, 3, 0, Math.PI), cos = Math.cos(turn), sin = Math.sin(turn);
            for (int k = 1; k < f.sheets - 1; k++) {
                double lo = 1e9, hi = -1e9, over = 1e9, under = 1e9;
                for (int q = 0; q < 24; q++) {
                    double a = q * 2.399963, e = Math.sqrt((q + 0.5) / 24);
                    int px = at(x, a, e, rx, rz, cos, -sin), pz = at(z, a, e, rx, rz, sin, cos);
                    double here = f.sheetFloor(k, px, pz);
                    lo = Math.min(lo, here);
                    hi = Math.max(hi, here);
                    over = Math.min(over, f.sheetFloor(k + 1, px, pz));
                    under = Math.min(under, here - f.sheetFloor(k - 1, px, pz));
                }
                int lake = (int) Math.floor(lo);
                double tall = Math.min(r(h, 6, 18, 23) * (0.5 + rx / 66), over - OVER - lake);
                if (hi - lo > 7.5 || tall < 13 || under < 17 || lake - DEEP - UNDER < low || lake + tall + 4 > high) continue;
                // the tunnels that come to its rim and lead on
                int doors = 0, way = 0;
                boolean was = false, first = false;
                for (int q = 0; q < 40; q++) {
                    double a = q * Math.PI / 20;
                    boolean open = true;
                    for (double e = 0.96; e < 1.3 && open; e += 0.1)
                        open = tunnel(f, c, k, at(x, a, e, rx, rz, cos, -sin), at(z, a, e, rx, rz, sin, cos));
                    if (open) way++;
                    if (open && !was) doors++;
                    if (q == 0) first = open;
                    was = open;
                }
                if (was && first) doors--;
                if (doors < 2 || way > 20) continue;
                double bad = 0.7 * (hi - lo) + 0.35 * Math.max(0, 20 - tall) + (doors > 2 ? 0 : 1.5) + 0.1 * Math.abs(way - 8);
                if (bad >= least) continue;
                least = bad;
                best = new PitchblendeHollow(f, h, k, x, z, new double[]{rx, rz, turn, tall, r(h, 7, 0.42, 0.5)}, lake);
            }
        }
        return best;
    }

    /**
     * How far inside the ash round it a place lies, in the climate's measure: 0.5 on the ash's edge. The edge is a line
     * that wanders with the way one looks from the middle, so the ash is always one piece with the pool in it.
     */
    double ash(double px, double pz) {
        double dx = px + 0.5 - x, dz = pz + 0.5 - z, d = Math.sqrt(dx * dx + dz * dz), u = d < 1e-6 ? 0 : dx / d, v = d < 1e-6 ? 0 : dz / d;
        double wander = ashEdge.noise2(u * 1.3 + 7, v * 1.3) + 0.45 * ashEdge.noise2(u * 3.4 + 40, v * 3.4) + 0.2 * ashEdge.noise2(u * 8 + 90, v * 8);
        double edge = Math.max(ashR * (1 + ASH_WANDER * wander), rx * 1.2 + PAD);
        return 0.5 + ASH_SLOPE * (edge - d);
    }

    /** The ash's climate at a place among the hollows round it: that of the nearest, with some Wasteland left before the next one's. */
    static double ash(PitchblendeHollow[] near, double px, double pz) {
        PitchblendeHollow own = null, next = null;
        double d1 = 1e18, d2 = 1e18;
        for (PitchblendeHollow h : near) {
            if (h == null) continue;
            double dx = px + 0.5 - h.x, dz = pz + 0.5 - h.z, d = dx * dx + dz * dz;
            if (d < d1) { d2 = d1; next = own; d1 = d; own = h; }
            else if (d < d2) { d2 = d; next = h; }
        }
        if (own == null) return -9;
        double at = own.ash(px, pz);
        if (next == null) return at;
        // how far from the line halfway between the two
        double off = (d2 - d1) / (2 * Math.hypot(own.x - next.x, own.z - next.z));
        return Math.min(at, 0.5 + ASH_SLOPE * (off - ASH_APART));
    }

    /** Whether a tunnel of sheet k runs through a column: its line is nearer than the narrowest of the ash's tunnels is wide. */
    private static boolean tunnel(WastelandField f, WastelandSheets.Cells c, int k, int px, int pz) {
        f.sh.cells(c, k, px + f.sh.warpX(px, pz), pz + f.sh.warpZ(px, pz));
        return c.out[0] < 3;
    }

    private static int at(double mid, double a, double e, double rx, double rz, double cu, double cv) {
        return (int) Math.floor(mid + Math.cos(a) * e * rx * cu + Math.sin(a) * e * rz * cv);
    }

    private static double r(long h, int n, double lo, double hi) { return Hashing.range(Hashing.mix(h, n, 0, 0), lo, hi); }

    // ------------------------------------------------------------------------------------------------ its shape
    /** 0 in the middle, 1 at the rim, whose line wanders. */
    @Override
    public double e(double px, double pz) {
        double dx = px + 0.5 - x, dz = pz + 0.5 - z, u = (dx * cos + dz * sin) / rx, v = (-dx * sin + dz * cos) / rz, q = Math.sqrt(u * u + v * v);
        return q < 1e-6 || q > 2 ? q : q * (1 + 0.13 * edge.fbm2(px / 17.0, pz / 17.0, 2) + 0.05 * edge.noise2(px / 5.0 + 90, pz / 5.0));
    }

    /** What the block pass keeps of it over one column. */
    static final class Col {
        PitchblendeHollow of;
        /** {@link #e} there, and the heights of its floor and its ceiling. */
        double e, floor, ceil;
    }

    /** Fills {@code c} for a column where its sheet's floor lies at {@code sheet} and the next one's at {@code next}. */
    void column(Col c, int px, int pz, double sheet, double next) {
        c.of = this;
        c.e = e(px, pz);
        c.floor = floorAt(Math.min(c.e, 1), sheet, px, pz);
        double vault = c.e >= 1 ? 0 : Math.sqrt(1 - c.e * c.e * c.e);
        double up = lakeRow + 5 + (h - 5) * vault + 2.6 * rough.noise2(px / 9.0, pz / 9.0) * vault + 1.2 * rough.noise2(px / 3.5 + 50, pz / 3.5);
        c.ceil = Math.max(Math.min(up, next - OVER), c.e < 1 ? c.floor + 5 : -1e9);
    }

    /** How far a block lies into the rock from the room, negative inside it. */
    double depth(Col c, int row) {
        double out = (c.e - 1) * rz, v = Math.max(row - c.ceil, c.floor - row);
        return out > 0 && v > 0 ? Math.hypot(out, v) : Math.max(out, v);
    }

    /** The floor's height over a column: its sheet's own, sunk in the middle for the pool. A block is rock whose row is under it. */
    private double floorAt(double e, double sheet, double px, double pz) {
        double le = lakeE + 0.05 * rough.noise2(px / 11.0 + 20, pz / 11.0);
        // the shore is level with the water's top, so a swimmer steps straight out
        if (e < le) return lakeRow - DEEP + (DEEP - 1.2) * (e / le) * (e / le);
        double t = Math.max(0, Math.min(1, (e - 0.8) / 0.2)), over = Math.max(0, sheet - lakeRow) * Math.min(1, (e - le) / 0.25);
        return (lakeRow + over) * (1 - t) + sheet * t;
    }

    /** The block pass's density {@code d} at a row with the room cut out of it: over 0 is rock. */
    double cut(Col c, int row, double d) {
        if (c.e >= 1 || row > c.ceil || row < c.floor - UNDER) return d;
        // the floor holds whatever was hollow under it, and the pool's rim its water
        return row < c.floor ? Math.max(d, 1) : Math.min(d, -1);
    }

    /** Whether an open block of a column holds the pool's water. */
    boolean water(Col c, int row) { return row < lakeRow && row >= c.floor && c.e < 0.7; }

    /**
     * The stone {@code d} blocks into its walls: bold lumps of the black ore rimmed in orange and yellow, in the tuff and
     * smooth basalt of the ash round it; null for what was there.
     */
    Rock stone(double d, int px, int row, int pz) {
        if (d > SKIN + 3) return null;
        double w = d + 2.6 * rough.noise3(px * 0.07, row * 0.09, pz * 0.07), p = ore.noise3(px * 0.085, row * 0.1, pz * 0.085);
        if (w < SKIN && p > 0.12) return Rock.PITCHBLENDE;
        if (d < 2.5 && p > 0.035) return Rock.GUMMITE;
        if (w > 7) return null;
        return patch.noise3(px * 0.06, row * 0.08, pz * 0.06) > 0.2 ? Rock.SMOOTH_BASALT : Rock.TUFF;
    }

    // ------------------------------------------------------------------------------------------------ for its decor
    @Override public long hash() { return hash; }
    @Override public double x() { return x; }
    @Override public double z() { return z; }
    @Override public double rx() { return rx; }
    @Override public double rz() { return rz; }
    @Override public double cos() { return cos; }
    @Override public double sin() { return sin; }
    @Override public double R() { return rx * 1.2; }
    @Override public double tall() { return h; }
    @Override public double floor() { return lakeRow; }
    @Override public int low() { return lakeRow - 9; }
    @Override public int high() { return (int) (lakeRow + h + 7); }
    // by the blocks the field makes, so nothing hangs where a tunnel has taken its wall
    @Override public double wallDepth(int px, int py, int pz) { return field.fineBlocks(px, py, pz, field.density(px, py, pz)); }

    /** The tunnels' floors that lead in and a way round the pool are walked on. */
    @Override
    public boolean onWalk(int px, int py, int pz) {
        double e = e(px, pz);
        return e > 0.8 && field.inTunnel(k, px, pz) || Math.abs(e - lakeE - 0.17) < 0.07;
    }

    /** The room kept for walking: over the floor inside, and as high as a doorway where one is. */
    @Override
    public boolean inWay(int px, int py, int pz) {
        double e = e(px, pz), over = py - lakeRow;
        if (e >= 0.86) return over < 12 && field.inTunnel(k, px, pz);
        return over < 8 && over > -DEEP - 1;
    }

    @Override public boolean inRoom(int px, int py, int pz) { return inWay(px, py, pz); }

    /** Spots on its shore to stand on, {x, feet y, z}. */
    List<double[]> shore() {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4, off = lakeE + 0.17;
            // the rim's line wanders: out or in along the ray to the way round the pool
            for (int n = 0; n < 6; n++) off += lakeE + 0.17 - e(at(x, a, off, rx, rz, cos, -sin), at(z, a, off, rx, rz, sin, cos));
            int px = at(x, a, off, rx, rz, cos, -sin), pz = at(z, a, off, rx, rz, sin, cos);
            out.add(new double[]{px + 0.5, Math.ceil(floorAt(e(px, pz), field.sheetFloor(k, px, pz), px, pz)), pz + 0.5});
        }
        return out;
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "Pitchblende Hollow at %.0f %.0f, sheet %d of %d, %.0f by %.0f and %.0f tall, water's top y %d", x, z, k, field.sheets, 2 * rx, 2 * rz, h, lakeRow - 1);
    }
}
