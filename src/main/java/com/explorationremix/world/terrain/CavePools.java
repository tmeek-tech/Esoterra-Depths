package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

/**
 * Ponds in the caves close under the wet lands, with shores to walk on (0.51.3; Taran: "give the river caves some shores to
 * walk on"): still water up to nine blocks across, each where the cave has the most room for it thereabouts. Where the floor is
 * uneven its water lies level with the middle: what is a step higher is cut down, what is lower fills, and a step down beside
 * it is banked up. Along one wall of a passage a shore stays, two to four blocks wide, and on the other the water may lap at
 * the rock; that side turns slowly from one stretch of a cave to the next. No pond cuts a cave in two: round each there is a
 * way with dry feet. The pack's own water gets such shores too where it is shallow: its bed comes up there. (From 0.49.3 on
 * pools were dug into level floors alone and filled a passage from side to side.)
 *
 * <p>Works on rows of bits for a chunk and the eight round it, bit {@code x + PAD} of a row for the block at {@code x} counted
 * from the chunk's corner. Each chunk lays its own blocks alone, by what the rock was before any ponds: every pond is so small
 * that each chunk with a part of it sees all of it, and what the chunks made before this one have {@link #fill changed} is
 * {@link #restore given back} first. So the same comes of it whichever chunk is made first.
 */
public final class CavePools {
    /** How much is looked at round a chunk, and how wide that makes a row. */
    public static final int PAD = 16, WIDE = 16 + 2 * PAD;
    /** The farthest from a wall a bank reaches, and from the water its shore's ground. */
    private static final int WIDEST = 5, GROUND = 3;
    /** The fewest blocks a pond has, and how far from each other the middles of two lie that are not so many rows apart. */
    private static final int LEFT = 6, BETWEEN = 11, APART = 4;
    /** How many of the 25 blocks round a middle are floor at least, give or take a step. */
    private static final int ROOM = 17;
    /** The deepest water of the pack's whose bed comes up to a shore, and how wide it has to be for that. */
    private static final int DEEPEST = 3, SLIGHT = 4;
    /** The narrowest passage that has ponds. */
    private static final double NARROW = 3.4;

    /** Whether a block lies in the caves that have pools and shores. */
    @FunctionalInterface
    public interface Where { boolean has(int x, int y, int z); }

    /** Takes what a block of the chunk becomes. */
    public interface Blocks {
        /** Still water, in open space or in a floor; {@code top} at the pond's surface. */
        void water(int x, int y, int z, boolean top);

        /** A block of a floor over a pond's water, which goes. */
        void cut(int x, int y, int z);

        /** The rock under such water. */
        void bed(int x, int y, int z);

        /** The top of the floor by the water: the shore's ground. */
        void shore(int x, int y, int z);

        /** A block of a bank, from the water's bed up; {@code top} for its uppermost, {@code walked} if that is over the water. */
        void bank(int x, int y, int z, boolean top, boolean walked);

        /** A block that holds water back with nothing under it: of what does not fall. */
        void plug(int x, int y, int z);
    }

    /** What lies round a place out to {@link #WIDEST}, the nearest first: how far along x and z, how far off, and the way there. */
    private static final int[] DX, DZ;
    private static final double[] FAR, WX, WZ;
    static {
        int r = WIDEST, w = 2 * r + 1;
        int[] at = IntStream.range(0, w * w).filter(i -> i != w * w / 2 && Math.hypot(i % w - r, i / w - r) < r + 0.3).boxed()
                .sorted((a, b) -> Double.compare(Math.hypot(a % w - r, a / w - r), Math.hypot(b % w - r, b / w - r))).mapToInt(i -> i).toArray();
        DX = new int[at.length];
        DZ = new int[at.length];
        FAR = new double[at.length];
        WX = new double[at.length];
        WZ = new double[at.length];
        for (int k = 0; k < at.length; k++) {
            DX[k] = at[k] % w - r;
            DZ[k] = at[k] / w - r;
            FAR[k] = Math.hypot(DX[k], DZ[k]);
            WX[k] = DX[k] / FAR[k];
            WZ[k] = DZ[k] / FAR[k];
        }
    }

    private final WetCaves wet;
    private final Where where;
    private final int low, high, minX, minZ;
    /** For each of the three rows of chunks, the blocks in those of them that stay as they are. */
    private final long[] fixed = new long[3];
    private final long[] rock, water, odd;
    /** The ponds' surfaces, whose banks are planned with them, rows as in {@code water}. */
    private final long[] laid;
    /** The chunk's own rows that have changed, and how each was ({@link #row}). */
    private final BitSet noted = new BitSet();
    private long[] before = new long[32];
    private int rows;

    /**
     * @param low  the lowest row there is, {@code high} the highest; floors up to three rows off them are looked at
     * @param done the chunks beside this one that have been made already without it being known what they were before, a bit for
     *             each: 0 for the one at the lowest x and z, 1 for the next along x and so on to 8; nothing counts on those
     * @param rock the full blocks, {@code water} the still water and {@code odd} what is neither and no pool may cover (rails,
     *             chests, lava), each row at {@code (y - low) * WIDE + z + PAD}; the first two are changed to what the pools
     *             leave
     */
    public CavePools(WetCaves wet, Where where, int low, int high, int minX, int minZ, int done, long[] rock, long[] water, long[] odd) {
        this.wet = wet;
        this.where = where;
        this.low = low;
        this.high = high;
        this.minX = minX - PAD;
        this.minZ = minZ - PAD;
        this.rock = rock;
        this.water = water;
        this.odd = odd;
        laid = new long[water.length];
        for (int i = 0; i < 9; i++) if ((done >> i & 1) != 0) fixed[i / 3] |= 0xFFFFL << 16 * (i % 3);
    }

    /** As many rows as a pool's rock, water or odd blocks take between two heights, empty. */
    public static long[] rows(int low, int high) { return new long[(high - low + 1) * WIDE]; }

    /**
     * Lays the ponds, then the banks and shores of all the water, each as far as it lies in the chunk.
     *
     * @return what the rows of the chunk were that have changed, for the chunks beside it ({@link #restore})
     */
    public long[] fill(Blocks out) {
        // all are planned by the rock as it was before any: so none goes by what another has changed
        List<Pond> ponds = new ArrayList<>();
        plan(ponds);
        for (Pond pond : ponds) lay(pond.cells, pond.y, out);
        seal(out);
        for (int y = high - 3; y >= low + DEEPEST + 1; y--) edge(y, out);
        return Arrays.copyOf(before, rows);
    }

    // --------------------------------------------------------------------------------------- what was there before

    private static final int LOWEST = -2048;

    /** Keeps a row of the chunk's own as it is, before it changes for the first time. */
    private void note(int y, int z) {
        int i = (y - low) * WIDE + z;
        if (z < PAD || z >= PAD + 16 || noted.get(i)) return;
        noted.set(i);
        if (rows == before.length) before = Arrays.copyOf(before, 2 * rows);
        before[rows++] = (long) (y - LOWEST) << 36 | (long) (z - PAD) << 32 | (rock[i] >>> PAD & 0xFFFF) << 16 | water[i] >>> PAD & 0xFFFF;
    }

    /**
     * Gives a chunk beside this one back what it was before its own pools.
     *
     * @param was what {@link #fill} gave for it
     * @param dx  how many chunks off it lies, -1 to 1, {@code dz} likewise
     */
    public static void restore(long[] was, int dx, int dz, int low, int high, long[] rock, long[] water) {
        int shift = PAD + 16 * dx;
        for (long row : was) {
            int y = (int) (row >>> 36) + LOWEST;
            if (y < low || y > high) continue;
            int i = (y - low) * WIDE + (int) (row >>> 32 & 15) + PAD + 16 * dz;
            long all = 0xFFFFL << shift;
            rock[i] = rock[i] & ~all | (row >>> 16 & 0xFFFF) << shift;
            water[i] = water[i] & ~all | (row & 0xFFFF) << shift;
        }
    }

    // ------------------------------------------------------------------------------------------------- the ponds

    /** A pond as it will be laid: the height of its water, and its blocks. */
    private record Pond(int y, long[] cells) {}

    /**
     * Plans the ponds that reach into the chunk. Their middles are floors with room all round that come before any other such
     * place within {@value #BETWEEN} blocks ({@link WetCaves#pondRank}): ponds so lie in the open parts of a cave, about as far
     * from each other everywhere, and no two can touch. All of it goes by what lies within {@value #PAD} blocks of a pond's own,
     * so each chunk that has a part of one comes to the same.
     */
    private void plan(List<Pond> ponds) {
        int reach = WetCaves.POND, from = PAD - reach - BETWEEN + 1, to = PAD + 16 + reach + BETWEEN - 1, n = 0;
        int[] xs = new int[256], ys = new int[256], zs = new int[256];
        double[] ranks = new double[256];
        long inside = (1L << to) - (1L << from);
        for (int y = low + DEEPEST + 2; y <= high - 5; y++) {
            int at = (y - low) * WIDE;
            long[] walk = null;
            for (int z = from; z < to; z++) {
                long floor = rock[at + z] & level(at + z) & inside & ~fixed[z >> 4];
                if (floor == 0) continue;
                if (walk == null) walk = walk(at);
                for (long c = floor & whole(walk[z - 1]) & whole(walk[z]) & whole(walk[z + 1]); c != 0; c &= c - 1) {
                    int x = Long.numberOfTrailingZeros(c), room = 0, flat = 0;
                    boolean wet = false;
                    for (int dz = -2; dz <= 2; dz++) {
                        room += Long.bitCount(walk[z + dz] >>> x - 2 & 31);
                        flat += Long.bitCount((rock[at + z + dz] & level(at + z + dz)) >>> x - 2 & 31);
                        for (int dy = -2; dy <= 1; dy++) wet |= (water[at + dy * WIDE + z + dz] >>> x - 2 & 31) != 0;
                    }
                    if (wet || room < ROOM || !where.has(minX + x, y, minZ + z)) continue;
                    if (n == xs.length) {
                        xs = Arrays.copyOf(xs, 2 * n);
                        ys = Arrays.copyOf(ys, 2 * n);
                        zs = Arrays.copyOf(zs, 2 * n);
                        ranks = Arrays.copyOf(ranks, 2 * n);
                    }
                    xs[n] = x;
                    ys[n] = y;
                    zs[n] = z;
                    ranks[n++] = this.wet.pondRank(minX + x, minZ + z) + 0.2 * (room + flat);
                }
            }
        }
        for (int i = 0; i < n; i++) {
            if (Math.min(xs[i], zs[i]) < PAD - reach || Math.max(xs[i], zs[i]) >= PAD + 16 + reach) continue;
            boolean first = true;
            for (int k = 0; k < n && first; k++) {
                int dx = xs[k] - xs[i], dz = zs[k] - zs[i];
                first = ranks[k] <= ranks[i] || Math.abs(ys[k] - ys[i]) > APART || dx * dx + dz * dz >= BETWEEN * BETWEEN;
            }
            Pond pond = first ? pond(xs[i], ys[i], zs[i]) : null;
            if (pond != null) ponds.add(pond);
        }
    }

    /** The blocks at a height where the floor could be water, a shore left out on one side. */
    private long[] cells(long[] here, int y) {
        int at = (y - low) * WIDE;
        long[] walk = null, cells = new long[WIDE];
        for (int z = 1; z < WIDE - 1; z++) {
            if (here[z] == 0) continue;
            int i = at + z, up = i + WIDE, down = i - WIDE;
            // floors a step up, level with the water, and one or two steps down, with room to stand over it
            long room = ~(rock[up + WIDE] | water[up + WIDE]), floor = rock[i] & rock[down] & rock[down - WIDE] | ~(rock[up] | rock[i]) & (rock[down] | rock[down - WIDE]);
            // none beside the pack's own water, nor over or under it, and not the step one comes down by
            long wet = 0, odds = odd[up + WIDE] | odd[up] | odd[i] | odd[down], step = rock[up] & (above(up + WIDE - 1) | above(up + WIDE + 1) | above(up + WIDE) << 1 | above(up + WIDE) >>> 1);
            for (int dy = -2; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                long w = water[i + dy * WIDE + dz];
                wet |= w | w << 1 | w >>> 1;
            }
            for (long c = here[z] & room & floor & ~(wet | odds | step); c != 0; c &= c - 1) {
                int x = Long.numberOfTrailingZeros(c);
                if (!where.has(minX + x, y, minZ + z)) continue;
                if (walk == null) walk = walk(at);
                if (bank(walk, x, y, z) < 1 && across >= NARROW) cells[z] |= Long.lowestOneBit(c);
            }
        }
        return cells;
    }

    /** The pond round a middle, or null if none would hold there or leave a way past it. */
    @Nullable
    private Pond pond(int mx, int y, int mz) {
        int reach = WetCaves.POND, at = (y - low) * WIDE;
        long[] here = new long[WIDE];
        for (int z = mz - reach; z <= mz + reach; z++) for (int x = mx - reach; x <= mx + reach; x++)
            if (wet.pondReaches(minX + mx, minZ + mz, minX + x, minZ + z)) here[z] |= 1L << x & ~fixed[z >> 4];
        long[] walk = walk(at), best = null;
        for (long[] part : parts(cells(here, y), true)) {
            for (int left = -1, now = count(part); now != left; now = count(part)) {
                left = now;
                passable(walk, part, at);
                wide(part);
                hold(part, at);
            }
            if (count(part) >= LEFT && (best == null || count(part) > count(best))) best = part;
        }
        return best == null ? null : new Pond(y, best);
    }

    /** Leaves only the water that is two blocks wide both ways somewhere: no single holes and no threads of it. */
    private static void wide(long[] pool) { System.arraycopy(broad(pool, 2), 0, pool, 0, WIDE); }

    /** What is neither rock nor water at a height, in a row. */
    private long open(int i) { return ~(rock[i] | water[i]) & (1L << WIDE) - 1; }

    /** The floors at a height, in a row: rock with two blocks of room over it. */
    private long above(int i) { return rock[i] & ~(rock[i + WIDE] | water[i + WIDE] | rock[i + 2 * WIDE]); }

    /**
     * Leaves only the water that would stay: with rock beside it, more of the same, or a step down that can be banked up,
     * which is one that does not go down any farther next to it and leaves room to walk over it.
     */
    private void hold(long[] pool, int at) {
        for (boolean gone = true; gone; ) {
            gone = false;
            long[] runs = new long[WIDE], under = new long[WIDE];
            for (int z = 0; z < WIDE; z++) under[z] = open(at - WIDE + z) & ~pool[z];
            under = round(under, false);
            for (int z = 0; z < WIDE; z++) runs[z] = open(at + z) & ~pool[z] & (under[z] | odd[at + z] | fixed[z >> 4] | rock[at + WIDE + z] | rock[at + 2 * WIDE + z]);
            runs = round(runs, false);
            for (int z = 0; z < WIDE; z++) {
                long off = pool[z] & (runs[z] | under[z] & open(at - WIDE + z));
                if (off == 0) continue;
                pool[z] &= ~off;
                gone = true;
            }
        }
    }

    /** Turns the floors of a pond to water, and banks up what lies a step lower beside it. */
    private void lay(long[] pool, int y, Blocks out) {
        int at = (y - low) * WIDE;
        long own = 0xFFFFL << PAD;
        long[] beside = round(pool, true);
        // deeper away from the edges, where the rock is thick enough
        long[] deep = new long[WIDE];
        for (int z = 1; z < WIDE - 1; z++) {
            int down = at - WIDE + z;
            deep[z] = open(down) & pool[z] | whole(pool[z - 1]) & whole(pool[z]) & whole(pool[z + 1])
                    & whole(rock[down - 1]) & whole(rock[down]) & whole(rock[down + 1]) & rock[down - WIDE] & rock[down - 2 * WIDE];
        }
        for (int z = 0; z < WIDE; z++) {
            if (beside[z] == 0) continue;
            int i = at + z;
            long raise = beside[z] & ~pool[z] & open(i) & ~odd[i] & rock[i - WIDE], cut = pool[z] & rock[i + WIDE];
            if (pool[z] != 0) note(y, z);
            if (raise != 0) note(y, z);
            if (cut != 0) note(y + 1, z);
            if (deep[z] != 0) note(y - 1, z);
            rock[i] = rock[i] & ~pool[z] | raise;
            water[i] |= pool[z];
            laid[i] |= pool[z];
            rock[i + WIDE] &= ~cut;
            rock[i - WIDE] &= ~deep[z];
            water[i - WIDE] |= deep[z];
            if (z < PAD || z >= PAD + 16) continue;
            for (long c = (pool[z] | raise) & own; c != 0; c &= c - 1) {
                long bit = Long.lowestOneBit(c);
                int x = minX + Long.numberOfTrailingZeros(c), depth = (deep[z] & bit) != 0 ? 2 : 1;
                if ((raise & bit) != 0) {
                    out.bank(x, y, minZ + z, true, true);
                    continue;
                }
                if ((cut & bit) != 0) out.cut(x, y + 1, minZ + z);
                out.water(x, y, minZ + z, true);
                if (depth == 2) out.water(x, y - 1, minZ + z, false);
                // (never loose ground over a hole)
                if ((rock[i - (depth + 1) * WIDE] & bit) != 0) out.bed(x, y - depth, minZ + z);
            }
        }
    }

    /**
     * Lets no still water run out of its bed. What lies a step lower beside its surface is banked up if there is room left to
     * walk over that; at a chunk's edge, room or not, up to two steps, as the chunk beside it may have been made before the world
     * was loaded again: its ponds are no longer known then, and this one may not go on with them. Where the way down is farther,
     * and where there is nothing under it, the outermost of the water itself gives way to a bank. All of it is worked out for the
     * chunks round this one as well, since the shores near its edges go by it, and laid in this one alone.
     */
    private void seal(Blocks out) {
        long own = 0xFFFFL << PAD, all = (1L << WIDE - 1) - 2, edges = 0x800180018001L;
        for (int y = low + 2; y < high - 1; y++) for (int z = 1; z < WIDE - 1; z++) {
            int i = (y - low) * WIDE + z;
            long beside = still(i - 1) | still(i + 1) | still(i) << 1 | still(i) >>> 1;
            for (long c = beside & open(i) & ~(odd[i] | fixed[z >> 4]) & all; c != 0; c &= c - 1) {
                long bit = Long.lowestOneBit(c);
                int x = Long.numberOfTrailingZeros(c), from = y;
                boolean known = (edges & bit) == 0 && (z + 1 & 15) > 1; // what lies on that side of it
                if (known && ((rock[i + WIDE] | rock[i + 2 * WIDE]) & bit) != 0) continue; // no room left to walk over it
                if ((rock[i - WIDE] & bit) == 0) {
                    if (known || (rock[i - 2 * WIDE] & bit) == 0) continue;
                    from--;
                }
                int bx = minX + x, bz = minZ + z;
                if (!where.has(bx, y, bz) && !where.has(bx - 1, y, bz) && !where.has(bx + 1, y, bz) && !where.has(bx, y, bz - 1) && !where.has(bx, y, bz + 1)) continue;
                for (int h = from; h <= y; h++) bank(x, h, z, bit, true, h == y, true, out);
            }
        }
        for (int y = low + 2; y < high - 1; y++) for (int z = 1; z < WIDE - 1; z++) {
            int i = (y - low) * WIDE + z;
            if (water[i] == 0) continue;
            for (long c = water[i] & (open(i - 1) | open(i + 1) | open(i) << 1 | open(i) >>> 1 | open(i - WIDE)) & ~fixed[z >> 4] & all; c != 0; c &= c - 1) {
                long bit = Long.lowestOneBit(c);
                int x = Long.numberOfTrailingZeros(c), from = y;
                if (!where.has(minX + x, y, minZ + z)) continue;
                while (from > low + 1 && (water[(from - 1 - low) * WIDE + z] & bit) != 0) from--;
                for (int h = from; h <= y; h++) bank(x, h, z, bit, (rock[(h - 1 - low) * WIDE + z] & bit) != 0, h == y, (water[i + WIDE] & bit) == 0, out);
            }
        }
    }

    /** Makes a block a bank's, and lays it if it is the chunk's own; {@code held} if something is under it. */
    private void bank(int x, int y, int z, long bit, boolean held, boolean top, boolean walked, Blocks out) {
        int i = (y - low) * WIDE + z;
        note(y, z);
        rock[i] |= bit;
        water[i] &= ~bit;
        if (x < PAD || x >= PAD + 16 || z < PAD || z >= PAD + 16) return;
        if (held) out.bank(minX + x, y, minZ + z, top, walked);
        else out.plug(minX + x, y, minZ + z);
    }

    /** The surface of still water at a height, in a row. */
    private long still(int i) { return water[i] & ~water[i + WIDE]; }

    /** The bits of a row whose own block and both neighbours in it are set. */
    private static long whole(long r) { return r & r << 1 & r >>> 1; }

    private static int count(long[] cells) {
        int n = 0;
        for (long r : cells) n += Long.bitCount(r);
        return n;
    }

    // ------------------------------------------------------------------------------------------------- the ways past them

    /** The floors one can stand on at a height, and the water that is level with them, in a row. */
    private long level(int i) { return (rock[i] | water[i]) & ~(rock[i + WIDE] | rock[i + 2 * WIDE] | water[i + WIDE]); }

    /** Where one can walk or swim on from the floors at a height, all its rows: on it, or a step up or down. What is left are walls. */
    private long[] walk(int at) {
        long[] r = new long[WIDE];
        for (int z = 0; z < WIDE; z++) r[z] = level(at + z) | level(at + z - WIDE) | level(at + z + WIDE) & rock[at + z + WIDE];
        return r;
    }

    /** What is joined to what in some rows, side to side, or by the corners too. */
    private static List<long[]> parts(long[] cells, boolean corners) {
        List<long[]> found = new ArrayList<>();
        long[] left = cells.clone();
        for (int z0 = 0; z0 < WIDE; z0++) while (left[z0] != 0) {
            long[] part = new long[WIDE];
            part[z0] = Long.lowestOneBit(left[z0]);
            for (boolean grew = true; grew; ) {
                grew = false;
                long[] more = round(part, corners);
                for (int z = 0; z < WIDE; z++) {
                    more[z] &= left[z];
                    if (more[z] != part[z]) grew = true;
                }
                part = more;
            }
            for (int z = 0; z < WIDE; z++) left[z] &= ~part[z];
            found.add(part);
        }
        return found;
    }

    /** Some blocks and those beside them, by the corners too or not. */
    private static long[] round(long[] cells, boolean corners) {
        long[] r = new long[WIDE];
        for (int z = 0; z < WIDE; z++) {
            long here = cells[z], up = z > 0 ? cells[z - 1] : 0, down = z < WIDE - 1 ? cells[z + 1] : 0, row = corners ? here | up | down : here;
            r[z] = (here | up | down | row << 1 | row >>> 1) & (1L << WIDE) - 1;
        }
        return r;
    }

    private static boolean meet(long[] a, long[] b) {
        for (int z = 0; z < WIDE; z++) if ((a[z] & b[z]) != 0) return true;
        return false;
    }

    /**
     * Takes from a pool's water what has to stay dry for one to get past it: where the floors round it would be cut off from
     * each other, the water along the shortest of the walls that lie between them.
     *
     * @param walk the floors and the water at its height ({@link #walk})
     */
    private void passable(long[] walk, long[] pool, int at) {
        long[] about = round(round(pool, true), true), land = new long[WIDE], walls = new long[WIDE];
        for (int z = 0; z < WIDE; z++) {
            land[z] = about[z] & walk[z] & ~water[at + z] & ~pool[z];
            walls[z] = about[z] & ~walk[z];
        }
        walls = round(walls, true);
        for (;;) {
            List<long[]> lands = parts(land, false);
            if (lands.size() < 2) return;
            long[] edge = new long[WIDE], best = null;
            for (int z = 0; z < WIDE; z++) edge[z] = pool[z] & walls[z];
            int least = Integer.MAX_VALUE;
            for (long[] e : parts(edge, false)) {
                int joins = 0, size = count(e);
                long[] beside = round(e, false);
                for (long[] l : lands) if (meet(l, beside)) joins++;
                if (joins > 1 && size < least) {
                    least = size;
                    best = e;
                }
            }
            if (best == null) return; // (nothing between them but other water, or a step too high)
            for (int z = 0; z < WIDE; z++) {
                pool[z] &= ~best[z];
                land[z] |= best[z];
            }
        }
    }

    // ------------------------------------------------------------------------------------------------- their edges

    /** How wide the passage is at the block {@link #bank} was last asked about, in blocks; far over any where a side of it is open. */
    private double across;
    /** The walls round a block, kept from one to the next. */
    private final int[] walls = new int[FAR.length];

    /**
     * How far a bank comes up at a block of a water's surface: 1 or more over the water, a little over 0 to a step under it. It
     * runs along one of the two walls of a passage and takes some two fifths of the way over to the other. Which wall it is
     * turns with {@link WetCaves#shoreTurn}. A floor that rises or falls by a step is no wall but shore enough by itself.
     *
     * @param walk the floors and the water at its height ({@link #walk})
     */
    private double bank(long[] walk, int x, int y, int z) {
        int bx = minX + x, bz = minZ + z, n = 0;
        // the way straight across the passage: where most of the walls near by lie, to either side
        double xx = 0, zz = 0, xz = 0;
        for (int k = 0; k < FAR.length; k++) {
            if ((walk[z + DZ[k]] >>> x + DX[k] & 1) != 0) continue;
            double heavy = 1 / (FAR[k] * FAR[k]);
            xx += heavy * WX[k] * WX[k];
            zz += heavy * WZ[k] * WZ[k];
            xz += heavy * WX[k] * WZ[k];
            walls[n++] = k;
        }
        across = 99;
        if (n == 0) return 0;
        double way = 0.5 * Math.atan2(2 * xz, xx - zz), ex = Math.cos(way), ez = Math.sin(way), turn = wet.shoreTurn(bx, bz);
        if (ex * Math.cos(turn) + ez * Math.sin(turn) < 0) {
            ex = -ex;
            ez = -ez;
        }
        double here = WIDEST + 1, there = WIDEST + 1;
        for (int i = 0; i < n; i++) {
            int k = walls[i];
            double to = WX[k] * ex + WZ[k] * ez;
            if (to > 0.7) here = Math.min(here, FAR[k]);
            else if (to < -0.7) there = Math.min(there, FAR[k]);
        }
        across = here + there - 1;
        return here > WIDEST ? 0 : Math.max(2, Math.min(4.2, across * wet.shoreWidth(bx, y, bz))) + 1 - here;
    }

    /** Lays the banks and the shores of the chunk's own share of the water at one height. */
    private void edge(int y, Blocks out) {
        int at = (y - low) * WIDE;
        long own = 0xFFFFL << PAD, near = (1L << 16 + 2 * GROUND) - 1 << PAD - GROUND;
        boolean any = false;
        for (int z = PAD - GROUND; z < PAD + 16 + GROUND && !any; z++) any = (water[at + z] & ~rock[at + WIDE + z] & ~water[at + WIDE + z] & near) != 0;
        if (!any) return;
        // the pack's own water where it is shallow and no mere thread, here and a little farther round than a shore's ground is asked about
        long[] wide = new long[WIDE], banked = new long[WIDE], walk = walk(at);
        for (int z = 0; z < WIDE; z++) wide[z] = level(at + z) & water[at + z] & ~laid[at + z];
        wide = broad(wide, SLIGHT);
        for (int z = PAD - GROUND - 1; z <= PAD + 16 + GROUND; z++) {
            wide[z] &= near | near << 1 | near >>> 1;
            for (long c = wide[z]; c != 0; c &= c - 1) {
                int x = Long.numberOfTrailingZeros(c);
                if (deep(x, y, z) > DEEPEST || !where.has(minX + x, y, minZ + z)) wide[z] &= ~Long.lowestOneBit(c);
                else if (bank(walk, x, y, z) >= 1) banked[z] |= Long.lowestOneBit(c);
            }
        }
        // and the threads of it that a bank would leave
        long[] left = new long[WIDE];
        for (int z = 0; z < WIDE; z++) left[z] = level(at + z) & water[at + z] & ~banked[z];
        left = broad(left, 2);
        for (int z = PAD - GROUND; z < PAD + 16 + GROUND; z++) banked[z] = (banked[z] | wide[z] & ~left[z]) & near;
        for (int z = PAD; z < PAD + 16; z++) for (long c = wide[z] & own; c != 0; c &= c - 1) {
            int x = Long.numberOfTrailingZeros(c), deep = deep(x, y, z), top = (banked[z] & Long.lowestOneBit(c)) != 0 ? y : bank(walk, x, y, z) > 0.25 ? y - 1 : y - deep;
            for (int h = y - deep + 1; h <= top; h++) {
                note(h, z);
                out.bank(minX + x, h, minZ + z, h == top, h == y);
            }
        }
        for (int z = PAD; z < PAD + 16; z++) {
            int up = at + WIDE + z;
            // the floor at the water's own height, or a step up from it
            long floors = level(at + z) & rock[at + z], steps = rock[up] & ~(rock[up + WIDE] | rock[up + 2 * WIDE] | water[up + WIDE]);
            for (long c = (floors | steps) & own; c != 0; c &= c - 1) {
                long bit = Long.lowestOneBit(c);
                int x = Long.numberOfTrailingZeros(c), step = (floors & bit) != 0 ? 0 : 1;
                if ((rock[at + (step - 1) * WIDE + z] & bit) == 0) continue; // never loose ground over a hole
                if (bySide(at, x, z, wet.shoreGround(minX + x, y, minZ + z) * GROUND - step, banked) && where.has(minX + x, y, minZ + z))
                    out.shore(minX + x, y + step, minZ + z);
            }
        }
    }

    /** How deep the water is under a block of its surface, over {@value #DEEPEST} if it is deeper or has no rock under it. */
    private int deep(int x, int y, int z) {
        int i = (y - low) * WIDE + z, deep = 1;
        while (deep <= DEEPEST && (water[i - deep * WIDE] >>> x & 1) != 0) deep++;
        return deep > DEEPEST || (rock[i - deep * WIDE] >>> x & 1) == 0 ? DEEPEST + 1 : deep;
    }

    /** What of some blocks lies in squares of them so many blocks wide. */
    private static long[] broad(long[] cells, int side) {
        long[] r = new long[WIDE];
        for (int z = 0; z <= WIDE - side; z++) {
            long square = -1;
            for (int k = 0; k < side; k++) for (int j = 0; j < side; j++) square &= cells[z + k] >>> j;
            for (int j = 1; j < side; j += j) square |= square << Math.min(j, side - j);
            for (int k = 0; k < side; k++) r[z + k] |= square;
        }
        return r;
    }

    /** Whether the open surface of water lies so near a block of its own height, or {@code banks} laid in it. */
    private boolean bySide(int at, int x, int z, double reach, long[] banked) {
        for (int k = 0; k < FAR.length && FAR[k] <= reach; k++) {
            int j = z + DZ[k];
            if (((level(at + j) & water[at + j] | banked[j]) >>> x + DX[k] & 1) != 0) return true;
        }
        return false;
    }
}
