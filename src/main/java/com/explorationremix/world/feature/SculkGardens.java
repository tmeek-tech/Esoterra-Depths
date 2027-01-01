package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

import java.util.Arrays;

/**
 * Where the Deep Dark's plants grow (0.51.1; Taran, 2027-01-01: "Can you add some more sculk themed plants to give some
 * more atmosphere to the Deep Dark and Spires' ancient cities?"). They root in sculk and nowhere else, so they stand where
 * the sculk has spread, in the natural halls as in the part of a city it has taken, and what it has left alone stays bare.
 *
 * <p>On the floors short feelers lie in drifts with open ground between them ({@link #drift}); in the middles of some
 * drifts they grow tall, tallest at the heart ({@link #grove}). Hush lilies stand in small groups some fifteen blocks
 * apart, so that from one the light of the next can be seen, and by still water. Ribferns keep to the feet of the walls,
 * never two side by side. Shrouds hang in groups from the sculk overhead, most from the edges of what hangs over, longer
 * the more room there is; ears open in clusters on the walls, most of them no higher than a player would look.
 *
 * <p>A sensor or a shrieker has the blocks round it to itself: what listens must be seen ({@link Rock#hearing}).
 *
 * <p>This class only plans, over a box of blocks ({@link Rock}) it is handed: the game's ({@link SculkPlanting}) or a
 * test's. All of it is a function of the place and the seed, and looks at most {@link #REACH} blocks round a place, so
 * a drift runs on over a chunk's edge without a seam whichever chunk is made first.
 */
public final class SculkGardens {
    /** How far round a place the plan looks. */
    public static final int REACH = 3;
    /** How far into a chunk beside it a chunk's sculk may have run: that much of the neighbour is planted again with it. */
    public static final int STRIP = 8;

    /** What a block is to the plan: open air, sculk, any other full block, water, a sensor or a shrieker, or anything else. */
    public static final byte OPEN = 0, SCULK = 1, SOLID = 2, WATER = 3, HEARS = 4, TAKEN = 5;

    /** What grows: three on the floor and one tall (by its height), one hanging (by its length), one on a wall (by the side it faces). */
    public enum Growth { FEELERS, TALL_FEELERS, LILY, RIBFERN, SHROUD, EARS }

    /** Takes what the plan grows: the block it stands on the ground or hangs from the ceiling in, with its height, length or side. */
    public interface Sink { void grow(Growth what, int x, int y, int z, int with); }

    /** Which columns are planted now. */
    public interface Mine { boolean column(int x, int z); }

    // ------------------------------------------------------------------------------------------------ the numbers
    /** The drifts: how wide and how tall one is, and how wide the stretches with more or fewer of them. */
    static final double DRIFT = 10, DRIFT_UP = 9, WIDE = 44, WIDE_UP = 34;
    /** The level a drift starts at, how far over it it is at its fullest, and the share of its ground that it fills then. */
    static final double DRIFT_START = -0.06, DRIFT_FULL = 0.26, DRIFT_FILL = 0.80;
    /** The groves of tall feelers: their width, their level, and the share of their ground with a stalk, at the edge and the heart. */
    static final double GROVE = 8.5, GROVE_START = 0.24, GROVE_FULL = 0.28, GROVE_EDGE = 0.10, GROVE_HEART = 0.50;
    public static final int TALLEST = 6;
    /** The lilies' groups: one in most squares this wide, this far out from its middle, with this many of its spots taken there. */
    static final int LILIES = 12, LILIES_UP = 12;
    static final double LILY_SHARE = 0.72, LILY_OUT = 3.3, LILY_FILL = 0.44, LILY_SHORE = 0.16;
    /** Ribferns: how much wall has to stand round one, 0 to 1. */
    static final double NOOK = 0.24;
    /** Shrouds: a group's width, its level, what an edge adds, the share of its ceiling with a strand at its heart. */
    static final double HANG = 7, HANG_START = 0.46, HANG_EDGE = 0.36, HANG_FILL = 0.46;
    public static final int LONGEST = 11;
    /** Ears: a cluster's width, its level, the share of its wall at its heart, and how high over the floor most keep. */
    static final double EAR = 4.6, EAR_START = 0.20, EAR_FILL = 0.50;
    static final int EAR_LEVEL = 9;

    private record Noises(long seed, Perlin drift, Perlin wide, Perlin grove, Perlin hang, Perlin ears) {}
    private static volatile Noises noises;

    private static Noises noises(long seed) {
        Noises n = noises;
        if (n == null || n.seed() != seed) noises = n = new Noises(seed, perlin(seed, 1), perlin(seed, 2), perlin(seed, 3), perlin(seed, 4), perlin(seed, 5));
        return n;
    }

    private static Perlin perlin(long seed, int k) { return new Perlin(Hashing.mix(seed, 0x5C01, 0xC9A2, k)); }

    private SculkGardens() {}

    // ------------------------------------------------------------------------------------------------ the blocks
    /** A box of blocks, {@code side} square from (x0, z0) and {@code ny} rows up from {@code y0}. Outside it all is {@link #SOLID}. */
    public static final class Rock {
        public final int x0, y0, z0, side, ny;
        private final byte[] kind;

        public Rock(int x0, int y0, int z0, int side, int ny) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.side = side;
            this.ny = ny;
            kind = new byte[side * side * ny];
            Arrays.fill(kind, SOLID);
        }

        private int at(int x, int y, int z) {
            int i = x - x0, j = y - y0, k = z - z0;
            return i < 0 || j < 0 || k < 0 || i >= side || k >= side || j >= ny ? -1 : (j * side + k) * side + i;
        }

        public void set(int x, int y, int z, byte k) {
            int i = at(x, y, z);
            if (i >= 0) kind[i] = k;
        }

        public byte kind(int x, int y, int z) {
            int i = at(x, y, z);
            return i < 0 ? SOLID : kind[i];
        }

        boolean open(int x, int y, int z) { return kind(x, y, z) == OPEN; }

        boolean full(int x, int y, int z) {
            byte k = kind(x, y, z);
            return k == SCULK || k == SOLID;
        }

        /** How near a sensor or a shrieker stands, within a block up or down: 1 beside it, 2 a block off, 3 no nearer. */
        int hearing(int x, int y, int z) {
            int near = 3;
            for (int dy = -1; dy <= 1; dy++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (kind(x + dx, y + dy, z + dz) == HEARS) near = Math.min(near, Math.max(1, Math.max(Math.abs(dx), Math.abs(dz))));
            return near;
        }

        /** Whether still water lies within two blocks, at the floor's height or a block under it. */
        boolean shore(int x, int y, int z) {
            for (int dy = -2; dy <= -1; dy++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (kind(x + dx, y + dy, z + dz) == WATER) return true;
            return false;
        }

        /** 0 to 1: how much wall stands round a floor spot, at the head's height within two blocks: a wall's foot 0.5, a corner 1. */
        double nook(int x, int y, int z) {
            int n = 0;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (full(x + dx, y + 1, z + dz)) n += 2;
                else if (full(x + 2 * dx, y + 1, z + 2 * dz)) n++;
            }
            return clamp((n - 2) / 8.0);
        }

        /**
         * 0 to 1: how much level ground lies round a floor spot: the columns within two blocks whose floor lies within a
         * block of its own, 0 on a wall's narrow steps (under 9 of the 25), 1 on a ledge or a floor (14 and more).
         */
        double ground(int x, int y, int z) {
            int n = 0;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                for (int b = y + 1; b >= y - 1; b--)
                    if (!full(x + dx, b, z + dz) && full(x + dx, b - 1, z + dz)) { n++; break; }
            return clamp((n - 8) / 6.0);
        }
    }

    // ------------------------------------------------------------------------------------------------ the noises
    private static double wide(Noises n, int x, int y, int z) { return 0.42 * n.wide().noise3(x / WIDE, y / WIDE_UP, z / WIDE); }

    /** How far over a drift's edge a place lies: 0 and less outside. */
    private static double drift(Noises n, int x, int y, int z) {
        return 0.88 * n.drift().noise3(x / DRIFT, y / DRIFT_UP, z / DRIFT) + wide(n, x, y, z) - DRIFT_START;
    }

    /** The same for a grove of tall feelers, which are likelier where the drift is thick. */
    private static double grove(Noises n, int x, int y, int z, double drift) {
        return 0.95 * n.grove().noise3(x / GROVE, y / (2 * GROVE), z / GROVE) + 0.45 * drift - GROVE_START;
    }

    private static double roll(long seed, long salt, int x, int y, int z) { return Hashing.unit(Hashing.mix(seed ^ salt, x, y, z)); }

    /** How likely a lily stands here for the groups' sake: most in the middle of a group. */
    static double lilies(long seed, int x, int y, int z) {
        int up = Math.floorDiv(y, LILIES_UP), cx = Math.floorDiv(x, LILIES), cz = Math.floorDiv(z, LILIES);
        double best = 0;
        for (int a = cx - 1; a <= cx + 1; a++) for (int b = cz - 1; b <= cz + 1; b++) {
            long h = Hashing.mix(seed ^ 0x1117L, a, up, b);
            if (Hashing.unit(h, 1) >= LILY_SHARE) continue;
            double mx = (a + Hashing.unit(h, 2)) * LILIES, mz = (b + Hashing.unit(h, 3)) * LILIES;
            best = Math.max(best, 1 - Math.hypot(x + 0.5 - mx, z + 0.5 - mz) / LILY_OUT);
        }
        return LILY_FILL * best;
    }

    // ------------------------------------------------------------------------------------------------ the plan
    /** Plans every column of {@code mine} that lies {@link #REACH} or more inside the box. */
    public static void plan(Rock r, long seed, Mine mine, Sink out) {
        Noises n = noises(seed);
        for (int z = r.z0 + REACH; z < r.z0 + r.side - REACH; z++) for (int x = r.x0 + REACH; x < r.x0 + r.side - REACH; x++) {
            if (!mine.column(x, z)) continue;
            // up the column: what a strand or a stalk has taken is taken for the rest
            int free = r.y0 + 1;
            for (int y = r.y0 + 1; y < r.y0 + r.ny - 1; y++) {
                if (y < free || !r.open(x, y, z)) continue;
                if (r.kind(x, y - 1, z) == SCULK) free = Math.max(free, floor(r, n, seed, x, y, z, out));
                if (y < free) continue;
                if (r.kind(x, y + 1, z) == SCULK && ceiling(r, n, seed, x, y, z, free, out) || wall(r, n, seed, x, y, z, out)) free = y + 1;
            }
        }
    }

    /** What grows on the floor at a place; the first row over it (its own if nothing does). */
    private static int floor(Rock r, Noises n, long seed, int x, int y, int z, Sink out) {
        double drift = drift(n, x, y, z), lilies = lilies(seed, x, y, z);
        boolean roots = drift > 0 || lilies > 0;
        double nook = r.nook(x, y, z);
        if (!roots && nook < NOOK) return y;
        int hearing = r.hearing(x, y, z);
        if (hearing == 1) return y;
        double ground = r.ground(x, y, z), u = roll(seed, 0xF100L, x, y, z);
        if (hearing > 2 && ground > 0) {
            double lily = Math.max(lilies, drift > 0 && r.shore(x, y, z) ? LILY_SHORE : 0);
            if (u < lily * ground) return one(out, Growth.LILY, x, y, z);
            if (nook >= NOOK && highest(seed, x, y, z)) return one(out, Growth.RIBFERN, x, y, z);
        }
        if (drift <= 0) return y;
        u = roll(seed, 0xF1E1L, x, y, z);
        double grove = hearing > 2 && ground > 0 ? grove(n, x, y, z, drift) : 0;
        if (grove > 0) {
            double heart = smooth(grove / GROVE_FULL);
            if (u < GROVE_EDGE + (GROVE_HEART - GROVE_EDGE) * heart) {
                int room = 1;
                while (room < TALLEST + 2 && r.open(x, y + room, z)) room++;
                int height = Math.min(Math.min(TALLEST, room - 1), 1 + (int) Math.round((TALLEST - 1) * (0.62 * heart + 0.38 * roll(seed, 0x7A11L, x, y, z))));
                if (height > 0) {
                    out.grow(Growth.TALL_FEELERS, x, y, z, height);
                    return y + height;
                }
            }
        }
        return roll(seed, 0xFEE1L, x, y, z) < DRIFT_FILL * smooth(drift / DRIFT_FULL) ? one(out, Growth.FEELERS, x, y, z) : y;
    }

    private static int one(Sink out, Growth what, int x, int y, int z) {
        out.grow(what, x, y, z, 0);
        return y + 1;
    }

    /** One place in nine, and no two of them side by side. */
    private static boolean highest(long seed, int x, int y, int z) {
        double own = roll(seed, 0x21B5L, x, y, z);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if ((dx != 0 || dz != 0) && roll(seed, 0x21B5L, x + dx, y, z + dz) >= own) return false;
        return true;
    }

    /** Whether a strand hangs from the sculk over a place. */
    private static boolean ceiling(Rock r, Noises n, long seed, int x, int y, int z, int free, Sink out) {
        double v = 0.90 * n.hang().noise3(x / HANG, y / (2 * HANG), z / HANG) + wide(n, x, y, z) - HANG_START;
        if (v + HANG_EDGE <= 0) return false;
        // the edge of what it hangs from: open air beside that, the nearer the better
        double edge = 0;
        for (int d = 0; d < 4; d++) for (int k = 1; k <= 2; k++)
            if (r.open(x + k * DX[d], y + 1, z + k * DZ[d])) edge = Math.max(edge, k == 1 ? 1 : 0.6);
        v += HANG_EDGE * edge;
        if (v <= 0) return false;
        double heart = smooth(v / 0.30);
        if (roll(seed, 0x5400L, x, y, z) >= HANG_FILL * heart) return false;
        int room = 1;
        while (room < 26 && y - room >= free && r.open(x, y - room, z)) room++;
        // it ends over a player's head where there is the room for it, and is long only where there is a lot
        int most = Math.min(LONGEST, room > 4 ? room - 3 : room / 3);
        if (most < 1) return false;
        double share = 0.55 * heart + 0.45 * roll(seed, 0x5401L, x, y, z);
        int length = Math.min(most, 1 + (int) Math.round((Math.min(LONGEST, 1 + room * 0.45) - 1) * share));
        out.grow(Growth.SHROUD, x, y, z, length);
        return true;
    }

    /** The sides a wall may stand on, and what an ear on it faces: away from it. As Direction's numbers: north, south, west, east. */
    private static final int[] DX = {0, 0, -1, 1}, DZ = {-1, 1, 0, 0};
    private static final int[] AWAY = {3, 2, 5, 4};

    /** Whether an ear opens on the sculk beside a place. */
    private static boolean wall(Rock r, Noises n, long seed, int x, int y, int z, Sink out) {
        int on = -1, first = (int) (4 * roll(seed, 0xEA51L, x, y, z));
        for (int k = 0; k < 4 && on < 0; k++) {
            int d = first + k & 3;
            if (r.kind(x + DX[d], y, z + DZ[d]) == SCULK) on = d;
        }
        if (on < 0) return false;
        double e = 0.95 * n.ears().noise3(x / EAR, y / EAR, z / EAR) + 0.5 * wide(n, x, y, z) - EAR_START;
        if (e <= 0) return false;
        double chance = EAR_FILL * smooth(e / 0.24);
        if (roll(seed, 0xEA52L, x, y, z) >= chance) return false;
        int over = 0;
        while (over < EAR_LEVEL && !r.full(x, y - 1 - over, z)) over++;
        if (over >= EAR_LEVEL && roll(seed, 0xEA53L, x, y, z) >= 0.3) return false;
        out.grow(Growth.EARS, x, y, z, AWAY[on]);
        return true;
    }

    private static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    private static double smooth(double v) {
        double t = clamp(v);
        return t * t * (3 - 2 * t);
    }
}
