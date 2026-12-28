package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * The swamps' ways into the caves (0.45.9; Taran, 25 Dec 2026: "Can you build all three of those cave entrance ideas
 * please?", the second of them: flooded sinkholes, and pools under arching roots, that you dive into). A swamp's ground stands
 * in water, so a way in that lies open there floods. These are ways in that are meant to be under water.
 *
 * <p><b>What one is.</b> A deep pool in the swamp ({@link #shaft}): a hole in its bed that narrows like a funnel to a shaft some
 * six blocks across and runs down twenty blocks and more. At its foot a passage ({@link #passage}) leads under the floor of one
 * of the Root Vaults' rooms with a pool ({@link UpperShapes.Bulb}) and comes up in that pool ({@link #well}). So a dive of
 * some 35 blocks, well inside one breath, goes from the swamp to a room hung with roots, and the room's own pool is the way out.
 * About half of the pools are wide and open; over the others a tree stands on arching roots ({@link Pool#rooted}).
 *
 * <p><b>Why the water stays put.</b> Water stands at the swamp's level in the pool and at the room's in its pool, twenty blocks
 * lower, all of it still (source) blocks. The game's still water runs only sideways or down into air, so none of it moves as long
 * as every block beside or under it is water or rock. The rock round it is kept whole for {@link #SEAL} blocks
 * ({@link #seals}, for the pack's caves) and every other shape of ours stays {@link #KEEP} blocks off ({@link #keep}), but for
 * the room itself, whose air lies over the water it meets.
 *
 * <p><b>Where.</b> At most one in each {@link #SQUARE}-block square, over a room that lies under a swamp and on a side of it
 * where nothing else is in the way ({@link #fits}). Everything is a pure function of the seed and the land.
 */
public final class SwampPools {
    /** Each square this wide holds at most one pool, over a room whose middle lies in it. */
    static final int SQUARE = 112;
    /** How far a pool reaches from its room's middle across the ground, at most, with room for its distance to fade out. */
    static final int REACH = 52;
    /** How far other shapes stay off its water, and over how many blocks more they are closed. */
    static final double KEEP = 3, SOFT = 2;
    /** How far round its water the rock is kept whole against the pack's caves. */
    static final double SEAL = 3.4;
    /** How far over the land its bank is cut, where the land stands over the water. */
    private static final double SKY = 10;
    /** Rock left between the passage's roof and the floor of the room over it, and the passage's height. */
    private static final double CRUST = 3, HIGH = 4.6;
    /** The longest dive, down the shaft and along the passage (one breath lasts for about 60 blocks). */
    private static final double DIVE = 43;
    /** How far the land beside a pool may lie over its water or under it. */
    private static final int BANK = 3, SUNK = 7;
    /** How far out a pool's bank is raised, and how far from its middle the roots of its tree come down, at most. */
    private static final double BANKED = 8, FEET = 12.5;
    /** The share of the pools that stay where the ways in gather in the hills (0.48.1). */
    private static final double KEPT = 0.55;
    /** How far other trees keep off a pool with a tree of its own. */
    private static final double ROOTS = 3;

    private final UpperShapes shapes;
    private final Overhead overhead;
    private final long seed;
    private final Perlin lumpN, grainN, bedN;

    private final SharedTable<Pool> pools = new SharedTable<>(12);
    /** Per thread: the pools in reach of each 4x4 cell, direct-mapped by cell (as the sinkholes'). */
    private static final int CELL_BITS = 10;
    private static final Pool[] NONE = new Pool[0];
    private final ThreadLocal<long[]> cellKeys = ThreadLocal.withInitial(() -> {
        long[] a = new long[1 << CELL_BITS];
        java.util.Arrays.fill(a, Long.MIN_VALUE);
        return a;
    });
    private final ThreadLocal<Pool[][]> cellPools = ThreadLocal.withInitial(() -> new Pool[1 << CELL_BITS][]);

    SwampPools(UpperShapes shapes, long s) {
        this.shapes = shapes;
        this.overhead = shapes.overhead;
        this.seed = Hashing.mix(s, 0x5A3B, 0x90, 0x01);
        lumpN = UpperShapes.noise(s, 94);
        grainN = UpperShapes.noise(s, 95);
        bedN = UpperShapes.noise(s, 96);
    }

    // ================================================================================================ the pool

    /** One pool: made from its square, the same on every thread, never changed after. */
    static final class Pool {
        /** The hash its traits are drawn from. */
        final long key;
        /** The room it leads to, and the way from the room's middle to the pool (a unit vector). */
        final UpperShapes.Bulb room;
        final double ox, oz;
        /** The top block of its water in the swamp, and in the room. */
        final int water, level;
        /** Its middle at the water's surface, half its width there, how many times as long as wide it is, and the way it is long. */
        double x, z, r, stretch, lx, lz;
        /** The shaft's middle at its foot, its half width under the funnel, and how far down the funnel reaches. */
        double fx, fz, neck, funnel;
        /** The floor of the shaft and the passage, the passage's half width and its length, and the half width of the well in the room's pool. */
        double floor, wide, len, well;
        /** Whether a tree stands over it on arching roots. */
        boolean rooted;
        /** Shallow bays at its edge: the middle, half width and depth of each. */
        double[][] bays = {};
        /** The columns its tree's roots come down on. */
        int[][] feet = {};
        /** The columns it reaches, all of it. */
        int x0, x1, z0, z1;

        Pool(long key, UpperShapes.Bulb room, double ox, double oz, int water) {
            this.key = key;
            this.room = room;
            this.ox = ox;
            this.oz = oz;
            this.water = water;
            this.level = room.fl - 1;
        }

        /** A trait of its own, 0 to 1, for each {@code k}. */
        double trait(int k) { return Hashing.unit(key, k); }

        /** How far down its water reaches from the swamp's surface. */
        double deep() { return water + 1 - floor; }

        /** 0 at the water's surface to 1 at the depth where the shaft stands straight: how far its middle has moved over to its foot. */
        double lean(double depth) { return UpperShapes.smooth(depth / (0.6 * deep())); }

        double midX(double depth) { return UpperShapes.lerp(lean(depth), x, fx); }

        double midZ(double depth) { return UpperShapes.lerp(lean(depth), z, fz); }

        /** Half its width at a depth, without its walls' lumps; over the water its banks slope back. */
        double half(double depth) { return depth <= 0 ? r - 1.2 * depth : UpperShapes.lerp(UpperShapes.smooth(depth / funnel), r, neck); }

        /** How far it reaches from its middle across the ground at the surface, its bays and all. */
        double reach() {
            double far = r * stretch;
            for (double[] b : bays) far = Math.max(far, Math.hypot(b[0] - x, b[1] - z) + b[2]);
            return far;
        }
    }

    // ================================================================================================ where

    /** The pools whose reach takes in the 4x4 cell (qx, qz). */
    Pool[] near(int qx, int qz) {
        long key = ((long) qx << 32) ^ (qz & 0xffffffffL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - CELL_BITS));
        long[] keys = cellKeys.get();
        Pool[][] vals = cellPools.get();
        if (keys[slot] == key) return vals[slot];
        int x = qx << 2, z = qz << 2;
        Pool[] found = NONE;
        for (int sx = Math.floorDiv(x - REACH, SQUARE); sx <= Math.floorDiv(x + 3 + REACH, SQUARE); sx++) {
            for (int sz = Math.floorDiv(z - REACH, SQUARE); sz <= Math.floorDiv(z + 3 + REACH, SQUARE); sz++) {
                Pool k = pool(sx, sz);
                if (k == null || x + 3 < k.x0 || x > k.x1 || z + 3 < k.z0 || z > k.z1) continue;
                found = java.util.Arrays.copyOf(found, found.length + 1);
                found[found.length - 1] = k;
            }
        }
        keys[slot] = key;
        vals[slot] = found;
        return found;
    }

    /** The pool of a square, or null. */
    Pool pool(int sx, int sz) {
        if (!shapes.warrens) return null;
        long key = ((long) sx << 32) ^ (sz & 0xffffffffL);
        SharedTable.Slot<Pool> s = pools.find(key);
        if (s != null) return s.value();
        Pool k = make(sx, sz);
        pools.put(key, k);
        return k;
    }

    private boolean bog(double x, double z) { return overhead.boggy((int) Math.floor(x), (int) Math.floor(z)); }

    private Pool make(int sx, int sz) {
        int x0 = sx * SQUARE, z0 = sz * SQUARE;
        if (shapes.country != null && Hashing.unit(Hashing.mix(seed, sx, sz, 5), 30) >= KEPT) return null;
        // most of the world is no swamp: a look at a few columns first
        boolean any = false;
        for (int i = 0; i < 25 && !any; i++) any = overhead.boggy(x0 + 8 + i % 5 * 24, z0 + 8 + i / 5 * 24);
        if (!any) return null;
        // the rooms with pools under it, on the top sheet
        List<UpperShapes.Bulb> rooms = new ArrayList<>();
        for (int cx = Math.floorDiv(x0, UpperShapes.BULB_CELL); cx * UpperShapes.BULB_CELL < x0 + SQUARE; cx++) {
            for (int cz = Math.floorDiv(z0, UpperShapes.BULB_CELL); cz * UpperShapes.BULB_CELL < z0 + SQUARE; cz++) {
                UpperShapes.Bulb b = shapes.bulbOf(cx, cz, 0);
                if (b == null || b.x < x0 || b.x >= x0 + SQUARE || b.z < z0 || b.z >= z0 + SQUARE || !bog(b.x, b.z)) continue;
                rooms.add(b);
            }
        }
        // in an order of their own, those that make for a shorter dive rather first
        rooms.sort(java.util.Comparator.comparingDouble(b -> Hashing.unit(hash(b), 0) - 0.1 * b.fl + 0.12 * b.r));
        for (UpperShapes.Bulb b : rooms) {
            Pool k = dig(b);
            if (k != null) return k;
        }
        return null;
    }

    private long hash(UpperShapes.Bulb b) { return Hashing.mix(seed, (long) Math.floor(b.x), (long) Math.floor(b.z), 3); }

    /** The pool that leads to a room, on the first of a dozen sides of it where one fits, or null. */
    private Pool dig(UpperShapes.Bulb room) {
        int water = overhead.seaLevel() - 1;
        double floor = room.fl - CRUST - HIGH - 0.4;
        if (room.fl > water - 8 || floor < shapes.lowest() + 4) return null;
        // a thick root in the middle of its pool would stop the way
        for (double rr : room.rr) if (rr > 0.9) return null;
        long key = hash(room);
        double a0 = 2 * Math.PI * Hashing.unit(key, 1);
        for (int t = 0; t < 12; t++) {
            double a = a0 + t * Math.PI / 6 * 5;
            Pool k = new Pool(key, room, Math.cos(a), Math.sin(a), water);
            k.floor = floor;
            k.rooted = k.trait(2) < 0.5;
            k.r = k.rooted ? 3.8 + 1.2 * k.trait(3) : 4.6 + 3.4 * Math.pow(k.trait(3), 1.3);
            k.stretch = 1 + (k.rooted ? 0.2 : 0.45) * k.trait(4);
            double turn = Math.PI * k.trait(5);
            k.lx = Math.cos(turn);
            k.lz = Math.sin(turn);
            k.neck = 2.7 + 0.6 * k.trait(6);
            k.funnel = 4 + 1.5 * (k.r - k.neck);
            k.wide = 2.1 + 0.5 * k.trait(7);
            // wide enough to swim up past the roots that dip into the room's pool
            k.well = UpperShapes.clamp(0.8 * room.pool + 0.3 * room.roots(), 2.4, 3.2);
            k.len = room.r + k.neck + KEEP + 1.4;
            if (k.deep() + k.len > DIVE) return null;
            k.fx = room.x + k.len * k.ox;
            k.fz = room.z + k.len * k.oz;
            // the wide part of the funnel lies further off, so it stays clear of the room's dome
            double out = 0.75 * (k.r * 0.5 * (1 + k.stretch) - k.neck);
            k.x = k.fx + out * k.ox;
            k.z = k.fz + out * k.oz;
            k.bays = bays(k);
            if (!fits(k)) continue;
            if (k.rooted) k.feet = feet(k);
            box(k);
            return k;
        }
        return null;
    }

    /** One to three shallow bays round a pool's edge, on the sides away from its room, so no two pools have the same outline. */
    private static double[][] bays(Pool k) {
        double[][] all = new double[1 + (int) ((k.rooted ? 1.6 : 2.99) * k.trait(8))][];
        double way = Math.atan2(k.oz, k.ox);
        for (int i = 0; i < all.length; i++) {
            double a = way + Math.PI * (1.3 * (i + k.trait(10 + 3 * i)) / all.length - 0.65), size = k.r * (0.45 + 0.25 * k.trait(11 + 3 * i)), c = Math.cos(a), s = Math.sin(a);
            // on the edge of its own long shape
            double p = c * k.lx + s * k.lz, q = -c * k.lz + s * k.lx, edge = k.r / Math.hypot(p / k.stretch, q);
            all[i] = new double[]{k.x + 0.92 * edge * c, k.z + 0.92 * edge * s, size, 1.6 + 2.4 * k.trait(12 + 3 * i)};
        }
        return all;
    }

    /** Where the roots of a pool's tree come down: all round it, a step or two back from the water's edge. */
    private int[][] feet(Pool k) {
        int n = 5 + (int) (2.99 * k.trait(20));
        List<int[]> all = new ArrayList<>();
        double start = 2 * Math.PI * k.trait(21);
        for (int i = 0; i < n; i++) {
            double a = start + 2 * Math.PI * (i + 0.5 * (k.trait(22 + 2 * i) - 0.5)) / n, c = Math.cos(a), s = Math.sin(a), off = 1.6 + 1.8 * k.trait(23 + 2 * i);
            double d = 0.6 * k.r;
            while (d <= FEET && shaft(k, k.x + d * c, k.water + 0.5, k.z + d * s) < off) d += 0.5;
            if (d <= FEET) all.add(new int[]{(int) Math.floor(k.x + d * c), (int) Math.floor(k.z + d * s)});
        }
        return all.toArray(int[][]::new);
    }

    /**
     * How high the ground is raised at a column beside a pool, the top block of it: a low bank round part of it, a step over the water at
     * the most and broken where the swamp runs in, and a hummock under each root of its tree. MIN_VALUE where it is left as it lies.
     */
    private int bank(Pool k, double x, double z, double out) {
        if (out < 0.4 || out > BANKED) return Integer.MIN_VALUE;
        double far = Math.max(1, Math.hypot(x - k.x, z - k.z)), c = (x - k.x) / far, s = (z - k.z) / far, from = 90 * k.trait(9);
        double crest = 2.1 * UpperShapes.K2 * bedN.noise2(1.15 * c + from, 1.15 * s - from) - (k.rooted ? 0.7 : 0.2), broad = 1 + 0.5 * Math.max(0, crest);
        double h = Math.min(1.3, crest) - 1.1 * Math.max(0, Math.abs(out - 0.9 - broad) - broad);
        for (int[] f : k.feet) h = Math.max(h, 1.1 - 0.9 * Math.max(0, Math.hypot(x - f[0] - 0.5, z - f[1] - 0.5) - 1.5));
        if (h < -5) return Integer.MIN_VALUE;
        h += 0.55 * UpperShapes.K2 * grainN.noise2(x / 3.4 + 20, z / 3.4);
        return k.water + (int) Math.floor(h + 0.5);
    }

    private static void box(Pool k) {
        double r = k.reach() + 11, s = k.neck + 12;
        k.x0 = (int) Math.floor(Math.min(k.x - r, Math.min(k.fx, k.room.x) - s));
        k.x1 = (int) Math.ceil(Math.max(k.x + r, Math.max(k.fx, k.room.x) + s));
        k.z0 = (int) Math.floor(Math.min(k.z - r, Math.min(k.fz, k.room.z) - s));
        k.z1 = (int) Math.ceil(Math.max(k.z + r, Math.max(k.fz, k.room.z) + s));
    }

    /**
     * The top block of the pack's own ground at a column of a swamp, under its water if it stands in some; or {@code Integer.MIN_VALUE}
     * where that is not to be found near where it should be (a cave of the pack's opens the ground there).
     */
    private int bed(int x, int z) {
        int g = (int) Math.floor(shapes.fineGround(x, z));
        if (!shapes.merging()) return g;
        int y = g + 6;
        if (shapes.packDensity(x, y, z) > 0) {
            while (y < g + 24 && shapes.packDensity(x, y + 1, z) > 0) y++;
            return y;
        }
        while (y > g - 12 && shapes.packDensity(x, y, z) <= 0) y--;
        return y > g - 12 ? y : Integer.MIN_VALUE;
    }

    // ------------------------------------------------------------------------------------------------ whether it fits

    /** Whether a pool can be dug where it is meant to be: in the swamp, clear of rivers, seas and every other cave. */
    private boolean fits(Pool k) {
        double r = k.reach();
        // in the swamp, no river or sea near, its banks neither high nor deep under water
        if (!bog(k.x, k.z)) return false;
        for (int a = 0; a < 8; a++) {
            double c = Math.cos(a * Math.PI / 4), s = Math.sin(a * Math.PI / 4);
            if (!bog(k.x + (r + 3) * c, k.z + (r + 3) * s)) return false;
            if (overhead.at((int) Math.floor(k.x + (r + 16) * c), (int) Math.floor(k.z + (r + 16) * s)).wet()) return false;
        }
        for (int a = 0; a < 16; a++) {
            double c = Math.cos(a * Math.PI / 8), s = Math.sin(a * Math.PI / 8), out = a % 2 == 0 ? r + 1.5 : 0.7 * r;
            int x = (int) Math.floor(k.x + out * c), z = (int) Math.floor(k.z + out * s), g = bed(x, z);
            if (g < k.water - SUNK || g > k.water + BANK) return false;
            // whole ground, no cave of the pack's just under it, which would drain the swamp into the pool or the pool into it
            for (int y = g; y >= g - 4; y--) if (shapes.packDensity(x, y, z) <= 0) return false;
        }
        // the rivers, all the way down
        for (double d = 0; d <= k.deep(); d += 4) if (riverNear(k.midX(d), k.water + 1 - d, k.midZ(d), k.half(d))) return false;
        for (double u = 0; u < k.len; u += 4) if (riverNear(k.fx - u * k.ox, k.floor + 2, k.fz - u * k.oz, k.wide)) return false;
        // the room's own dome
        for (double yy = k.room.fl; yy < k.room.yc + k.room.v + 5; yy++) {
            double d = k.water + 1 - yy, h = k.half(d) * (d < k.funnel ? k.stretch : 1);
            if (shapes.shell(k.room, k.midX(d) - h * k.ox, yy, k.midZ(d) - h * k.oz) < KEEP) return false;
        }
        return roomsClear(k) && shaftClear(k) && passageClear(k);
    }

    private boolean riverNear(double x, double y, double z, double half) {
        return shapes.riverDist((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) < Math.min(RiverField.REACH, UpperShapes.RIVER_DRY + half);
    }

    /** No other room within reach of its water. */
    private boolean roomsClear(Pool k) {
        int cell = UpperShapes.BULB_CELL;
        for (int cx = Math.floorDiv((int) Math.floor(k.room.x), cell) - 1; cx <= Math.floorDiv((int) Math.floor(k.room.x), cell) + 1; cx++) {
            for (int cz = Math.floorDiv((int) Math.floor(k.room.z), cell) - 1; cz <= Math.floorDiv((int) Math.floor(k.room.z), cell) + 1; cz++) {
                for (int i = 0; i < 2; i++) {
                    UpperShapes.Bulb b = shapes.bulbOf(cx, cz, i);
                    if (b == null || b == k.room || b.x == k.room.x && b.z == k.room.z && b.fl == k.room.fl || b.top() < k.floor - KEEP) continue;
                    double u = UpperShapes.clamp((b.x - k.room.x) * k.ox + (b.z - k.room.z) * k.oz, 0, k.len);
                    double along = Math.hypot(b.x - k.room.x - u * k.ox, b.z - k.room.z - u * k.oz) - k.wide;
                    if (Math.min(along, Math.hypot(b.x - k.x, b.z - k.z) - k.reach()) < b.reach() + KEEP + 1) return false;
                }
            }
        }
        return true;
    }

    /** Nothing of ours open round the shaft. */
    private boolean shaftClear(Pool k) {
        for (int a = -1; a < 8; a++) {
            double c = a < 0 ? 0 : Math.cos(a * Math.PI / 4), s = a < 0 ? 0 : Math.sin(a * Math.PI / 4);
            // its foot, from the rock under it to where the funnel begins
            UpperShapes.Col n = shapes.scratch((int) Math.floor(k.fx + (k.neck + KEEP) * c), (int) Math.floor(k.fz + (k.neck + KEEP) * s));
            if (n.sNear) return false;
            for (double yy = k.floor - KEEP; yy < k.water - 2; yy += 2.5) {
                double d = shapes.others(n, (int) Math.floor(yy));
                if (d < (a < 0 ? k.neck + KEEP - 0.5 : 1.2)) return false;
            }
            if (a < 0) continue;
            // and the funnel
            double r = k.r * k.stretch;
            n = shapes.scratch((int) Math.floor(k.x + (r + 1) * c), (int) Math.floor(k.z + (r + 1) * s));
            for (double yy = k.water + 1 - k.funnel; yy < k.water; yy += 2.5) if (shapes.others(n, (int) Math.floor(yy)) < 2) return false;
        }
        return true;
    }

    /** Nothing open beside the passage or under it, and rock between it and the tunnels over it. */
    private boolean passageClear(Pool k) {
        for (double u = 1; u <= k.len + k.well; u += 2) {
            for (int e = -1; e <= 1; e++) {
                double v = e * (k.wide + KEEP - 0.5), x = k.fx - u * k.ox - v * k.oz, z = k.fz - u * k.oz + v * k.ox;
                UpperShapes.Col n = shapes.scratch((int) Math.floor(x), (int) Math.floor(z));
                if (n.sNear) return false;
                int low = (int) Math.floor(k.floor);
                if (shapes.others(n, low - 3) < 1 || shapes.others(n, low + 1) < 1 || shapes.others(n, (int) Math.floor(k.floor + HIGH)) < 1) return false;
            }
        }
        return true;
    }

    // ================================================================================================ its shape

    /** What a pool makes of one column ({@code next}: what another pool near makes of it). */
    public static final class At {
        Pool pool;
        /** Its water at the column, a bit for each height from {@code base} up. */
        long wet;
        int base;
        /** The top block of the land's own ground, MAX_VALUE where the shaft is not near. */
        int bed = Integer.MAX_VALUE;
        /** How far the column lies out from the pool's edge at the water's surface, under 0 in it. */
        double out;
        /** The lowest block of the shaft at the column, or MAX_VALUE where it is not under it. */
        int foot = Integer.MAX_VALUE;
        /** The top block of the ground raised over the land's own as the pool's bank, MIN_VALUE where none is. */
        int bank = Integer.MIN_VALUE;
        At next;

        private At() {}

        /** The top block of its water in the swamp. */
        public int water() { return pool.water; }

        /** The top block of the land's own ground at the column. */
        public int bed() { return bed; }

        /** How far the column lies out from the pool's edge at the water's surface, under 0 in it. */
        public double out() { return out; }

        /** Whether a tree stands over the pool on arching roots. */
        public boolean rooted() { return pool.rooted; }

        /** The pool's middle at the water's surface, and half its width and its length there. */
        public double x() { return pool.x; }

        public double z() { return pool.z; }

        public double wide() { return pool.r; }

        public double longWays() { return pool.r * pool.stretch; }

        /** The way from the pool to the room it leads to (a unit vector). */
        public double inX() { return -pool.ox; }

        public double inZ() { return -pool.oz; }

        /** The shaft's middle at a height. */
        public double midX(int y) { return pool.midX(pool.water + 0.5 - y); }

        public double midZ(int y) { return pool.midZ(pool.water + 0.5 - y); }

        /** The passage's floor at the foot of the shaft. */
        public double floor() { return pool.floor; }

        /** The top block of the ground raised over the land's own as the pool's bank, MIN_VALUE where none is. */
        public int bank() { return bank; }

        /** The columns the roots of its tree come down on (x, z), none for an open pool. */
        public int[][] feet() { return pool.feet; }

        /** Whether the column holds the pool's water at a height. */
        public boolean wet(int y) { return y >= base && y <= pool.water && (wet >>> (y - base) & 1) != 0; }

        /** The lowest height the pool's water may stand at. */
        public int base() { return base; }

        /** A trait of the pool's own, 0 to 1 (from {@code k} 20 up for what dresses it). */
        public double trait(int k) { return pool.trait(k); }

        public At next() { return next; }
    }

    /** Works out what the pools near make of a column, and widens the heights the shapes look at in it. */
    At column(UpperShapes.Col c) {
        At first = null;
        for (Pool k : near(c.x >> 2, c.z >> 2)) {
            At a = at(k, c);
            if (a == null) continue;
            a.next = first;
            first = a;
        }
        return first;
    }

    private At at(Pool k, UpperShapes.Col c) {
        if (c.x < k.x0 || c.x > k.x1 || c.z < k.z0 || c.z > k.z1) return null;
        double x = c.x + 0.5, z = c.z + 0.5;
        At a = new At();
        a.pool = k;
        a.out = shaft(k, x, k.water + 0.5, z);
        double u = (k.fx - x) * k.ox + (k.fz - z) * k.oz, v = -(k.fx - x) * k.oz + (k.fz - z) * k.ox;
        double beside = Math.hypot(Math.max(0, Math.max(-u, u - k.len)), v) - Math.max(k.wide, k.neck);
        if (a.out > 11 && beside > 11) return null;
        if (a.out < 9) {
            a.bed = bed(c.x, c.z);
            int top = bank(k, x, z, a.out);
            if (a.bed != Integer.MIN_VALUE && top > a.bed) a.bank = top;
        }
        a.base = (int) Math.floor(k.floor) - 1;
        for (int y = a.base; y <= k.water; y++) {
            double yy = y + 0.5;
            double s = shaft(k, x, yy, z);
            if (s < 1.5 && a.foot == Integer.MAX_VALUE) a.foot = y;
            if (Math.min(s, under(k, x, yy, z)) < 0) a.wet |= 1L << (y - a.base);
        }
        c.lo = Math.min(c.lo, k.floor - KEEP - SOFT - 1);
        c.hi = Math.max(c.hi, a.out < 6 ? k.water + 1 + SKY : k.water + 3);
        return a;
    }

    /** Whether a column holds a pool's water at a height. */
    static boolean wet(At a, int y) {
        for (; a != null; a = a.next) if (y >= a.base && y <= a.pool.water && (a.wet >>> (y - a.base) & 1) != 0) return true;
        return false;
    }

    /** The lowest height a column holds a pool's water at, and the highest; {@code lo} over {@code hi} for none. */
    static int lowest(At a) {
        int lo = Integer.MAX_VALUE;
        for (; a != null; a = a.next) if (a.wet != 0) lo = Math.min(lo, a.base + Long.numberOfTrailingZeros(a.wet));
        return lo;
    }

    static int highest(At a) {
        int hi = Integer.MIN_VALUE;
        for (; a != null; a = a.next) if (a.wet != 0) hi = Math.max(hi, a.base + 63 - Long.numberOfLeadingZeros(a.wet));
        return hi;
    }

    /** The signed distance to the pools' water at a height of a column, and over the pool to the air over it: under 0 inside. */
    double dist(At a, int x, int y, int z) {
        double d = UpperShapes.SOLID;
        for (; a != null; a = a.next) {
            Pool k = a.pool;
            double yy = y + 0.5;
            if (yy > k.water + 1) {
                // the banks, where the land stands over the water
                if (a.out < 6) d = Math.min(d, Math.max(shaft(k, x + 0.5, yy, z + 0.5), yy - (k.water + 1 + SKY)));
                continue;
            }
            d = Math.min(d, Math.min(shaft(k, x + 0.5, yy, z + 0.5), under(k, x + 0.5, yy, z + 0.5)));
        }
        return d;
    }

    /**
     * How far a height of a column lies from what the caves must stay off ({@link #KEEP}): the pool's water, but over the room's
     * own level only the shaft's, as air may lie over still water.
     */
    double keep(At a, int x, int y, int z) {
        double d = UpperShapes.SOLID;
        for (; a != null; a = a.next) {
            Pool k = a.pool;
            double yy = y + 0.5;
            if (yy > k.water + 1) continue;
            d = Math.min(d, shaft(k, x + 0.5, yy, z + 0.5));
            if (y <= k.level) d = Math.min(d, under(k, x + 0.5, yy, z + 0.5));
        }
        return d;
    }

    /** Where the pack's caves may not open: the rock within {@link #SEAL} blocks of the water, up to the land's own ground. */
    boolean seals(At a, int x, int y, int z) {
        for (; a != null; a = a.next) {
            Pool k = a.pool;
            if (y > k.water || y < k.floor - SEAL - 1 || y > a.bed) continue;
            double yy = y + 0.5;
            double d = shaft(k, x + 0.5, yy, z + 0.5);
            if (y <= k.level) d = Math.min(d, under(k, x + 0.5, yy, z + 0.5));
            if (d < SEAL) return true;
        }
        return false;
    }

    /** Whether a height of a column is ground raised over the land's own as a pool's bank. */
    static boolean banked(At a, int y) {
        for (; a != null; a = a.next) if (y > a.bed && y <= a.bank) return true;
        return false;
    }

    /** Whether the land's own ground lies under a height of a column, so that what is there is the swamp's water or the air over it. */
    static boolean overLand(At a, int y) {
        for (; a != null; a = a.next) if (a.bed != Integer.MAX_VALUE) return y > a.bed;
        return false;
    }

    /** The pool itself, from the swamp down to the foot of its shaft. */
    private double shaft(Pool k, double x, double yy, double z) {
        double depth = k.water + 1 - yy, dx = x - k.midX(depth), dz = z - k.midZ(depth);
        double half = k.half(depth), round = UpperShapes.smooth(depth / k.funnel), st = UpperShapes.lerp(round, k.stretch, 1);
        double p = dx * k.lx + dz * k.lz, q = -dx * k.lz + dz * k.lx;
        double d = Math.hypot(p / st, q) - half;
        // its bays: bowls a few blocks deep that run into it
        if (depth < 5)
            for (double[] b : k.bays) {
                double bowl = b[2] * (depth <= 0 ? 1 - 1.2 * depth / b[2] : 1 - depth / b[3]), e = Math.hypot(x - b[0], z - b[1]) - bowl;
                d = Math.abs(d - e) < 1.5 ? UpperShapes.smin(d, e, 1.5) : Math.min(d, e);
            }
        if (d > 10) return d;
        // its outline wanders, more so the wider it is; the shaft swells and narrows on the way down, and ledges run round the funnel
        double size = Math.min(1, half / 5);
        d += 1.5 * size * UpperShapes.K3 * lumpN.noise3(x / 7.5, yy / 8, z / 7.5) + 0.45 * UpperShapes.K3 * grainN.noise3(x / 3.2, yy / 3, z / 3.2);
        if (depth > 0) d += (0.75 * (1 - round) * UpperShapes.K2 * bedN.noise2(yy / 2.2 + 0.1 * x, (x - z) / 30)
                - 0.7 * round * UpperShapes.K2 * bedN.noise2(yy / 7 + 30, k.x)) * UpperShapes.smooth(depth / 2);
        return Math.max(d, bottom(k, x, z) - yy);
    }

    /** The bed of the shaft and the passage, uneven. */
    private double bottom(Pool k, double x, double z) { return k.floor + 0.7 * UpperShapes.K2 * grainN.noise2(x / 5 + 60, z / 5 - 60); }

    /** What lies under the room: the passage from the foot of the shaft, and the well up into the room's pool. */
    private double under(Pool k, double x, double yy, double z) {
        if (yy > k.level + 1) return UpperShapes.SOLID;
        double well = well(k, x, yy, z), way = passage(k, x, yy, z);
        return Math.abs(well - way) < 1 ? UpperShapes.smin(well, way, 1) : Math.min(well, way);
    }

    private double passage(Pool k, double x, double yy, double z) {
        double u = (k.fx - x) * k.ox + (k.fz - z) * k.oz, v = -(k.fx - x) * k.oz + (k.fz - z) * k.ox;
        // it bends a little between its two ends
        v += 1.3 * UpperShapes.K2 * bedN.noise2(k.x + u / 8, k.z) * UpperShapes.smooth(u / 5) * UpperShapes.smooth((k.len - u) / 5);
        double hh = 0.5 * HIGH, up = (yy - k.floor - hh) / hh, side = v / k.wide;
        double d = (Math.sqrt(up * up + side * side) - 1) * Math.min(hh, k.wide);
        if (d < 5) d += 0.7 * UpperShapes.K3 * lumpN.noise3(x / 5, yy / 5, z / 5) + 0.3 * UpperShapes.K3 * grainN.noise3(x / 3.2, yy / 3, z / 3.2);
        // rock under the room's floor, and its own ends
        d = Math.max(d, Math.max(yy - (k.level + 1 - CRUST), Math.max(-u, u - k.len)));
        return Math.max(d, bottom(k, x, z) - yy);
    }

    /** The hole in the bed of the room's pool, straight up from the passage; the roots that dip into the pool hang in it. */
    private double well(Pool k, double x, double yy, double z) {
        double d = Math.hypot(x - k.room.x, z - k.room.z) - k.well;
        if (d < 4) d += 0.4 * UpperShapes.K3 * grainN.noise3(x / 3.2, yy / 5, z / 3.2);
        d = Math.max(d, Math.max(yy - (k.level + 1), bottom(k, x, z) - yy));
        double root = UpperShapes.bulbRootDist(k.room, (int) Math.floor(x), (int) Math.floor(yy), (int) Math.floor(z));
        return root < 4 ? Math.max(d, -root) : d;
    }

    // ================================================================================================ what asks

    /** Whether a pool lies open over a column. */
    static boolean open(At a) {
        for (; a != null; a = a.next) if (a.out < 0) return true;
        return false;
    }

    /** How far a tree or a building at a column stands off the pools: their edge, or the roots of the tree over one. */
    static double clear(At a) {
        double d = UpperShapes.SOLID;
        for (; a != null; a = a.next) d = Math.min(d, a.pool.rooted ? a.out - ROOTS : a.out);
        return d;
    }

    /** Whether ground whose top block lies at {@code top} is the floor of a pool. */
    static boolean sunken(At a, int top) {
        for (; a != null; a = a.next) if (a.out < 1 && top < a.bed) return true;
        return false;
    }

    /** The lowest block of a shaft at a column, or MAX_VALUE where none is. */
    static int foot(At a) {
        int y = Integer.MAX_VALUE;
        for (; a != null; a = a.next) y = Math.min(y, a.foot);
        return y;
    }

    /** The pools within {@code radius} of a spot, nearest first. */
    List<Pool> around(int x, int z, int radius) {
        List<Pool> all = new ArrayList<>();
        for (int sx = Math.floorDiv(x - radius - REACH, SQUARE); sx <= Math.floorDiv(x + radius + REACH, SQUARE); sx++)
            for (int sz = Math.floorDiv(z - radius - REACH, SQUARE); sz <= Math.floorDiv(z + radius + REACH, SQUARE); sz++) {
                Pool k = pool(sx, sz);
                if (k != null && Math.hypot(k.x - x, k.z - z) <= radius) all.add(k);
            }
        all.sort(java.util.Comparator.comparingDouble(k -> Math.hypot(k.x - x, k.z - z)));
        return all;
    }

    /** What a pool is, for the dev commands. */
    String describe(At a) {
        Pool k = a.pool;
        return String.format(java.util.Locale.ROOT, "swamp pool at %.0f %d %.0f (%.1f by %.1f, %.0f deep%s), column %.1f out; room %.0f %d %.0f, passage %.0f long at %.0f", k.x, k.water, k.z,
                2 * k.r, 2 * k.r * k.stretch, k.deep(), k.rooted ? ", rooted" : "", a.out, k.room.x, k.room.fl, k.room.z, k.len, k.floor);
    }
}
