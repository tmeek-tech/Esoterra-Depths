package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

import java.util.Arrays;

/**
 * Where the Blue Reaches' glowing plants, lichen and sapphires grow (0.43.2; Taran, 2026-12-22: "Place patches of the
 * glowing plants in places where they complement the terrain" and "Have sapphire only generate near water or in its
 * geodes"). Until then every plant came from tries at random spots of the rift, so one or two stood on every ledge and
 * floor alike and no place in it looked different from the next.
 *
 * <p>Here the shape of the rock says where a garden may be, and a noise which of those places have one. A floor spot
 * scores for lying by water ({@link #shore}), at the foot of a wall or in a corner of one ({@link #nook}) and on the lip
 * of a drop ({@link #lip}); an open floor scores nothing and stays bare but where the noise is at its highest. So the
 * gardens ring the ponds, follow the streams' banks, fill the hollows under the cliffs and edge the ledges, and dark
 * rock lies between them. Each garden is mostly one or two plants, picked by its place: glowbells by the water and on
 * the lips, pagodas standing against the walls with mushrooms in front of them. Lichen grows in patches on the walls and
 * vaults round the gardens and beside falling water, vines hang in groups from the edges of overhangs, most over water
 * and gardens, and sapphire grows in clusters on the rock at the water's edge and nowhere else.
 *
 * <p>This class only plans, over a box of blocks ({@link Rock}) it is handed: the game's ({@link GlowGardensFeature}) or
 * a test's. Everything is a function of the place and the seed, and it reads at most {@link #REACH} blocks round the
 * chunk, so a garden runs on over a chunk's edge without a seam.
 */
public final class GlowGardens {
    /** How far round the chunk the plan reads. */
    public static final int REACH = 6;

    /**
     * What a block is to a plant: open air, the rift's own rock, any other full block, still water, falling or running
     * water, a slab laid on the floor (which plants stand on), or anything else (taken).
     */
    public static final byte OPEN = 0, ROCK = 1, SOLID = 2, WATER = 3, FALL = 4, SLAB = 5, TAKEN = 6;

    /** What grows: floor plants, then lichen (by the faces it covers), a vine (by its length) and the four crystals. */
    public enum Growth { MUSHROOM, GLOWBELL, PAGODA, LICHEN, VINE, SMALL_BUD, MEDIUM_BUD, LARGE_BUD, CLUSTER }

    /** Takes what the plan grows: at a block, with its faces (lichen, a bit a side), its side (crystals) or its length (vines). */
    public interface Sink { void grow(Growth what, int x, int y, int z, int with); }

    /** The six sides, as {@code Direction}'s own order: down, up, north, south, west, east. */
    public static final int[] DX = {0, 0, 0, 0, -1, 1}, DY = {-1, 1, 0, 0, 0, 0}, DZ = {0, 0, -1, 1, 0, 0};
    private static final int DOWN = 0, UP = 1;

    // ------------------------------------------------------------------------------------------------ the numbers
    /** The gardens' noise: how wide a garden is, how tall, and how far apart the lusher stretches of the rift lie. */
    static final double GARDEN = 12, GARDEN_UP = 8, LUSH = 46, LUSH_UP = 30;
    /** What a place adds to the noise at its best: the water's edge, a corner of the walls, the lip of a drop. */
    static final double SHORE = 0.30, NOOK = 0.40, LIP = 0.36;
    /** What a cliff's narrow steps, with no ground for a garden, take from it. */
    static final double CLIFF = 0.70;
    /** The level a garden starts at, and how far over it the garden is at its fullest. */
    static final double START = 0.30, FULL = 0.14;
    /** The share of a garden's spots that take a plant at its fullest. */
    static final double FILL = 0.75;
    /** Lichen: its patches' width, the level a patch starts at, and the share of its faces covered in the middle. */
    static final double LICHEN = 9, LICHEN_START = 0.30, LICHEN_FILL = 0.92;
    /** Vines: a group's width, the level a group starts at, and the share of its ceiling that takes one in the middle. */
    static final double VINES = 7, VINE_START = 0.52, VINE_FILL = 0.55;
    static final int VINE_MIN = 2, VINE_MAX = 11;
    /** Sapphire: how many steps from the water at most, a cluster's width, its level and its share of the faces. */
    static final int CRYSTAL_REACH = 3;
    static final double CRYSTALS = 5, CRYSTAL_START = 0.25, CRYSTAL_FILL = 0.58;

    /** The noises, for a world's seed. */
    private record Noises(long seed, Perlin garden, Perlin lush, Perlin kind, Perlin lichen, Perlin vines, Perlin crystals) {}
    private static volatile Noises noises;

    private static Noises noises(long seed) {
        Noises n = noises;
        if (n == null || n.seed() != seed) noises = n = new Noises(seed, perlin(seed, 1), perlin(seed, 2), perlin(seed, 3), perlin(seed, 4),
                perlin(seed, 5), perlin(seed, 6));
        return n;
    }

    private static Perlin perlin(long seed, int k) { return new Perlin(Hashing.mix(seed, 0x61A5, 0x6A7D, k)); }

    /**
     * A box of blocks: the chunk's 16 by 16 columns from (x0, z0) and {@link #REACH} round them, {@code ny} rows up from
     * {@code y0}. Outside it all is {@link #SOLID}.
     */
    public static final class Rock {
        public static final int SIDE = 16 + 2 * REACH;
        public final int x0, y0, z0, ny;
        private final byte[] kind;
        /** Steps through open air from the nearest water, up to {@link #REACH}; 0 in it; FAR elsewhere. */
        private byte[] wet;
        static final byte FAR = 99;

        public Rock(int x0, int y0, int z0, int ny) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.ny = ny;
            kind = new byte[SIDE * SIDE * ny];
            Arrays.fill(kind, SOLID);
        }

        private int at(int x, int y, int z) {
            int i = x - x0 + REACH, k = z - z0 + REACH, j = y - y0;
            return i < 0 || k < 0 || j < 0 || i >= SIDE || k >= SIDE || j >= ny ? -1 : (j * SIDE + k) * SIDE + i;
        }

        public void set(int x, int y, int z, byte k) {
            int i = at(x, y, z);
            if (i >= 0) kind[i] = k;
        }

        public byte kind(int x, int y, int z) {
            int i = at(x, y, z);
            return i < 0 ? SOLID : kind[i];
        }

        /** A full block with a sturdy face all round. */
        boolean full(int x, int y, int z) {
            byte k = kind(x, y, z);
            return k == ROCK || k == SOLID;
        }

        boolean open(int x, int y, int z) { return kind(x, y, z) == OPEN; }

        /** Steps from the nearest water (still, falling or running) through open air; {@link #FAR} past {@link #REACH}. */
        int wet(int x, int y, int z) {
            int i = at(x, y, z);
            return i < 0 ? FAR : wet[i];
        }

        /** Floods the open air out from the water, {@link #REACH} steps. */
        void flood() {
            wet = new byte[kind.length];
            Arrays.fill(wet, FAR);
            int[] now = new int[256], next = new int[256];
            int n = 0;
            for (int i = 0; i < kind.length; i++) {
                if (kind[i] != WATER && kind[i] != FALL) continue;
                wet[i] = 0;
                if (n == now.length) now = Arrays.copyOf(now, n * 2);
                now[n++] = i;
            }
            int row = SIDE * SIDE;
            for (byte step = 1; step <= REACH && n > 0; step++) {
                int m = 0;
                for (int q = 0; q < n; q++) {
                    int i = now[q], x = i % SIDE, z = i / SIDE % SIDE, y = i / row;
                    for (int d = 0; d < 6; d++) {
                        int a = x + DX[d], b = y + DY[d], c = z + DZ[d];
                        if (a < 0 || b < 0 || c < 0 || a >= SIDE || b >= ny || c >= SIDE) continue;
                        int o = (b * SIDE + c) * SIDE + a;
                        if (wet[o] != FAR || kind[o] != OPEN && kind[o] != TAKEN) continue;
                        wet[o] = step;
                        if (m == next.length) next = Arrays.copyOf(next, m * 2);
                        next[m++] = o;
                    }
                }
                int[] t = now;
                now = next;
                next = t;
                n = m;
            }
        }
    }

    /** What the plan asks of the world beside its blocks. */
    public interface Rift {
        /** Whether a spot is the Deep Blue Rift's (its biome). */
        boolean at(int x, int y, int z);

        /**
         * Whether a block is the rock of one of the rift's bridges. They stay calm (Taran's card, 0.33.5: "A few short
         * strands"): no vine of the gardens hangs from one, and its deck's edge is not a lip.
         */
        default boolean bridge(int x, int y, int z) { return false; }
    }

    private GlowGardens() {}

    // ------------------------------------------------------------------------------------------------ a place's worth
    /** 0 to 1: how near the water's edge a floor spot lies (its bank, a block or two over the water, is 2 steps from it). */
    static double shore(Rock r, int x, int y, int z) {
        int w = r.wet(x, y, z);
        return w > REACH ? 0 : w <= 2 ? 1 : 1 - (w - 2) / (REACH - 1.0);
    }

    /** 0 to 1: how much wall stands round a floor spot, at the head's height within two blocks: a wall's foot 0.5, a corner 1. */
    static double nook(Rock r, int x, int y, int z) {
        int n = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            if (r.full(x + dx, y + 1, z + dz)) n += 2;
            else if (r.full(x + 2 * dx, y + 1, z + 2 * dz)) n++;
        }
        return clamp((n - 2) / 8.0);
    }

    /** 0 to 1: how near the lip of a drop of three blocks or more a floor spot lies: on it 1, a block back 0.7. */
    static double lip(Rock r, int x, int y, int z) {
        double best = 0;
        for (int d = 2; d < 6; d++) for (int k = 1; k <= 2; k++) {
            int a = x + k * DX[d], c = z + k * DZ[d];
            if (!r.open(a, y, c)) break;
            if (r.open(a, y - 1, c) && r.open(a, y - 2, c) && r.open(a, y - 3, c)) best = Math.max(best, k == 1 ? 1 : 0.7);
        }
        return best;
    }

    /**
     * 0 to 1: how much ground a garden has round a floor spot: the columns within two blocks whose floor lies within a
     * block of its own, 0 on a cliff's narrow steps (under 9 of the 25), 1 on a ledge or a floor (15 and more).
     */
    static double ground(Rock r, int x, int y, int z) {
        int n = 0;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int a = x + dx, c = z + dz;
            for (int b = y + 1; b >= y - 1; b--) {
                byte k = r.kind(a, b - 1, c);
                if (r.kind(a, b, c) != OPEN && r.kind(a, b, c) != SLAB || k != ROCK && k != SOLID && k != SLAB) continue;
                n++;
                break;
            }
        }
        return clamp((n - 8) / 7.0);
    }

    /** What the place adds to the gardens' noise: the best of the three, and a little for each of the others. */
    static double worth(double shore, double nook, double lip) {
        double a = SHORE * shore, b = NOOK * nook, c = LIP * lip, best = Math.max(a, Math.max(b, c));
        return best + 0.25 * (a + b + c - best);
    }

    /** The gardens' noise at a place, about -0.8 to 0.8: patches, more of them where the rift is lush. */
    private static double garden(Noises n, double x, double y, double z) {
        return 0.80 * n.garden().noise3(x / GARDEN, y / GARDEN_UP, z / GARDEN) + 0.45 * n.lush().noise3(x / LUSH, y / LUSH_UP, z / LUSH);
    }

    // ------------------------------------------------------------------------------------------------ the plan
    /** Plans the chunk whose columns start at {@code r}'s (x0, z0): everything that grows in it goes to {@code out}. */
    public static void plan(Rock r, long seed, Rift rift, Sink out) {
        r.flood();
        Noises n = noises(seed);
        boolean[] stood = new boolean[256 * r.ny];      // spots of the chunk already grown on
        crystals(r, n, seed, rift, out, stood);
        plants(r, n, seed, rift, out, stood);
        vines(r, n, seed, rift, out, stood);
        lichen(r, n, seed, rift, out, stood);
    }

    private static int own(Rock r, int x, int y, int z) { return ((y - r.y0) * 16 + (z - r.z0)) * 16 + (x - r.x0); }

    private static double roll(long seed, long salt, int x, int y, int z) { return Hashing.unit(Hashing.mix(seed ^ salt, x, y, z)); }

    /** The floor plants, by {@link #worth} and the gardens' noise. */
    private static void plants(Rock r, Noises n, long seed, Rift rift, Sink out, boolean[] stood) {
        for (int y = r.y0 + 1; y < r.y0 + r.ny - 2; y++) for (int z = r.z0; z < r.z0 + 16; z++) for (int x = r.x0; x < r.x0 + 16; x++) {
            if (!r.open(x, y, z)) continue;
            byte under = r.kind(x, y - 1, z);
            if (under != ROCK && under != SLAB || stood[own(r, x, y, z)]) continue;
            double noise = garden(n, x, y, z);
            if (noise + worth(1, 1, 1) <= START) continue;
            double shore = shore(r, x, y, z), nook = nook(r, x, y, z), lip = lip(r, x, y, z);
            if (lip > 0 && rift.bridge(x, y - 1, z)) lip = 0;
            double g = noise + worth(shore, nook, lip) - START - CLIFF * (1 - ground(r, x, y, z));
            if (g <= 0 || !rift.at(x, y, z) || washed(r, x, y, z)) continue;
            double fill = FILL * smooth(g / FULL);
            if (roll(seed, 0x6A2DE1L, x, y, z) >= fill) continue;
            // the garden's plants: its place's own first, another kind in its share of the gardens
            double k = n.kind().noise3(x / 17.0, y / 12.0, z / 17.0), u = roll(seed, 0x51DEL, x, y, z);
            boolean tall = r.open(x, y + 1, z) && r.open(x, y + 2, z);
            double pagoda = tall ? 0.05 + 0.95 * nook * (1 - 0.6 * lip) + 0.35 * Math.max(0, k) - 0.25 * (shore == 1 ? 1 : 0) : 0;
            double bell = 0.10 + 0.75 * shore + 0.60 * lip - 0.8 * k;
            double mushroom = 0.45 + 0.8 * k;
            pagoda = Math.max(0, pagoda);
            bell = Math.max(0.03, bell);
            mushroom = Math.max(0.03, mushroom);
            u *= pagoda + bell + mushroom;
            Growth what = u < pagoda ? Growth.PAGODA : u < pagoda + bell ? Growth.GLOWBELL : Growth.MUSHROOM;
            out.grow(what, x, y, z, 0);
            stood[own(r, x, y, z)] = true;
            if (what == Growth.PAGODA) stood[own(r, x, y + 1, z)] = true;
        }
    }

    /**
     * Whether water running from a fall's foot would wash a plant off this floor: a fall that lands on the floor within
     * six blocks, at this height or just over it, with no pool there to take it.
     */
    private static boolean washed(Rock r, int x, int y, int z) {
        if (r.wet(x, y, z) > REACH) return false;
        for (int dx = -REACH; dx <= REACH; dx++) for (int dz = -REACH; dz <= REACH; dz++) {
            if (Math.abs(dx) + Math.abs(dz) > REACH) continue;
            for (int dy = 0; dy <= 1; dy++)
                if (r.kind(x + dx, y + dy, z + dz) == FALL && (r.full(x + dx, y + dy - 1, z + dz) || r.kind(x + dx, y + dy - 1, z + dz) == SLAB)) return true;
        }
        return false;
    }

    /** Sapphire, on the rift's rock within {@link #CRYSTAL_REACH} steps of the water and in it, in clusters. */
    private static void crystals(Rock r, Noises n, long seed, Rift rift, Sink out, boolean[] stood) {
        for (int y = r.y0 + 1; y < r.y0 + r.ny - 1; y++) for (int z = r.z0; z < r.z0 + 16; z++) for (int x = r.x0; x < r.x0 + 16; x++) {
            byte here = r.kind(x, y, z);
            if (here != OPEN && here != WATER) continue;
            int w = here == WATER ? 0 : r.wet(x, y, z);
            if (w > CRYSTAL_REACH) continue;
            // the rock's side it grows out of: the floor first, then a wall, then what hangs over it
            int on = -1;
            double best = 0;
            for (int d = 0; d < 6; d++) {
                if (r.kind(x + DX[d], y + DY[d], z + DZ[d]) != ROCK) continue;
                double v = (d == DOWN ? 1.0 : d == UP ? 0.3 : 0.8) * (0.5 + 0.5 * roll(seed, 0x5A00L + d, x, y, z));
                if (v > best) { best = v; on = d; }
            }
            if (on < 0) continue;
            double c = 1.1 * n.crystals().noise3(x / CRYSTALS, y / CRYSTALS, z / CRYSTALS) - CRYSTAL_START - (w == CRYSTAL_REACH ? 0.08 : 0);
            if (c <= 0 || !rift.at(x, y, z)) continue;
            double heart = smooth(c / 0.22);
            if (roll(seed, 0x5A99L, x, y, z) >= CRYSTAL_FILL * (0.35 + 0.65 * heart)) continue;
            double size = heart * 0.75 + 0.45 * roll(seed, 0x5AFEL, x, y, z);
            Growth what = size > 0.80 ? Growth.CLUSTER : size > 0.58 ? Growth.LARGE_BUD : size > 0.34 ? Growth.MEDIUM_BUD : Growth.SMALL_BUD;
            out.grow(what, x, y, z, on ^ 1);
            stood[own(r, x, y, z)] = true;
        }
    }

    /** The vines: groups under the edges of what hangs over the rift, more over water and gardens, longest in a group's middle. */
    private static void vines(Rock r, Noises n, long seed, Rift rift, Sink out, boolean[] stood) {
        for (int y = r.y0 + 4; y < r.y0 + r.ny - 2; y++) for (int z = r.z0; z < r.z0 + 16; z++) for (int x = r.x0; x < r.x0 + 16; x++) {
            if (!r.open(x, y, z) || r.kind(x, y + 1, z) != ROCK) continue;
            double v = 0.85 * n.vines().noise3(x / VINES, y / (2 * VINES), z / VINES) + 0.40 * n.lush().noise3(x / LUSH, y / LUSH_UP, z / LUSH);
            if (v + 0.75 <= VINE_START) continue;
            // the edge of the rock it hangs from: open air beside that rock, the nearer the better
            double edge = 0;
            for (int d = 2; d < 6; d++) for (int k = 1; k <= 2; k++)
                if (r.open(x + k * DX[d], y + 1, z + k * DZ[d]) && r.open(x + k * DX[d], y + 2, z + k * DZ[d])) edge = Math.max(edge, k == 1 ? 1 : 0.6);
            int room = 0;
            while (room < 24 && r.open(x, y - room, z)) room++;
            if (room < 4) continue;
            byte under = r.kind(x, y - room, z);
            double over = under == WATER ? 1 : room < 24 ? Math.max(0, garden(n, x, y - room + 1, z)) : 0;
            double g = v + 0.42 * edge + 0.33 * over - VINE_START;
            if (g <= 0 || !rift.at(x, y, z)) continue;
            double heart = smooth(g / 0.25);
            if (roll(seed, 0x71E5L, x, y, z) >= VINE_FILL * heart) continue;
            int most = Math.min(VINE_MAX, room - 2);
            int length = Math.max(1, Math.min(most, (int) Math.round(VINE_MIN + (VINE_MAX - VINE_MIN) * (0.55 * heart + 0.45 * roll(seed, 0x71E7L, x, y, z)) * 0.95)));
            boolean free = true;
            for (int k = 0; k < length && free; k++) free = !stood[own(r, x, y - k, z)];
            if (!free || rift.bridge(x, y + 1, z)) continue;
            out.grow(Growth.VINE, x, y, z, length);
            for (int k = 0; k < length; k++) stood[own(r, x, y - k, z)] = true;
        }
    }

    /** The lichen: patches over the walls and vaults, most round the gardens and by falling water. */
    private static void lichen(Rock r, Noises n, long seed, Rift rift, Sink out, boolean[] stood) {
        for (int y = r.y0 + 1; y < r.y0 + r.ny - 1; y++) for (int z = r.z0; z < r.z0 + 16; z++) for (int x = r.x0; x < r.x0 + 16; x++) {
            if (!r.open(x, y, z) || stood[own(r, x, y, z)]) continue;
            int faces = 0;
            for (int d = UP; d < 6; d++) if (r.kind(x + DX[d], y + DY[d], z + DZ[d]) == ROCK) faces |= 1 << d;
            if (faces == 0) continue;
            double l = 0.75 * n.lichen().noise3(x / LICHEN, y / LICHEN, z / LICHEN) + 0.55 * garden(n, x, y, z);
            if (l + 0.20 <= LICHEN_START) continue;
            int w = r.wet(x, y, z);
            if (w <= REACH) l += 0.20 * (1 - w / (REACH + 1.0));
            l -= LICHEN_START;
            if (l <= 0 || !rift.at(x, y, z)) continue;
            if (roll(seed, 0x11C4L, x, y, z) >= LICHEN_FILL * (0.25 + 0.75 * smooth(l / 0.20))) continue;
            out.grow(Growth.LICHEN, x, y, z, faces);
        }
    }

    private static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    private static double smooth(double v) {
        double t = clamp(v);
        return t * t * (3 - 2 * t);
    }
}
