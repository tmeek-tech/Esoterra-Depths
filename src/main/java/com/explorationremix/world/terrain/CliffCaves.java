package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * The hillsides' ways into the caves (0.45.9; Taran, 25 Dec 2026: "Can you build all three of those cave entrance ideas
 * please?", the first of them: cave mouths in the peaks, snowy slopes, windswept hills and ice spikes, with rock arches, scree
 * slopes and ice caves). A forest's way in is a sunken lane and a plain's is a pit, but a mountain is walked into from the
 * side: the cave opens in the face of a cliff, at the foot of it, level with the ground in front. Since 0.48.1 the steep hills of
 * every other land are walked into the same way (Taran, 28 Dec 2026: "It would also feel better if most of the cave entrances were
 * gathered together in hilly and mountainous regions."), and most of the ways in are these.
 *
 * <p><b>Where.</b> In the best faces of rock of each {@link #SQUARE}-block square: ground that climbs hard within a dozen blocks,
 * with open land before it. A square of gentle slopes has none. In the hills' cave country ({@link CaveCountry}) a square has up to
 * {@link #MOST} of them within sight of each other, the largest in its best face and smaller ones beside it, and away from it a
 * hillside has one now and then; where the ways in are not gathered each square of the bare mountains has one at most, as up to
 * 0.48.0. What the shapes know of the ground is an estimate that lies up to a dozen blocks off on a hillside, so the place is picked
 * by the estimate and then set down on the pack's own rock ({@link #land}).
 *
 * <p><b>The way in.</b> Behind the mouth a passage runs level for a while, narrows, and then bends down or up on a slope that
 * can be walked to the nearest tunnel of the warrens, and ends on its middle line: no cave here is a dead end. Where no tunnel
 * can be reached under enough rock there is no cave.
 *
 * <p><b>The mouth</b> is a cleft, a round arch or a low wide shelter, as high as its cliff bears; its walls and its brow are
 * broken along the beds of the rock. It lies at the back of a <b>hollow</b> worn into the hillside ({@link #hollow}, 0.48.9;
 * Taran: "I think that they still look like placed features rather than part of the landscape"): where the rock over the way in
 * is too thin to hold it has come down, and the sides have slid back, sheer beside the mouth and ever softer out before it, with
 * rubble at their feet. The hollow is only ever cut into the hill, and its rim runs over into the land's own ground, so nothing
 * stands on the turf; until then fans of added rock lay before the mouths and the way in was a trench. In the bare mountains a
 * <b>rock arch</b> stands before some ({@link Arch}), and where a cave's roof has fallen in behind its brow the brow is left as
 * one ({@link Shaft}). In cold lands most are <b>ice caves</b>: sheets of ice hang down their walls as far as the cold reaches
 * in ({@link #skin}).
 *
 * <p>Everything is a pure function of the seed and the land, so each chunk makes its own part of a cave, whichever comes first.
 * The rock an arch adds is asked for by {@code UpperSeal} ({@link #rock}), and lies inside {@link UpperShapes#top}.
 */
public final class CliffCaves {
    /** Each square this wide holds at most {@link #MOST} caves, their mouths {@link #APART} blocks or more from each other. */
    static final int SQUARE = 144, MOST = 6;
    static final double APART = 26;
    /** How many faces of rock a square tries for each of its caves. */
    private static final int TRIES = 6;
    /** How far inside its square a mouth lies at least, and how far apart the spots tried lie. */
    private static final int MARGIN = 12, GRID = 6;
    /** How far a cave reaches from its mouth across the ground, at most: its passage, and room for its distance to fade out. */
    static final int REACH = 98;
    /** The passage's middle line starts this far out in front of the mouth, and has a point this often. */
    private static final double FRONT = 16, STEP = 1.5;
    /** How far before its mouth the land lies that it opens on, in blocks. */
    private static final double BEFORE = 9;
    /** How far in past the brow the passage's floor stays level, and the steepest it climbs or falls after that (blocks per block). */
    private static final double PORCH = 3, CLIMB = 0.55;
    /** How far in from the brow a tunnel of the warrens is looked for. */
    private static final int NEAREST = 12, FARTHEST = 58;
    /** How far into the hill a hollow may reach at most, from its mouth's floor to its brow. */
    private static final int DEEPEST = 14;
    /** How far to the sides of its mouth's walls a hollow is looked at, and how far over its brow. */
    private static final double ASIDE = 22, BEHIND = 12;
    /** How far out before the mouth the hollow's floor starts to climb to land that lies higher, and how steeply. */
    private static final double APRON = 4, RAMP = 0.45;
    /** Rock kept over the passage behind its brow, and the least height it is left with under that. */
    private static final double COVER = 4, LOWEST = 3.6;
    /** How far over the land what must be open to the sky is cut (the land's own rock may stand higher than looked for). */
    private static final double SKY = 14;
    /** What {@link #skin} says a block at a cave's edge is: the land's rock, ice, the blue heart of a flow of it, or snow. */
    public static final int ROCK = 0, ICE = 1, BLUE_ICE = 2, SNOW = 3;
    /** How far a flow of ice stands out from the wall it runs down, in blocks. */
    private static final double ICE_THICK = 1.1;
    /** How steeply the rubble at the foot of a hollow's sides lies (blocks up per block across). */
    private static final double TALUS = 0.62;
    /** How steeply a bed of rock stands in a hollow's side, and how far back the turf over it has slumped for each block it lies up. */
    private static final double SHEER = 6.5, SLUMP = 1.15;
    /** How far a bed stands out from the others or lies back at most: at the size of a block that is what breaks a wall up along them. */
    private static final double JUT = 0.95;

    private final UpperShapes shapes;
    private final Overhead overhead;
    private final long seed;
    private final Perlin lumpN, grainN, bedN, lineN;

    private final SharedTable<Cave[]> caves = new SharedTable<>(12);
    /** Per thread: the caves in reach of each 4x4 cell, direct-mapped by cell (as the sinkholes'). */
    private static final int CELL_BITS = 10;
    private static final Cave[] NONE = new Cave[0];
    private final ThreadLocal<long[]> cellKeys = ThreadLocal.withInitial(() -> {
        long[] a = new long[1 << CELL_BITS];
        java.util.Arrays.fill(a, Long.MIN_VALUE);
        return a;
    });
    private final ThreadLocal<Cave[][]> cellCaves = ThreadLocal.withInitial(() -> new Cave[1 << CELL_BITS][]);

    CliffCaves(UpperShapes shapes, long s) {
        this.shapes = shapes;
        this.overhead = shapes.overhead;
        this.seed = Hashing.mix(s, 0xC11F, 0xCA, 0xE5);
        lumpN = UpperShapes.noise(s, 90);
        grainN = UpperShapes.noise(s, 91);
        bedN = UpperShapes.noise(s, 92);
        lineN = UpperShapes.noise(s, 93);
    }

    // ================================================================================================ the cave

    /** One cave: made from its square, the same on every thread, never changed after. */
    static final class Cave {
        /** The hash its traits are drawn from. */
        final long key;
        /** The middle of its mouth, at the foot of the cliff, and the way in from there (a unit vector). */
        final double x, z, ix, iz;
        /** The height of its floor at the mouth: the air over it starts here. */
        final double floor;
        /** The mouth's half width and height, and how large it is for its cliff (1 the largest; those beside it less). */
        double wide, high, size = 1;
        /** How square its outline is across and up: 1 a gable, 2 round, 4 nearly a box. */
        double across, up;
        /** Under cold skies; how much of its walls lies under ice (0 none, 1 most), and how far in the last of it lies. */
        boolean cold;
        double ice, frozen;
        /**
         * The passage's middle line, a point each {@link #STEP} blocks from {@link #FRONT} blocks before the mouth: where it
         * runs, its floor, its half width and its height there.
         */
        int n;
        double[] px, pz, fl, hw, hh;
        /** How far in the roof closes over the middle of the passage: the hollow before it ends there. */
        double brow;
        /** Whether it opens in the bare mountains, not in a land with soil on it. */
        boolean rocky;
        /**
         * The hollow (0.48.9): how steeply its floor climbs to the brow, how much rock over the mouth holds, how far in the rock at
         * its back stands and how round its two corners there are; how thick its beds of rock lie, how far each stands back over the
         * one under it and how they dip; then for each of its sides (left and right on the way in) how much wider than the mouth its
         * floor is, how sheer it stands (0 to 1) and how wide the rubble at its foot lies.
         */
        double climb, face, back, round, bed, step, dipX, dipZ;
        final double[] spread = new double[2], sheer = new double[2], foot = new double[2];
        Arch arch;
        Shaft shaft;
        /** The columns it reaches, all of it. */
        int x0, x1, z0, z1;

        Cave(long key, double x, double z, double ix, double iz, double floor) {
            this.key = key;
            this.x = x;
            this.z = z;
            this.ix = ix;
            this.iz = iz;
            this.floor = floor;
        }

        /** A trait of its own, 0 to 1, for each {@code k}. */
        double trait(int k) { return Hashing.unit(key, k); }

        /** The height of its floor under the brow, where the hollow's has climbed to. */
        double porch() { return floor + climb * brow; }

        /** The spot {@code s} blocks in from the mouth and {@code v} to the right of the way in. */
        double atX(double s, double v) { return x + s * ix - v * iz; }

        double atZ(double s, double v) { return z + s * iz + v * ix; }
    }

    /**
     * An arch of rock: a bent line of points, thick at its feet and thin at its crown, both feet sunk in the land. Its beds of
     * rock stand out and its underside is worn, like what is left of a wall the weather has gone through.
     */
    record Arch(double[] x, double[] y, double[] z, double[] r, double reach) {}

    /** Where a cave's roof has fallen in behind its brow, so the brow stands as an arch: an oval hole up to the sky. */
    record Shaft(double x, double z, double ux, double uz, double along, double across) {}

    // ================================================================================================ where

    /** The caves whose reach takes in the 4x4 cell (qx, qz). */
    Cave[] near(int qx, int qz) {
        long key = ((long) qx << 32) ^ (qz & 0xffffffffL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - CELL_BITS));
        long[] keys = cellKeys.get();
        Cave[][] vals = cellCaves.get();
        if (keys[slot] == key) return vals[slot];
        int x = qx << 2, z = qz << 2;
        Cave[] found = NONE;
        for (int sx = Math.floorDiv(x - REACH, SQUARE); sx <= Math.floorDiv(x + 3 + REACH, SQUARE); sx++) {
            for (int sz = Math.floorDiv(z - REACH, SQUARE); sz <= Math.floorDiv(z + 3 + REACH, SQUARE); sz++) {
                for (Cave k : square(sx, sz)) {
                    if (x + 3 < k.x0 || x > k.x1 || z + 3 < k.z0 || z > k.z1) continue;
                    found = java.util.Arrays.copyOf(found, found.length + 1);
                    found[found.length - 1] = k;
                }
            }
        }
        keys[slot] = key;
        vals[slot] = found;
        return found;
    }

    /** The caves of a square, the one in its best face of rock first. */
    Cave[] square(int sx, int sz) {
        if (!shapes.warrens) return NONE;
        long key = ((long) sx << 32) ^ (sz & 0xffffffffL);
        SharedTable.Slot<Cave[]> s = caves.find(key);
        if (s != null) return s.value();
        Cave[] k = make(sx, sz);
        caves.put(key, k);
        return k;
    }

    /** The land's estimated ground at a spot. */
    private double ground(double x, double z) { return shapes.fineGround((int) Math.floor(x), (int) Math.floor(z)); }

    /**
     * Whether a cave may open in the land at a spot: anywhere but in water, at its edge and in a swamp; in the bare mountains
     * alone where the ways in do not gather, as up to 0.48.0.
     */
    private boolean takes(int x, int z) {
        Overhead.Surface s = overhead.at(x, z);
        return !s.wet() && s.y() > overhead.seaLevel() + 6 && (shapes.country == null ? s.cover() == Overhead.Cover.MOUNTAIN : !overhead.boggy(x, z));
    }

    /** A spot a cave could open at, the way in from it, and how good its cliff is. */
    private record Spot(double x, double z, double ix, double iz, double score) {}

    /** How strongly the ways in gather at a spot, 1 everywhere where they do not. */
    private double gathers(double x, double z) { return shapes.country == null ? 1 : shapes.country.gathers(x, z); }

    /**
     * How readily a square's cave number {@code n} opens where the ways in gather this strongly ({@link CaveCountry#gathers}): in
     * hills away from cave country a square has one now and then, in cave country several.
     */
    static double share(int n, double gathers) { return n == 0 ? 1.7 * gathers + 0.02 : 1.5 * gathers - 0.2 * n; }

    private Cave[] make(int sx, int sz) {
        int x0 = sx * SQUARE, z0 = sz * SQUARE;
        long hash = Hashing.mix(seed, sx, sz, 7);
        int most = shapes.country == null ? 1 : MOST;
        double[] luck = new double[MOST];
        for (int n = 0; n < MOST; n++) luck[n] = Hashing.unit(hash, 100 + n);
        // much of the world is flat or wet: a look at a few columns first
        boolean any = false;
        for (int i = 0; i < 36 && !any; i++) {
            int x = x0 + 12 + i % 6 * 24, z = z0 + 12 + i / 6 * 24;
            any = gathers(x, z) > 0 && takes(x, z);
        }
        if (!any) return NONE;
        List<Spot> spots = new ArrayList<>();
        for (int i = MARGIN; i <= SQUARE - MARGIN; i += GRID) {
            for (int j = MARGIN; j <= SQUARE - MARGIN; j += GRID) {
                Spot s = spot(x0 + i, z0 + j);
                if (s != null) spots.add(s);
            }
        }
        spots.sort((a, b) -> Double.compare(b.score, a.score));
        // the best faces, not all of them within a few blocks of each other
        List<Spot> tried = new ArrayList<>();
        List<Cave> found = new ArrayList<>();
        for (Spot s : spots) {
            int n = found.size();
            if (n == most || tried.size() >= (most == 1 ? 10 : TRIES * (n + 1))) break;
            if (most > 1 && luck[n] >= share(n, gathers(s.x, s.z))) continue;
            boolean close = false;
            for (Spot t : tried) close |= Math.hypot(s.x - t.x, s.z - t.z) < 9;
            for (Cave k : found) close |= Math.hypot(s.x - k.x, s.z - k.z) < APART;
            if (close) continue;
            tried.add(s);
            Cave k = open(s, n == 0 ? hash : Hashing.mix(hash, n, 0, 0), found);
            if (k != null) found.add(k);
        }
        return found.isEmpty() ? NONE : found.toArray(new Cave[0]);
    }

    /** How good the estimated ground at a spot is for a mouth, or null for not at all. */
    private Spot spot(int x, int z) {
        if (!takes(x, z)) return null;
        double g = ground(x, z), gx = ground(x + 6, z) - ground(x - 6, z), gz = ground(x, z + 6) - ground(x, z - 6), gn = Math.hypot(gx, gz);
        if (gn < 4) return null;
        double ix = gx / gn, iz = gz / gn;
        double rise6 = ground(x + 6 * ix, z + 6 * iz) - g, rise12 = ground(x + 12 * ix, z + 12 * iz) - g;
        if (rise6 < 5 || rise12 < 9) return null;
        double fall6 = g - ground(x - 6 * ix, z - 6 * iz), fall12 = g - ground(x - 12 * ix, z - 12 * iz);
        double side = Math.max(Math.abs(ground(x - 7 * iz, z + 7 * ix) - g), Math.abs(ground(x + 7 * iz, z - 7 * ix) - g));
        double score = Math.min(rise6 / 6, 3) + Math.min(rise12 / 12, 2.5) - 0.8 * Math.max(0, fall6 / 6 - 0.2) - 0.5 * Math.max(0, fall12 / 12 - 0.3)
                - 0.05 * Math.max(0, side - 3);
        // the land before it: no gully it would look into
        for (int d = 8; d <= 24; d += 8) score -= 0.12 * Math.max(0, ground(x - d * ix, z - d * iz) - g - 4);
        return score > 0.9 ? new Spot(x + 0.5, z + 0.5, ix, iz, score) : null;
    }

    /**
     * About where the pack's rock ends at a column: its top block, whatever the shapes make of it (its own overhangs counted as
     * land). Without a merge it is the estimate's.
     */
    int land(int x, int z) {
        int g = (int) Math.floor(shapes.fineGround(x, z));
        if (!shapes.merging()) return g;
        int y = g + 18;
        while (y > g - 30 && shapes.packDensity(x, y, z) <= 0) y--;
        return y;
    }

    private int land(double x, double z) { return land((int) Math.floor(x), (int) Math.floor(z)); }

    // ================================================================================================ making one

    /** The cave at a spot, set down on the pack's own rock, or null where its cliff, its roof or its way on do not do. */
    private Cave open(Spot p, long hash, List<Cave> beside) {
        // the foot of the cliff on the way in: where level ground turns into the face
        int from = -10, to = 12;
        int[] g = new int[to + 14 - from + 1];
        for (int s = from; s <= to + 14; s++) g[s - from] = land(p.x + s * p.ix, p.z + s * p.iz);
        int best = Integer.MIN_VALUE;
        double most = 0;
        for (int s = from + 6; s <= to - 2; s++) {
            int here = g[s - from];
            double up = Math.min(20, g[s + 7 - from] - here) + 0.4 * Math.min(24, g[s + 13 - from] - here);
            double flat = Math.abs(here - g[s - 3 - from]) + 0.7 * Math.abs(here - g[s - 6 - from]);
            double v = up - 1.3 * flat;
            if (v > most) {
                most = v;
                best = s;
            }
        }
        if (best == Integer.MIN_VALUE || most < 8) return null;
        int foot = g[best - from], rise = g[best + 12 - from] - foot;
        if (rise < 9 || foot < overhead.seaLevel() + 5) return null;
        // nor one halfway up a wall, over the sea say: the way up to it is no steeper than a stair (0.48.1)
        int steep = 0;
        for (int d = 6; d <= 12; d += 3) if (land(p.x + (best - d) * p.ix, p.z + (best - d) * p.iz) < foot - d - 2) steep++;
        if (steep > 1) return null;
        // no cave opens into a sinkhole's side
        if (shapes.warrenAt((int) Math.floor(p.x + best * p.ix), (int) Math.floor(p.z + best * p.iz)).sNear) return null;
        Cave k = new Cave(hash, p.x + best * p.ix, p.z + best * p.iz, p.ix, p.iz, foot + 1);
        k.cold = overhead.at((int) Math.floor(k.x), (int) Math.floor(k.z)).cold();
        // its outline: a third are tall clefts, a third round arches, a third low and wide; the best face of a square has its
        // largest cave, those beside it are smaller
        double size = beside.isEmpty() ? 1 : 0.55 + 0.4 * k.trait(26), least = 0.5 + 0.5 * size;
        double kind = k.trait(1), high = size * Math.min(15, 2 + 0.46 * rise * (0.8 + 0.45 * k.trait(2)));
        if (kind < 0.36) {
            k.high = clamp(1.2 * high, 9 * least, 17);
            k.wide = 0.41 * k.high;
            k.across = 1.35;
            k.up = 1.5;
        } else if (kind < 0.72) {
            k.high = clamp(high, 7 * least, 14);
            k.wide = 0.62 * k.high;
            k.across = 2.2;
            k.up = 2.1;
        } else {
            k.high = clamp(0.7 * high, Math.max(5, 6 * least), 9);
            k.wide = clamp(1.2 * k.high, 7.2 * least, 10);
            k.across = 2.6;
            k.up = 2.8;
        }
        k.size = size;
        // rock enough on both sides of it: the cliff goes on as far as the mouth is wide
        for (int side = -1; side <= 1; side += 2) {
            int in = 0;
            for (double s = 3; s <= 12; s += 3) if (land(k.atX(s, side * (k.wide + 2)), k.atZ(s, side * (k.wide + 2))) >= k.floor + 0.35 * k.high) in++;
            if (in < 2) return null;
        }
        k.rocky = overhead.at((int) Math.floor(k.x), (int) Math.floor(k.z)).cover() == Overhead.Cover.MOUNTAIN;
        // its hollow: one side of it may be a wall of rock and the other a soft bank; more rubble lies in the mountains
        k.climb = 0.05 + 0.15 * k.trait(30);
        for (int h = 0; h < 2; h++) {
            k.spread[h] = 0.4 + (k.rocky ? 1.6 : 2.6) * k.trait(32 + h);
            k.sheer[h] = k.trait(34 + h);
            k.foot[h] = k.rocky ? 1.6 + 3.4 * k.trait(36 + h) : 1 + 1.8 * k.trait(36 + h);
        }
        // where enough rock lies over the middle of it to hold; where its hill is too low for that the mouth is lower
        double brow = -1;
        k.face = 2.2 + (1.2 + 2.6 * k.trait(31)) * size;
        for (int t = 0; t < 4 && brow < 0; t++) {
            if (t > 0) {
                k.face = Math.max(2.2, k.face - 1.2);
                k.high = Math.max(4.6, 0.88 * k.high);
                k.wide *= 0.93;
            }
            for (int s = 0; s <= DEEPEST && brow < 0; s++) if (land(k.atX(s, 0), k.atZ(s, 0)) + 1 - (k.floor + k.climb * s + k.high) >= k.face) brow = s;
        }
        if (brow < 0) return null;
        k.brow = brow;
        // the rock at its back leans in ledges, but where the hill itself is a wall: there it stands as sheer as that
        double wall = (land(k.atX(brow + 8, 0), k.atZ(brow + 8, 0)) - land(k.atX(brow - 2, 0), k.atZ(brow - 2, 0))) / 10.0, dip = 2 * Math.PI * k.trait(44);
        k.bed = 2.7 + 2 * k.trait(42);
        k.step = (0.45 + 0.7 * k.trait(43)) * clamp(1.3 - 0.55 * wall, 0.05, 1);
        k.dipX = 0.09 * k.trait(45) * Math.cos(dip);
        k.dipZ = 0.09 * k.trait(45) * Math.sin(dip);
        k.round = 3 + 4 * k.trait(46);
        k.back = back(k);
        if (k.cold) {
            k.ice = k.trait(3) < 0.75 ? 0.55 + 0.45 * k.trait(4) : 0.25;
            k.frozen = brow + 14 + 16 * k.ice;
        }
        if (!wayOn(k, beside)) return null;
        shaft(k);
        if (k.shaft == null) arch(k);
        box(k);
        return k;
    }

    /** Where the rock at the back of a cave's hollow stands: so far out from the brow that it has leant back to it at the height of the roof. */
    private static double back(Cave k) { return Math.max(-1.5, k.brow - 0.8 * k.high * (1 / SHEER + 0.8 * k.step / k.bed)); }

    /** The columns a cave reaches: its passage, its hollow and its arch, and room for its distance to fade out. */
    private static void box(Cave k) {
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (int i = 0; i < k.n; i++) {
            double r = k.hw[i] + 12;
            x0 = Math.min(x0, k.px[i] - r);
            x1 = Math.max(x1, k.px[i] + r);
            z0 = Math.min(z0, k.pz[i] - r);
            z1 = Math.max(z1, k.pz[i] + r);
        }
        for (int i = 0; i < 4; i++) {
            double u = i < 2 ? -FRONT - BEHIND : k.brow + BEHIND, v = (i % 2 == 0 ? -1 : 1) * (k.wide + ASIDE);
            x0 = Math.min(x0, k.atX(u, v));
            x1 = Math.max(x1, k.atX(u, v));
            z0 = Math.min(z0, k.atZ(u, v));
            z1 = Math.max(z1, k.atZ(u, v));
        }
        if (k.arch != null)
            for (int i = 0; i < k.arch.x.length; i++) {
                double r = k.arch.r[i] + 12;
                x0 = Math.min(x0, k.arch.x[i] - r);
                x1 = Math.max(x1, k.arch.x[i] + r);
                z0 = Math.min(z0, k.arch.z[i] - r);
                z1 = Math.max(z1, k.arch.z[i] + r);
            }
        k.x0 = (int) Math.floor(x0);
        k.x1 = (int) Math.ceil(x1);
        k.z0 = (int) Math.floor(z0);
        k.z1 = (int) Math.ceil(z1);
    }

    /** A tunnel of the warrens a cave could run to: a spot on its middle line, its floor and its size, and what the way costs. */
    private record Goal(double x, double z, double floor, double hw, double hh, double cost) {}

    /** Runs a cave's passage to the nearest tunnel of the warrens it can reach under the rock; false where there is none. */
    private boolean wayOn(Cave k, List<Cave> beside) {
        List<Goal> goals = new ArrayList<>();
        double ox = k.atX(k.brow + 1, 0), oz = k.atZ(k.brow + 1, 0), porch = k.porch();
        for (int r = NEAREST; r <= FARTHEST; r += 3) {
            for (int a = -6; a <= 6; a++) {
                double t = a * 0.2, c = Math.cos(t), s = Math.sin(t);
                double x = ox + r * (k.ix * c - k.iz * s), z = oz + r * (k.iz * c + k.ix * s);
                UpperShapes.Col w = shapes.warrenAt((int) Math.floor(x), (int) Math.floor(z));
                if (w.sNear) continue;
                for (int i = 0; i < 2; i++) {
                    if (!w.wOn[i] || w.wLine[i] > 1.5) continue;
                    double floor = w.wYc[i] - 0.6 * w.wHh[i], climb = Math.abs(floor - porch) / Math.max(4, 1.04 * r - PORCH - 4);
                    if (climb > CLIMB) continue;
                    goals.add(new Goal(x, z, floor, w.wHw[i], 1.6 * w.wHh[i], r + 30 * climb + 3 * Math.abs(a)));
                }
            }
        }
        goals.sort((a, b) -> Double.compare(a.cost, b.cost));
        for (int i = 0; i < Math.min(12, goals.size()); i++)
            // with a room on its way, or where the rock is too thin for one without; and as wide and high in places as it bears
            for (int room = k.trait(38) < 0.7 ? 1 : 0; room >= 0; room--)
                for (int swells = 1; swells >= 0; swells--) if (line(k, goals.get(i), room, swells) && clear(k, beside)) return true;
        return false;
    }

    /**
     * Whether a cave's passage keeps off those of the caves beside it: rock {@link #BETWEEN} thick between them, or one runs right
     * into the other near its end, where both come to the same tunnel.
     */
    private static boolean clear(Cave k, List<Cave> beside) {
        for (Cave o : beside)
            for (int i = 0; i < k.n - 8; i += 2)
                for (int j = 0; j < o.n - 8; j += 2) {
                    double d = Math.hypot(k.px[i] - o.px[j], k.pz[i] - o.pz[j]) - k.hw[i] - o.hw[j];
                    if (d < BETWEEN && k.fl[i] < o.fl[j] + o.hh[j] + BETWEEN && o.fl[j] < k.fl[i] + k.hh[i] + BETWEEN) return false;
                }
        return true;
    }

    private static final double BETWEEN = 3;

    /**
     * The passage's middle line from before the mouth to a goal: straight in under the brow and from there bent like a stream's,
     * {@code room} (0 or 1) with a wider and higher stretch on the way, {@code swells} (0 or 1) low wide galleries, tall clefts and
     * narrows on it rather than one even tube (0.48.9). False where rock is short over it.
     */
    private boolean line(Cave k, Goal g, int room, int swells) {
        double from = k.brow + 1, ox = k.atX(from, 0), oz = k.atZ(from, 0), span = Math.hypot(g.x - ox, g.z - oz);
        // a curve that leaves along the way in and comes to the goal from the side
        double ax = ox + 0.42 * span * k.ix, az = oz + 0.42 * span * k.iz;
        double turn = (k.trait(5) - 0.5) * 0.5 * span, dx = (g.x - ox) / span, dz = (g.z - oz) / span;
        double bx = g.x - 0.28 * span * dx - turn * dz, bz = g.z - 0.28 * span * dz + turn * dx;
        int m = 64;
        double[] cx = new double[m + 1], cz = new double[m + 1], len = new double[m + 1];
        for (int i = 0; i <= m; i++) {
            double t = i / (double) m, q = 1 - t;
            cx[i] = q * q * q * ox + 3 * q * q * t * ax + 3 * q * t * t * bx + t * t * t * g.x;
            cz[i] = q * q * q * oz + 3 * q * q * t * az + 3 * q * t * t * bz + t * t * t * g.z;
            // it wanders on the way, but for its two ends
            double w = 2.6 * UpperShapes.K2 * UpperShapes.smooth((t - 0.15) / 0.3) * UpperShapes.smooth((1 - t) / 0.25);
            cx[i] += w * lineN.noise2(cx[i] / 17, cz[i] / 17);
            cz[i] += w * lineN.noise2(cx[i] / 17 + 40, cz[i] / 17 - 40);
            if (i > 0) len[i] = len[i - 1] + Math.hypot(cx[i] - cx[i - 1], cz[i] - cz[i - 1]);
        }
        double all = from + len[m], run = len[m] - PORCH - 4, drop = g.floor - k.porch();
        if (run < 5 || Math.abs(drop) / run > CLIMB) return false;
        int out = (int) Math.round(FRONT / STEP), in = (int) Math.ceil(all / STEP);
        k.n = out + in + 1;
        k.px = new double[k.n];
        k.pz = new double[k.n];
        k.fl = new double[k.n];
        k.hw = new double[k.n];
        k.hh = new double[k.n];
        int at = 0, hollow = 0;
        // the room lies about halfway, longer than wide
        double middle = from + (0.4 + 0.25 * k.trait(39)) * len[m], reach = 5 + 4 * k.trait(40), wider = 1.4 + 2.2 * k.trait(41);
        for (int i = 0; i < k.n; i++) {
            double s = Math.min((i - out) * STEP, all);
            if (s <= from) {
                k.px[i] = k.x + s * k.ix;
                k.pz[i] = k.z + s * k.iz;
            } else {
                double l = s - from;
                while (at < m - 1 && len[at + 1] < l) at++;
                double t = clamp((l - len[at]) / Math.max(1e-6, len[at + 1] - len[at]), 0, 1);
                k.px[i] = cx[at] + t * (cx[at + 1] - cx[at]);
                k.pz[i] = cz[at] + t * (cz[at + 1] - cz[at]);
            }
            // up the hollow's floor to the brow, level under it and at the goal, on one slope between, its two bends rounded
            double t = clamp((s - from - PORCH) / run, 0, 1);
            k.fl[i] = k.floor + k.climb * clamp(s, 0, k.brow) + drop * ease(t, Math.min(0.25, 3 / run));
            // from the mouth's own size down to a passage, which swells and narrows, and at last to the tunnel's
            double deep = UpperShapes.smooth((s - k.brow - 1) / 22), end = UpperShapes.smooth((s - all + 9) / 9);
            double swell = UpperShapes.K2 * lineN.noise2(k.x * 0.37 + s / 11, k.z * 0.37), tall = UpperShapes.K2 * lineN.noise2(k.x * 0.37 + s / 13, k.z * 0.37 + 30);
            double more = room * UpperShapes.smooth(1 - Math.abs(s - middle) / reach) * deep;
            double pw = Math.min(k.wide, Math.max(1.9, 3 + (swells > 0 ? 4.2 : 1.3) * swell)) + wider * more, ph = Math.min(k.high, Math.max(4, 5.6 + (swells > 0 ? 5.2 : 1.9) * tall)) + 0.8 * wider * more;
            k.hw[i] = UpperShapes.lerp(end, UpperShapes.lerp(deep, k.wide, pw), g.hw);
            k.hh[i] = UpperShapes.lerp(end, UpperShapes.lerp(deep, k.high, ph), g.hh);
            // rock under it: no floor lies over one of the pack's own caverns, but for a hole or two
            if (s > 0 && shapes.packDensity((int) Math.floor(k.px[i]), (int) Math.floor(k.fl[i]) - 2, (int) Math.floor(k.pz[i])) <= 0 && ++hollow > 3) return false;
            if (s > k.brow + 4) {
                // rock over it, under which its roof comes down where the hill is low, and at its sides (a gully beside it would open it)
                k.hh[i] = Math.min(k.hh[i], land(k.px[i], k.pz[i]) - k.fl[i] - COVER);
                if (k.hh[i] < LOWEST) return false;
                double roof = k.fl[i] + k.hh[i] + COVER;
                double nx = -(k.pz[i] - k.pz[i - 1]) / STEP, nz = (k.px[i] - k.px[i - 1]) / STEP;
                for (int e = -1; e <= 1; e += 2) {
                    double r = e * (k.hw[i] + 1);
                    if (land(k.px[i] + r * nx, k.pz[i] + r * nz) < roof - 0.5 * k.hh[i]) return false;
                }
            }
        }
        return true;
    }

    /** 0..1 in a straight line but for its two ends, rounded over a share {@code r} of it. */
    private static double ease(double t, double r) {
        double k = 1 / (1 - r);
        if (t < r) return 0.5 * k * t * t / r;
        if (t > 1 - r) return 1 - 0.5 * k * (1 - t) * (1 - t) / r;
        return k * (t - 0.5 * r);
    }

    /** How thick the bridge of rock is that is left of a fallen roof. */
    private static final double BRIDGE = 5;

    /** Lets the roof fall in behind some mouths' brows, where it is not too thick to: the brow stays as an arch. */
    private void shaft(Cave k) {
        if (k.trait(6) > 0.42 || k.size < 0.8) return;
        double along = 3.2 + 1.8 * k.trait(7), s = k.brow + BRIDGE + along;
        double v = (k.trait(8) - 0.5) * 0.5 * k.wide;
        double x = k.atX(s, v), z = k.atZ(s, v);
        // no deeper than its walls bear, and with a bridge of rock left that is thick enough to see
        double roof = k.porch() + k.high;
        if (land(x, z) - roof > 13 || land(k.atX(k.brow + 2, 0), k.atZ(k.brow + 2, 0)) - roof < 1) return;
        k.shaft = new Shaft(x, z, k.ix, k.iz, along, k.wide * (0.6 + 0.3 * k.trait(9)));
        // the rock before it stands sheer, or little of the bridge would be left
        k.step *= 0.2;
        k.back = back(k);
    }

    /**
     * Sets an arch of rock before some mouths in the bare mountains, where the cliff is sheer: from the cliff over the way in to
     * the ground on its other side. (On a grassy hill it stood like something built, so there is none there since 0.48.9.)
     */
    private void arch(Cave k) {
        if (!k.rocky || k.trait(10) > 0.72 || k.size < 0.8 || k.brow > 7) return;
        int side = k.trait(11) < 0.5 ? -1 : 1;
        // it springs from the cliff beside the mouth, over its brow, and comes down on the far side of the way in
        double out = 7 + 4 * k.trait(12), v0 = side * (k.wide + 3), v1 = -side * (0.55 * k.wide + 2.5);
        double top = k.floor + Math.max(6.5, 0.85 * k.high) + 1.5 * k.trait(13);
        double sx = k.brow + 1.5, y0 = Math.min(land(k.atX(sx, v0), k.atZ(sx, v0)), top - 2), y1 = land(k.atX(-out, v1), k.atZ(-out, v1));
        if (y1 < k.floor - 7 || y1 > k.floor + 3 || y0 < k.floor + 0.5 * k.high) return;
        y0 -= 1;
        y1 -= 4;
        int n = 26;
        double[] x = new double[n], y = new double[n], z = new double[n], r = new double[n];
        double thick = 1.6 + 0.5 * k.trait(14);
        for (int i = 0; i < n; i++) {
            double t = i / (n - 1.0);
            // it leaps out and falls: its crown lies nearer the cliff
            double s = UpperShapes.lerp(t, sx, -out), v = UpperShapes.lerp(UpperShapes.lerp(0.5, t, UpperShapes.smooth(t)), v0, v1);
            double base = UpperShapes.lerp(t, y0, y1), hump = Math.pow(Math.sin(Math.PI * Math.pow(t, 0.85)), 0.75);
            x[i] = k.atX(s, v);
            z[i] = k.atZ(s, v);
            y[i] = base + (top - base) * hump;
            double foot = Math.pow(Math.abs(2 * t - 1), 2.5);
            r[i] = thick + 1.7 * foot + 0.35 * UpperShapes.K2 * lineN.noise2(x[i] / 5, z[i] / 5 + 9);
        }
        k.arch = new Arch(x, y, z, r, 0);
    }

    // ================================================================================================ its shape

    /** What a cave makes of one column ({@code next}: what another cave near makes of it). */
    public static final class At {
        Cave cave;
        /** How far in along the passage the column lies (under 0 before the mouth) and how far to the side of its middle line. */
        double in, side;
        /** The passage there: its floor, half width and height, and how square its outline is across and up. */
        double floor, wide, high, across, up;
        /** The height the land's own rock ends at, or NaN past the parts that lie near the open. */
        double land = Double.NaN;
        /**
         * The hollow before the mouth: the height it cuts the hill down to at the column, NaN far off it; how far outside its rim
         * the column lies, in blocks along the ground and under 0 within it; how far out from the foot of its side it lies and how
         * high the ground lies there under that; how much of its side is rock that stands in beds and not a bank of soil (0 to 1), how
         * steep the bank is, and how much of the turf over the rock has slumped; and how high the rubble at the foot of its sides
         * lies over its floor.
         */
        double cut = Double.NaN, past = UpperShapes.SOLID, out, foot, rock, soft, lip, talus;
        /** The beds its side stands in: the heights they end at, how far each stands back over the one under it, and how many there are. */
        double[] ledgeY, ledgeW, juts;
        int ledges;
        /** Whether the roof is off the column: how far off that is across the ground, under 0 inside. */
        double sky = UpperShapes.SOLID;
        /** How far off the fallen roof's hole lies, and the height its side cuts the land down to. */
        double hole = UpperShapes.SOLID, sunk;
        /** The points of the arch near the column, from and to (none when from is over to). */
        int a0 = 1, a1 = 0;
        At next;

        private At() {}

        /** The heights the cave and its brow may lie between at the column. */
        public int bottom() { return (int) Math.floor(floor) - 4; }

        public int top() { return (int) Math.ceil(floor + high + 4); }

        /** How far in along the cave's passage the column lies, under 0 before its mouth, and how far to a side of its middle line. */
        public double in() { return in; }

        public double side() { return side; }

        /** The passage's floor there, its half width and its height. */
        public double floor() { return floor; }

        public double wide() { return wide; }

        public double high() { return high; }

        /** How far in its roof closes over the passage. */
        public double brow() { return cave.brow; }

        /** How far out from the mouth or the rim of its hollow the column lies, in blocks along the ground; under 0 in the way in. */
        public double out() { return CliffCaves.out(this); }

        /** Whether the hill is cut down there ({@link CliffCaves#ground}), and how much of what stands there is sheer rock, 0 to 1. */
        public boolean hollowed() { return underSky(this); }

        public double sheer() { return out < 0 || past > 0 && past < UpperShapes.SOLID ? 0 : rock; }

        /** How high the rubble at the foot of a hollow's side lies there, 0 for none. */
        public double talus() { return cut == cut && past < 0 && out < 1 ? talus : 0; }

        /** Whether it opens in the bare mountains. */
        public boolean rocky() { return cave.rocky; }

        /** The middle of its mouth, whose land is the cave's. */
        public int mouthX() { return (int) Math.floor(cave.x); }

        public int mouthZ() { return (int) Math.floor(cave.z); }

        /** A spot on the open land before it, whose ground its hollow opens on. */
        public int beforeX() { return (int) Math.floor(cave.atX(-BEFORE, 0)); }

        public int beforeZ() { return (int) Math.floor(cave.atZ(-BEFORE, 0)); }

        /** Whether it lies under cold skies. */
        public boolean cold() { return cave.cold; }

        public At next() { return next; }
    }

    /** Works out what the caves near make of a column, and widens the heights the shapes look at in it. */
    At column(UpperShapes.Col c) {
        Cave[] list = near(c.x >> 2, c.z >> 2);
        At first = null;
        for (Cave k : list) {
            At a = at(k, c);
            if (a == null) continue;
            a.next = first;
            first = a;
        }
        return first;
    }

    private At at(Cave k, UpperShapes.Col c) {
        double x = c.x + 0.5, z = c.z + 0.5;
        if (x < k.x0 || x > k.x1 + 1 || z < k.z0 || z > k.z1 + 1) return null;
        // the nearest spot of the middle line
        double best = 1e18, side = 0;
        int at = 0;
        double part = 0;
        for (int i = 0; i + 1 < k.n; i++) {
            double ex = k.px[i + 1] - k.px[i], ez = k.pz[i + 1] - k.pz[i], l2 = ex * ex + ez * ez;
            double t = l2 < 1e-9 ? 0 : clamp(((x - k.px[i]) * ex + (z - k.pz[i]) * ez) / l2, 0, 1);
            double dx = x - k.px[i] - t * ex, dz = z - k.pz[i] - t * ez, d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                at = i;
                part = t;
                side = Math.sqrt(d) * (ex * dz - ez * dx >= 0 ? 1 : -1);
            }
        }
        At a = new At();
        a.cave = k;
        a.in = (at + part) * STEP - FRONT;
        a.side = side;
        a.floor = UpperShapes.lerp(part, k.fl[at], k.fl[at + 1]);
        a.wide = UpperShapes.lerp(part, k.hw[at], k.hw[at + 1]);
        a.high = UpperShapes.lerp(part, k.hh[at], k.hh[at + 1]);
        // the mouth's own outline gives way further in to a passage's, round for the most part, but a cleft here and flat-roofed there
        double m = UpperShapes.smooth((a.in - k.brow - 2) / 12), form = UpperShapes.K2 * lineN.noise2(k.x * 0.37 + a.in / 13, k.z * 0.37 + 60);
        a.across = UpperShapes.lerp(m, k.across, clamp(2 + 2.4 * form, 1.2, 3.6));
        a.up = UpperShapes.lerp(m, k.up, clamp(2 + 2.4 * form, 1.2, 3.6));
        double u = (x - k.x) * k.ix + (z - k.z) * k.iz, v = (z - k.z) * k.ix - (x - k.x) * k.iz;
        boolean front = u < k.brow + 16, near = Math.abs(side) < a.wide + 11;
        boolean by = u > -FRONT - BEHIND && u < k.brow + BEHIND && Math.abs(v) < k.wide + ASIDE;
        double hi = a.floor + a.high + 3;
        if (front && (near || by)) {
            a.land = land(c.x, c.z) + 1;
            if (by) hollow(a, x, z, u, v);
            if (k.arch != null) archNear(a, x, z);
            if (k.shaft != null) {
                double dx = x - k.shaft.x, dz = z - k.shaft.z, p = dx * k.shaft.ux + dz * k.shaft.uz, q = -dx * k.shaft.uz + dz * k.shaft.ux;
                double e = Math.hypot(p / k.shaft.along, q / k.shaft.across);
                a.hole = (e - 1) * Math.min(k.shaft.along, k.shaft.across);
                // its sides lie back a little too, and its rim runs over into the land
                double w = Math.max(0, a.hole);
                a.sunk = UpperShapes.smin(a.land, a.floor + 0.6 * a.high + 3.5 * w + 0.25 * w * w, 2.5);
            }
        }
        if (!near && a.cut != a.cut && a.a0 > a.a1) return null;
        if (near && front) {
            // where the roof would come out thinner than this it is off
            double yy = a.land - UpperShapes.ROOF_OPEN;
            a.sky = yy <= a.floor ? Math.abs(a.side) - a.wide : body(a, x, yy, z);
        }
        // (some way past the rim too, so the distance runs on evenly there)
        if (a.land == a.land && (near || a.past < 9)) hi = Math.max(hi, a.land + SKY);
        if (a.a0 <= a.a1) for (int i = a.a0; i <= a.a1; i++) hi = Math.max(hi, k.arch.y[i] + k.arch.r[i] + 3);
        c.lo = Math.min(c.lo, a.floor - 3);
        c.hi = Math.max(c.hi, hi);
        return a;
    }

    /**
     * The hollow a mouth lies at the back of (0.48.9), at a column {@code u} blocks in and {@code v} to the right. Its floor climbs
     * gently to the brow, and its outline is a bay in the hillside, a little wider than the mouth, round at the back and open to the
     * front. Round the mouth its sides are rock that stands in beds, each a little back from the one under it, with a ledge
     * between ({@link #stand}); out before it they lie back ever softer, as soil does. How sheer, how wide and how much rubble has
     * gathered at the foot is each side's own. It ends where the hill stands high enough over the way in to hold ({@code face}), so
     * it is never deeper than the mouth is high, and in the face of a cliff there is hardly any. At its rim the turf has slumped, so
     * the land's ground runs over into it.
     */
    private void hollow(At a, double x, double z, double u, double v) {
        Cave k = a.cave;
        int hand = v < 0 ? 0 : 1;
        double bend = UpperShapes.K2 * lumpN.noise2(x / 9.0 + 31, z / 9.0 - 17), crook = UpperShapes.K2 * grainN.noise2(x / 5.0 - 9, z / 5.0 + 9);
        // the outline of its floor: a little wider than the mouth, wandering, and wider again out before it; its corners at the back round
        double edge = k.wide + k.spread[hand] + 2.8 * bend + 1.1 * crook + 0.35 * clamp(-u, 0, 12);
        double p = Math.abs(v) - edge, q = u - k.back - 2.4 * UpperShapes.K2 * lumpN.noise2(x / 7.5 - 40, z / 7.5 + 40) - 0.8 * crook;
        double r = Math.min(k.round, 0.7 * edge), pr = p + r, qr = q + r, behind = pr <= 0 ? 1 : qr <= 0 ? 0 : qr * qr / (pr * pr + qr * qr);
        a.out = pr <= 0 || qr <= 0 ? Math.max(p, q) : Math.hypot(pr, qr) - r;
        // how sheer its side stands there
        double along = UpperShapes.smooth((u + 5) / (k.brow + 6));
        double sheer = clamp(0.1 + 0.72 * along + 0.55 * (k.sheer[hand] - 0.5) + 0.3 * UpperShapes.K2 * lineN.noise2(x / 14.0 - 21, z / 14.0 + 21) + (k.rocky ? 0.2 : 0), 0, 1);
        sheer = UpperShapes.lerp(behind, sheer, Math.max(sheer, 0.9));
        a.rock = UpperShapes.smooth((sheer - 0.28) / 0.34);
        a.soft = 0.7 + 0.9 * sheer;
        a.lip = Math.min(k.rocky ? 1 : 2.4 + 0.9 * bend, 0.3 * k.high);
        // its floor: a ramp up to the land before it where that lies higher, and rubble at the foot of the sides
        double before = Math.max(0, -u - APRON), far = Math.max(0, -u - FRONT + 2), foot = k.foot[hand] * (0.75 + 0.5 * bend);
        double base = k.floor + k.climb * clamp(u, 0, k.brow) + uneven(x, z) * UpperShapes.smooth((u + 5) / 6) + RAMP * before + 1.5 * far;
        a.talus = TALUS * clamp(a.out + foot, 0, foot + 0.5);
        a.foot = base + a.talus;
        beds(a, x, z);
        // its rim, never past where the hill stands too high over it, nor out of the columns the cave is asked for
        a.past = Math.max(Math.max(a.out - stand(a, a.land), (a.land - base - k.high - k.face - 4) / 1.5), Math.abs(v) - k.wide - ASIDE + 6);
        a.cut = a.land;
        if (a.past < 0) while (a.cut > a.foot && a.out + a.rock * lumps(x, a.cut - 0.5, z) < stand(a, a.cut - 0.5)) a.cut--;
        a.cut = Math.min(a.land, Math.max(a.cut, a.foot));
    }

    /**
     * The beds of rock a hollow's side stands in at a column. They lie at the same heights all round it, dipping a little one way,
     * so its ledges run on from column to column; each is a little thicker or thinner than the next, and the ledge between two is
     * wide in some places and gone in others.
     */
    private void beds(At a, double x, double z) {
        a.ledges = 0;
        if (a.rock <= 0 || a.land - a.foot < 3) return;
        Cave k = a.cave;
        double lies = k.dipX * (x - k.x) + k.dipZ * (z - k.z) + 1.6 * UpperShapes.K2 * lineN.noise2(x / 20.0 + 11, z / 20.0 - 11);
        int from = (int) Math.floor((a.foot - lies) / k.bed) - 1, to = (int) Math.ceil((a.land - lies) / k.bed) + 1;
        a.ledgeY = new double[to - from + 1];
        a.ledgeW = new double[to - from + 1];
        a.juts = new double[to - from + 1];
        for (int j = from; j <= to; j++) {
            double y = k.bed * (j + 0.3 * (2 * Hashing.unit(k.key, 200 + j) - 1)) + lies;
            // (none right over the rubble, nor under the turf)
            double full = UpperShapes.smooth((y - a.foot - 0.8) / 1.5) * UpperShapes.smooth((a.land - a.lip - y) / 1.5), here = UpperShapes.K2 * grainN.noise2(x / 7.0 + 13 * j, z / 7.0 - 7 * j);
            a.ledgeY[a.ledges] = y;
            a.ledgeW[a.ledges] = full * Math.max(0, k.step * (0.35 + 1.3 * Hashing.unit(k.key, 300 + j)) + 1.6 * here * Math.min(1, k.step / 0.4));
            a.juts[a.ledges++] = JUT * (2 * Hashing.unit(k.key, 400 + j) - 1 + 1.2 * here);
        }
    }

    /** How far out from its foot a hollow's side stands at a height: what lies nearer than that is open. */
    private static double stand(At a, double yy) {
        double h = Math.max(0, yy - a.foot), hard = h / SHEER, s = a.soft, jut = 0;
        for (int i = 0; i < a.ledges && yy > a.ledgeY[i]; i++) {
            hard += a.ledgeW[i];
            jut = a.juts[i];
        }
        return UpperShapes.lerp(a.rock, (Math.sqrt(s * s + 0.32 * h) - s) / 0.16, hard + jut) + SLUMP * Math.max(0, yy - (a.land - a.lip));
    }

    /** How uneven the floor of a cave and of its hollow is worn. */
    private double uneven(double x, double z) { return 0.45 * UpperShapes.K2 * grainN.noise2(x / 6.0 + 70, z / 6.0 - 70); }

    private static void archNear(At a, double x, double z) {
        Arch r = a.cave.arch;
        int from = -1, to = -2;
        for (int i = 0; i < r.x.length; i++) {
            if (Math.hypot(x - r.x[i], z - r.z[i]) > r.r[i] + 9) continue;
            if (from < 0) from = i;
            to = i;
        }
        a.a0 = Math.max(0, from);
        a.a1 = from < 0 ? -1 : to;
    }

    /** How far a height of a column lies from the passage's walls and roof, without its floor. */
    private double body(At a, double x, double yy, double z) {
        Cave k = a.cave;
        double t = Math.max(0, yy - a.floor) / a.high, q = Math.abs(a.side) / a.wide, e = a.across, f = a.up;
        double v = Math.pow(q, e) + Math.pow(t, f) - 1;
        double gx = e * Math.pow(Math.max(q, 0.02), e - 1) / a.wide, gy = f * Math.pow(Math.max(t, 0.02), f - 1) / a.high;
        double d = v / Math.max(Math.hypot(gx, gy), 0.6 / Math.max(a.wide, a.high));
        // far off the outline's own distance runs wild: never more than the way to its box
        double box = Math.hypot(Math.max(0, Math.abs(a.side) - a.wide), Math.max(0, yy - a.floor - a.high));
        if (v > 0) d = Math.min(Math.max(d, 0), box + 2.5);
        // (never far into the passage, which has to stay wide enough to walk)
        d += Math.min(0.7, rough(x, yy, z, UpperShapes.smooth((a.in - k.brow) / 5)));
        double inner = UpperShapes.smooth((a.in - k.brow - 4) / 9);
        if (inner > 0 && d > -3 && d < 9) d -= inner * alcove(x, yy, z) * UpperShapes.smooth((9 - d) / 4);
        return d + ICE_THICK * ice(a, x, yy, z);
    }

    /** How far a passage's walls and roof lie back in places past its own outline: hollows worn along the beds of the rock (0.48.9). */
    private double alcove(double x, double yy, double z) {
        return 2.4 * UpperShapes.smooth((UpperShapes.K3 * lumpN.noise3(x / 10 + 17, yy / 5.5 - 9, z / 10 - 17) - 0.08) / 0.55);
    }

    /**
     * 0..1: how thickly ice lies on the walls and the roof at a spot: flows some three blocks wide that run down them, with bare
     * rock between, from under the brow as far in as the cold reaches.
     */
    private double ice(At a, double x, double yy, double z) {
        Cave k = a.cave;
        if (k.ice <= 0 || a.in < k.brow - 3 || a.in > k.frozen) return 0;
        double fade = UpperShapes.smooth((a.in - k.brow + 3) / 4) * UpperShapes.smooth((k.frozen - a.in) / 12) * UpperShapes.smooth((a.floor + a.high + 3 - yy) / 3);
        if (fade <= 0) return 0;
        double field = UpperShapes.K3 * grainN.noise3(x / 12 - 20, yy / 16, z / 12 + 20);
        return UpperShapes.smooth((0.8 * flow(x, yy, z) + 0.7 * field - 0.75 + 1.25 * k.ice) / 0.55) * fade;
    }

    /** The flows of ice, each a tall narrow swell of the noise. */
    private double flow(double x, double yy, double z) { return UpperShapes.K3 * lumpN.noise3(x / 3.4 + 50, yy / 13, z / 3.4 - 50); }

    /**
     * What a block of rock at a cave's edge is dressed in: {@link #ICE} and {@link #BLUE_ICE} on the walls and under the roof of
     * an ice cave, {@link #SNOW} blown in over its floor ({@code floor}, open air over the block), else {@link #ROCK}.
     */
    public int skin(At a, int x, int y, int z, boolean floor) {
        double yy = y + 0.5;
        for (; a != null; a = a.next) {
            Cave k = a.cave;
            if (k.ice <= 0 || a.in < k.brow - 3 || a.in > k.frozen || Math.abs(a.side) > a.wide + 4) continue;
            if (floor && yy < a.floor + 0.4 * a.high) {
                // snow as far in as the wind takes it, more to one side; past that ice in sheets where water has stood
                double drift = UpperShapes.K2 * grainN.noise2(x / 5.0 - 33, z / 5.0 + 33);
                if (a.in < k.brow + 4 + 4 * drift) return SNOW;
                if (a.in < k.frozen - 6 && UpperShapes.K2 * lumpN.noise2(x / 6.0 + 21, z / 6.0) > 0.75 - 0.8 * k.ice) return ICE;
                return ROCK;
            }
            double ice = ice(a, x + 0.5, yy, z + 0.5);
            if (ice < 0.4) continue;
            return flow(x + 0.5, yy, z + 0.5) > 0.42 && ice > 0.7 ? BLUE_ICE : ICE;
        }
        return ROCK;
    }

    /** The walls' lumps, their grain (a share {@code fine} of it), and the beds of rock that stand out of them in ledges. */
    private double rough(double x, double yy, double z, double fine) {
        double lump = 1.25 * UpperShapes.K3 * lumpN.noise3(x / 8.5, yy / 6.5, z / 8.5), grain = fine <= 0 ? 0 : 0.55 * fine * UpperShapes.K3 * grainN.noise3(x / 3.3, yy / 3, z / 3.3);
        double bed = (0.7 + 0.8 * fine) * UpperShapes.K2 * bedN.noise2(yy / 2.3 + 0.12 * x + 0.1 * z, (x - z) / 40);
        return lump + grain + bed;
    }

    /** The lumps of a hollow's rock, which its beds are broken into (wide enough that no hole is left in it, as one shows as a pock there). */
    private double lumps(double x, double yy, double z) {
        return 1.5 * UpperShapes.K3 * lumpN.noise3(x / 6.5, yy / 5, z / 6.5) + 0.5 * UpperShapes.K3 * grainN.noise3(x / 3.6, yy / 3, z / 3.6);
    }

    /** The signed distance to the caves' open space at a height of a column: under 0 inside it. */
    public double dist(At a, int x, int y, int z) {
        double d = UpperShapes.SOLID;
        for (; a != null; a = a.next) d = Math.min(d, dist1(a, x, y, z));
        return d;
    }

    /** How far a block lies from the open space of this one of the caves near a column, whatever the next ones are (0.48.9). */
    public double own(At a, int x, int y, int z) { return dist1(a, x, y, z); }

    private double dist1(At a, int x, int y, int z) {
        double yy = y + 0.5, floor = floor(a, x, z);
        // (before the rock at its back all that is open is the hollow)
        double from = a.cave.back - 2 - a.in, d = Math.max(Math.max(body(a, x + 0.5, yy, z + 0.5), floor - yy), from);
        if (a.land == a.land) {
            if (a.sky < 0) d = Math.min(d, Math.max(Math.max(a.sky, floor - yy), from));
            else d = Math.max(d, yy - (a.land - UpperShapes.ROOF_LEAST));
            if (a.cut == a.cut && a.past < 9) {
                double h = a.out - stand(a, yy);
                if (a.rock > 0 && Math.abs(h) < 4) h += a.rock * lumps(x + 0.5, yy, z + 0.5);
                // (nothing outside its rim is touched, so no pocket is left in the turf beside it)
                d = Math.min(d, Math.max(Math.max(h, a.foot - yy), a.past));
            }
            if (a.hole < 8 && yy > a.floor + 0.5 * a.high)
                d = Math.min(d, Math.max((a.sunk - yy) / 3.6, a.sunk > a.land - 0.05 ? 0.3 * a.hole : -UpperShapes.SOLID) + 0.7 * rough(x + 0.5, yy, z + 0.5, 1));
            if (d < 0 || a.a0 <= a.a1) {
                double p = arch(a, x + 0.5, yy, z + 0.5);
                if (p < 10) d = Math.max(d, -p);
            }
        }
        return d;
    }

    /** The floor's height at a column: worn uneven, with rubble at the foot of the walls. */
    private double floor(At a, int x, int z) {
        double f = a.floor + uneven(x + 0.5, z + 0.5) * UpperShapes.smooth((a.in + 5) / 6), q = Math.abs(a.side) / a.wide, inside = UpperShapes.smooth((a.in - a.cave.brow + 2) / 5);
        f += inside * (0.7 * UpperShapes.K2 * grainN.noise2(x / 6.0 + 70, z / 6.0 - 70) + 1.3 * UpperShapes.K2 * lumpN.noise2(x / 12.0 - 35, z / 12.0 + 35));
        double rubble = 1.6 * UpperShapes.smooth((q - 0.55) / 0.5) * UpperShapes.smooth((UpperShapes.K2 * lumpN.noise2(x / 7.0, z / 7.0) + 0.25) / 0.5) * inside;
        // the hollow's own runs a little way in under the brow
        return f + Math.max(rubble, a.cut == a.cut ? a.talus * (1 - inside) : 0);
    }

    /** How far a block lies from the arch's rock, under 0 in it. */
    private double arch(At a, double x, double yy, double z) {
        if (a.a0 > a.a1) return UpperShapes.SOLID;
        Arch r = a.cave.arch;
        double best = UpperShapes.SOLID;
        for (int i = a.a0; i < Math.max(a.a0 + 1, a.a1); i++) {
            int j = Math.min(i + 1, r.x.length - 1);
            double ex = r.x[j] - r.x[i], ey = r.y[j] - r.y[i], ez = r.z[j] - r.z[i], l2 = ex * ex + ey * ey + ez * ez;
            double t = l2 < 1e-9 ? 0 : clamp(((x - r.x[i]) * ex + (yy - r.y[i]) * ey + (z - r.z[i]) * ez) / l2, 0, 1);
            double dx = x - r.x[i] - t * ex, dy = yy - r.y[i] - t * ey, dz = z - r.z[i] - t * ez;
            best = Math.min(best, Math.sqrt(dx * dx + dy * dy + dz * dz) - UpperShapes.lerp(t, r.r[i], r.r[j]));
        }
        if (best > 6) return best;
        return best + 0.45 * UpperShapes.K3 * lumpN.noise3(x / 4.5, yy / 4, z / 4.5) + 0.4 * UpperShapes.K2 * bedN.noise2(yy / 2.1 + 0.12 * x + 0.1 * z, (x - z) / 40);
    }

    /** The height the ground lies at under the open sky where a cave is cut into the land's own at a column, or NaN where none is. */
    double ground(At a) {
        double y = Double.NaN;
        for (; a != null; a = a.next) {
            if (a.land != a.land) continue;
            double here = a.hole < 0 || a.sky < 0 && a.in > -1 ? a.floor : a.cut == a.cut && a.past < 0 && a.cut < a.land - 0.5 ? a.cut : Double.NaN;
            if (here == here && !(y <= here)) y = here;
        }
        return y;
    }

    /** Whether a cave lies open to the sky over a column, cut into the land's own ground. */
    boolean open(At a) {
        for (; a != null; a = a.next) if (underSky(a)) return true;
        return false;
    }

    /** Whether more than a step of the land's own ground is gone from over a cave or its hollow at a column. */
    private static boolean underSky(At a) {
        if (a.land != a.land) return false;
        return a.cut < a.land - 1.5 && a.past < 0 || a.land - a.floor > 1.5 && (a.hole < 0 || a.sky < 0 && a.in > -1);
    }

    /** Whether the ground at height {@code top} of a column is a cave's floor under the open sky, or the foot or the side of its hollow. */
    boolean sunken(At a, int top) {
        for (; a != null; a = a.next)
            if (a.land == a.land && a.land - 1 - top > 1.5 && (underSky(a) || a.land - 1 - top > 4 && out(a) < 3)) return true;
        return false;
    }

    /** How far a column lies out from the nearest mouth and its hollow, over its brow too, or from the feet of an arch; under 0 in the way in. */
    double out(At a, int x, int z) {
        double d = UpperShapes.SOLID;
        for (; a != null; a = a.next) {
            d = Math.min(d, out(a));
            Arch r = a.cave.arch;
            for (int i = a.a0; i <= a.a1; i++) d = Math.min(d, Math.hypot(x + 0.5 - r.x[i], z + 0.5 - r.z[i]) - r.r[i]);
        }
        return d;
    }

    private static double out(At a) {
        double before = a.in < -6 ? -6 - a.in : a.in > a.cave.brow + 2 ? a.in - a.cave.brow - 2 : 0, beside = Math.abs(a.side) - a.wide;
        double mouth = before == 0 ? beside : Math.hypot(before, Math.max(0, beside));
        return Math.min(Math.min(a.hole, mouth), a.cut == a.cut && a.in > -6 ? a.past : UpperShapes.SOLID);
    }

    /** The caves whose mouths lie within {@code radius} of a spot, nearest first. */
    List<Cave> around(int x, int z, int radius) {
        List<Cave> all = new ArrayList<>();
        for (int sx = Math.floorDiv(x - radius, SQUARE); sx <= Math.floorDiv(x + radius, SQUARE); sx++)
            for (int sz = Math.floorDiv(z - radius, SQUARE); sz <= Math.floorDiv(z + radius, SQUARE); sz++)
                for (Cave k : square(sx, sz)) if (Math.hypot(k.x - x, k.z - z) <= radius) all.add(k);
        all.sort(java.util.Comparator.comparingDouble(k -> Math.hypot(k.x - x, k.z - z)));
        return all;
    }

    /** What a cave is, for the dev commands. */
    String describe(At a) {
        Cave k = a.cave;
        return String.format(java.util.Locale.ROOT, "cliff cave, mouth %.0f %.0f %.0f (%.1f by %.1f, way in %.0f degrees, brow %.0f in), %.1f in and %.1f aside, %.0f long%s%s%s", k.x,
                k.floor, k.z, 2 * k.wide, k.high, Math.toDegrees(Math.atan2(k.iz, k.ix)), k.brow, a.in, a.side, (k.n - 1) * STEP - FRONT, k.arch != null ? ", arch" : "",
                k.shaft != null ? ", fallen roof" : "", k.cold ? String.format(java.util.Locale.ROOT, ", ice %.2f", k.ice) : "");
    }

    /** True for a block of rock the caves add to the land: their arches. */
    boolean rock(At a, int x, int y, int z) {
        for (; a != null; a = a.next) if (a.land == a.land && a.a0 <= a.a1 && arch(a, x + 0.5, y + 0.5, z + 0.5) < 0) return true;
        return false;
    }

    private static double clamp(double v, double lo, double hi) { return UpperShapes.clamp(v, lo, hi); }
}
