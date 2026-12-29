package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;

import static com.explorationremix.world.terrain.GardensPlan.K;
import static com.explorationremix.world.terrain.GardensPlan.SY;

/**
 * A Pitchblende Hollow in the Deep Gardens (moved there from the Blue Reaches in 0.48.0; Taran, 2026-12-28: "Can you please
 * move the Pitchblende Hollow to the Deep Gardens?"): one room to each {@link #CELL} by {@link #CELL} blocks, hollowed out
 * where a storey of the vent field is mostly rock and some of its caves reach the edge, so that those are its doorways. It
 * lies on that storey's own floor, which is level enough there to walk in on, round a pool sunk in the middle.
 *
 * <p>Where it lies is a pure function of the seed and reads only the plan's noise, no vent decisions, so the biomes can ask
 * for it before any block is made. {@link GardensField#makeTile} lays it over the finished blocks. No vent stands in its
 * way ({@link #hits}), and it keeps clear of the ways into the layer and out of it.
 *
 * <p>Rows are the layer's, 0 its bottom.
 */
public final class GardensHollow implements ElementDecor.Room {
    static final int CELL = 600;
    /** How far into the rock its own stone reaches, and how far from its rim anything of it can be. */
    static final double SKIN = 9, PAD = 14;
    /** The storeys it may lie on, the likeliest first: those with a tall gap over them. */
    private static final int[] STOREYS = {1, 0, 2};
    /** The colours a block of plain rock carries in a hollow's walls (over {@link GardensField#C_ROCK}), and the one that makes oil water. */
    public static final int PITCHBLENDE = 1, GUMMITE = 2, TUFF = 3, WATER = 1;

    final GardensField field;
    final int k;
    final double x, z, rx, rz, cos, sin, h, lakeE;
    /** The water's top row; the pool's bed at its deepest is {@link #DEEP} under it. */
    final int lakeRow;
    static final double DEEP = 4.4;
    private final long hash;
    private final Perlin edge, ore, rough, patch;

    private GardensHollow(GardensField field, long hash, int k, double x, double z, double[] s, int lakeRow) {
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
    }

    // ------------------------------------------------------------------------------------------------ where they lie
    /** The hollow of a cell, or null where none fits. */
    static GardensHollow of(GardensField f, int cx, int cz) {
        long seed = Hashing.mix(f.plan.seed, 0x70697463L, cx, cz);
        GardensPlan.Col c = new GardensPlan.Col();
        GardensHollow best = null;
        double least = 1e9;
        for (int i = 0; i < 150; i++) {
            long h = Hashing.mix(seed, i, 0, 0);
            double size = i < 90 ? 1 : 0.85;
            double rx = r(h, 1, 27, 33) * size, rz = rx * r(h, 2, 0.74, 0.9), turn = r(h, 3, 0, Math.PI);
            double margin = rx * 1.2 + PAD, x = cx * CELL + r(h, 4, margin, CELL - margin), z = cz * CELL + r(h, 5, margin, CELL - margin);
            // the ways into the layer and the vents that lead out of it keep their ground
            if (!f.plan.gates.near(x, z, rx + 62).isEmpty() || deepNear(f.plan, x, z, rx + GardensSites.DEEP_CLEAR + 6)) continue;
            double cos = Math.cos(turn), sin = Math.sin(turn);
            for (int s = 0; s < STOREYS.length; s++) {
                int k = STOREYS[s];
                double lo = 1e9, hi = -1e9, over = 1e9;
                int in = 0, inOpen = 0;
                for (int q = 0; q < 24; q++) {
                    double a = q * 2.399963, e = Math.sqrt((q + 0.5) / 24);
                    int px = at(x, a, e, rx, rz, cos, -sin), pz = at(z, a, e, rx, rz, sin, cos);
                    f.plan.column(px, pz, c, 1 << k | 1 << k + 1, true, true);
                    lo = Math.min(lo, c.f[k]);
                    hi = Math.max(hi, c.f[k]);
                    over = Math.min(over, c.f[k + 1] - c.f[k]);
                    in++;
                    if (cave(c, k)) inOpen++;
                }
                if (hi - lo > 7 || over < 32 || lo < 13 || inOpen > 0.6 * in) continue;
                // the storey's caves at its rim, and that they lead on
                int doors = 0, way = 0;
                boolean was = false, first = false;
                for (int q = 0; q < 32; q++) {
                    double a = q * Math.PI / 16;
                    boolean open = true;
                    for (double e = 0.92; e < 1.5 && open; e += 0.08) {
                        f.plan.column(at(x, a, e, rx, rz, cos, -sin), at(z, a, e, rx, rz, sin, cos), c, 1 << k, true, true);
                        open = cave(c, k);
                    }
                    if (open) way++;
                    if (open && !was) doors++;
                    if (q == 0) first = open;
                    was = open;
                }
                if (was && first) doors--;
                if (doors < 2 || way > 17) continue;
                double bad = hi - lo + 1.5 * s + 6.0 * Math.max(0, inOpen / (double) in - 0.35) + 0.4 * Math.abs(way - 9) + (doors > 2 ? 0 : 1);
                if (bad >= least || groveBy(f.plan, k, x, z, rx)) continue;
                least = bad;
                double tall = Math.min(r(h, 6, 21, 26) * size, over - 9);
                best = new GardensHollow(f, h, k, x, z, new double[]{rx, rz, turn, tall, r(h, 7, 0.42, 0.5)}, (int) Math.floor(lo));
            }
        }
        return best;
    }

    /** Whether storey k has a cave at a column whose noise is worked out: a hall or a tunnel. */
    private static boolean cave(GardensPlan.Col c, int k) { return c.m0[k] > 0f || c.td[k] < c.tw[k]; }

    private static int at(double mid, double a, double e, double rx, double rz, double cu, double cv) {
        return (int) Math.floor(mid + Math.cos(a) * e * rx * cu + Math.sin(a) * e * rz * cv);
    }

    private static double r(long h, int n, double lo, double hi) { return Hashing.range(Hashing.mix(h, n, 0, 0), lo, hi); }

    private static boolean deepNear(GardensPlan p, double x, double z, double reach) {
        for (GardensPlan.DeepSite d : p.deepSitesNear(x - reach, z - reach, x + reach, z + reach, 0)) if (Math.hypot(d.x() - x, d.z() - z) < reach) return true;
        return false;
    }

    /** Whether a Blacklight Grove has this ground on storey k (0.48.3). */
    private static boolean groveBy(GardensPlan p, int k, double x, double z, double rx) {
        for (GardensGrove g : p.grovesNear(false, x, z, x, z, 1.2 * rx + 8)) if (g.k == k && Math.hypot(g.x - x, g.z - z) < g.R() + 1.2 * rx + 8) return true;
        return false;
    }

    /** Whether a vent would stand in it: its foot within the rim, at rows the room fills. */
    boolean hits(double vx, double vz, double foot, double lo, double hi) {
        return hi > lakeRow - 9 && lo < lakeRow + h + 8 && Math.hypot(vx - x, vz - z) < R() + foot + 3;
    }

    // ------------------------------------------------------------------------------------------------ its shape
    /** 0 in the middle, 1 at the rim, whose line wanders. */
    @Override
    public double e(double px, double pz) {
        double dx = px + 0.5 - x, dz = pz + 0.5 - z, u = (dx * cos + dz * sin) / rx, v = (-dx * sin + dz * cos) / rz, q = Math.sqrt(u * u + v * v);
        return q < 1e-6 || q > 2 ? q : q * (1 + 0.13 * edge.fbm2(px / 17.0, pz / 17.0, 2) + 0.05 * edge.noise2(px / 5.0 + 90, pz / 5.0));
    }

    /** The row its ceiling stands at over a column. */
    private double ceiling(double e, double px, double pz) {
        double vault = e >= 1 ? 0 : Math.sqrt(1 - e * e * e);
        return lakeRow + 5 + (h - 5) * vault + 2.6 * rough.noise2(px / 9.0, pz / 9.0) * vault + 1.2 * rough.noise2(px / 3.5 + 50, pz / 3.5);
    }

    /** How far a block lies into the rock from the room, negative inside it. */
    double depth(double e, double ceil, double floor, int row) {
        double out = (e - 1) * rz, up = row - ceil, down = floor - row;
        double v = Math.max(up, down);
        return out > 0 && v > 0 ? Math.hypot(out, v) : Math.max(out, v);
    }

    /** {@link #depth} by its shape alone, the floor taken as level. */
    double depth(int px, int row, int pz) {
        if (Math.abs(px - x) > R() + 20 || Math.abs(pz - z) > R() + 20) return 1e9;
        double e = e(px, pz);
        return depth(e, ceiling(e, px, pz), e < lakeE ? lakeRow - DEEP : lakeRow, row);
    }

    /** The floor's height over a column: the storey's own, sunk in the middle for the pool. A block is rock whose row is under it. */
    private double floorAt(double e, double storey, double px, double pz) {
        double le = lakeE + 0.05 * rough.noise2(px / 11.0 + 20, pz / 11.0);
        // the shore is level with the water's top, so a swimmer steps straight out
        if (e < le) return lakeRow - DEEP + (DEEP - 1.2) * (e / le) * (e / le);
        double t = Math.max(0, Math.min(1, (e - 0.8) / 0.2)), over = Math.max(0, storey - lakeRow) * Math.min(1, (e - le) / 0.25);
        return Math.max(lakeRow, lakeRow + over) * (1 - t) + storey * t;
    }

    /** The stone {@code d} blocks into its walls: bold lumps of the black ore rimmed in orange and yellow, in tuff and deepslate; -1 for what was there. */
    private int stone(double d, int px, int row, int pz) {
        double w = d + 2.6 * rough.noise3(px * 0.07, row * 0.09, pz * 0.07), p = ore.noise3(px * 0.085, row * 0.1, pz * 0.085);
        if (w < SKIN && p > 0.12) return PITCHBLENDE;
        if (d < 2.5 && p > 0.035) return GUMMITE;
        if (w > 7) return -1;
        return patch.noise3(px * 0.06, row * 0.08, pz * 0.06) > 0.2 ? 0 : TUFF;
    }

    // ------------------------------------------------------------------------------------------------ its blocks
    /** Lays it over one column of a finished tile: {@code storey} is its storey's floor there, {@code at} the column's row 0. */
    void lay(byte[] blocks, int at, int px, int pz, double storey) {
        double e = e(px, pz);
        if ((e - 1) * rz > SKIN + 3) return;
        double floor = floorAt(Math.min(e, 1), storey, px, pz), ceil = Math.max(ceiling(e, px, pz), e < 1 ? floor + 5 : -1e9);
        int lo = Math.max(1, lakeRow - 18), hi = Math.min(SY - 2, (int) (ceil + SKIN + 4));
        boolean pool = e < lakeE + 0.06 && floor < lakeRow;
        for (int row = lo; row <= hi; row++) {
            double d = depth(e, ceil, floor, row);
            if (d > SKIN + 3) continue;
            int c = blocks[at + row] & 31;
            boolean solid = GardensField.holds(c);
            if (e < 1 && d <= 0) {
                // the pool fills what is under the shore, and the shore's top block is level with it
                blocks[at + row] = (byte) (pool && row <= lakeRow - 1 ? GardensField.C_OIL | WATER << 5 : GardensField.C_AIR);
                continue;
            }
            // the floor holds whatever was hollow under it, and the pool's rim its water
            if (e < 1 && row < floor && row > floor - 6) solid = true;
            if (!solid) {
                // what grew in the caves beside it stops at its doorways
                if (c != GardensField.C_AIR && c != GardensField.C_THROAT && c != GardensField.C_OIL && d < 4) blocks[at + row] = GardensField.C_AIR;
                continue;
            }
            int s = stone(d, px, row, pz);
            if (s < 0) {
                if (GardensField.holds(c)) continue;
                s = 0;
            }
            blocks[at + row] = (byte) (GardensField.C_ROCK | s << 5);
        }
        // nothing is left hanging from a ceiling it took away, or standing on such a floor
        for (int row = hi; row >= lo; row--) if (hangs(blocks[at + row]) && !(hangs(blocks[at + row + 1]) && kind(blocks[at + row]) == kind(blocks[at + row + 1])) && !GardensField.holds(kind(blocks[at + row + 1]))) blocks[at + row] = GardensField.C_AIR;
        for (int row = lo; row <= hi + 1; row++) if (stands(blocks[at + row]) && kind(blocks[at + row]) != kind(blocks[at + row - 1]) && !GardensField.holds(kind(blocks[at + row - 1]))) blocks[at + row] = GardensField.C_AIR;
    }

    private static int kind(byte b) { return b & 31; }

    private static boolean hangs(byte b) { return kind(b) == GardensField.C_PDOWN || kind(b) == GardensField.C_THREAD; }

    private static boolean stands(byte b) {
        int c = kind(b);
        return c == GardensField.C_PUP || GardensField.plant(c) && c != GardensField.C_THREAD;
    }

    // ------------------------------------------------------------------------------------------------ for its decor
    /** The layer's bottom row as the world counts them. */
    private int bottom() { return field.bottom; }

    @Override public long hash() { return hash; }
    @Override public double x() { return x; }
    @Override public double z() { return z; }
    @Override public double rx() { return rx; }
    @Override public double rz() { return rz; }
    @Override public double cos() { return cos; }
    @Override public double sin() { return sin; }
    @Override public double R() { return rx * 1.2; }
    @Override public double tall() { return h; }
    @Override public double floor() { return bottom() + lakeRow; }
    /** The row over the pool's bed blocks: the first dry one, as a world height. */
    public double lakeY() { return bottom() + lakeRow; }
    @Override public int low() { return bottom() + lakeRow - 9; }
    @Override public int high() { return bottom() + (int) (lakeRow + h + 7); }
    @Override public double wallDepth(int px, int py, int pz) {
        // by the blocks: a taller cave beside it has taken some of its walls and its vault, and nothing may hang there
        int row = py - bottom();
        return row < 0 || row >= SY || GardensField.holds(field.packed(px, row, pz) & 31) ? 1 : -1;
    }

    /** The caves' floors that lead in and a way round the pool are walked on. */
    @Override
    public boolean onWalk(int px, int py, int pz) {
        double e = e(px, pz);
        return e > 0.8 && open(px, pz) || Math.abs(e - lakeE - 0.17) < 0.07;
    }

    /** The room kept for walking: over the floor inside, and as high as a doorway where one is. */
    @Override
    public boolean inWay(int px, int py, int pz) {
        double e = e(px, pz), over = py - bottom() - lakeRow;
        if (e >= 0.86) return over < 14 && open(px, pz);
        return over < 9 && over > -DEEP - 1;
    }

    @Override public boolean inRoom(int px, int py, int pz) { return inWay(px, py, pz); }

    private boolean open(int px, int pz) { return field.caveBit(k, px, pz); }

    /** Spots on its shore to stand on, {x, feet y, z}. */
    List<double[]> shore() {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int px = at(x, a, lakeE + 0.17, rx, rz, cos, -sin), pz = at(z, a, lakeE + 0.17, rx, rz, sin, cos);
            GardensField.PCol c = field.passB.col(px, pz);
            out.add(new double[]{px + 0.5, bottom() + Math.ceil(floorAt(e(px, pz), c.floor[k], px, pz)), pz + 0.5});
        }
        return out;
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "Pitchblende Hollow at %.0f %.0f, storey %d of %d, %.0f by %.0f, pool at row %d", x, z, k, K, 2 * rx, 2 * rz, lakeRow);
    }
}
