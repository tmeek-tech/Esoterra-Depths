package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The still pools of the caves under swamps and along rivers, and their shores ({@link CavePools}), laid chunk by chunk into
 * caves cut from noise and into level passages: nothing runs off, nothing falls, one can walk past the water, and it is the
 * same whichever chunk is made first.
 */
class CavePoolsTest {
    private static final long SEED = 8675309L;
    /** The chunks made each way, and the rows there are. */
    private static final int CHUNKS = 9, LOW = 0, HIGH = 47;
    private static final int SIDE = 16 * (CHUNKS + 2);
    private static final byte OPEN = 0, ROCK = 1, WATER = 2, LOOSE = 3;
    private static final WetCaves WET = new WetCaves(SEED, (x, z) -> new Overhead.Surface(66, RootKind.NONE, false, true, Overhead.Cover.PLAINS, false, false), true, true);

    @FunctionalInterface
    private interface Open { boolean at(int x, int y, int z); }

    /** Caves in rock, one chunk wider all round than the chunks that are made. */
    private static final class Land {
        final byte[] at = new byte[SIDE * SIDE * (HIGH - LOW + 1)], was;

        Land(Open open) { this(open, (x, y, z) -> false); }

        /** {@code flooded}: where what is open holds water of the pack's own. */
        Land(Open open, Open flooded) {
            for (int y = LOW; y <= HIGH; y++) for (int z = -16; z < SIDE - 16; z++) for (int x = -16; x < SIDE - 16; x++)
                at[index(x, y, z)] = y <= LOW + 3 || y >= HIGH - 3 || !open.at(x, y, z) ? ROCK : flooded.at(x, y, z) ? WATER : OPEN;
            was = at.clone();
        }

        static int index(int x, int y, int z) { return ((y - LOW) * SIDE + z + 16) * SIDE + x + 16; }

        static boolean in(int x, int z) { return x >= -16 && z >= -16 && x < SIDE - 16 && z < SIDE - 16; }

        byte get(int x, int y, int z) { return y < LOW || y > HIGH || !in(x, z) ? ROCK : at[index(x, y, z)]; }

        /** Makes the chunks in an order, each as WetCavePoolsFeature would, {@code knowing} what the ones made before were. */
        Land make(List<int[]> order, boolean knowing) {
            Map<Integer, long[]> made = new HashMap<>();
            for (int[] c : order) {
                int minX = 16 * c[0], minZ = 16 * c[1];
                long[] rock = CavePools.rows(LOW, HIGH), water = CavePools.rows(LOW, HIGH), odd = CavePools.rows(LOW, HIGH);
                for (int y = LOW; y <= HIGH; y++) for (int z = 0; z < CavePools.WIDE; z++) for (int x = 0; x < CavePools.WIDE; x++) {
                    byte b = get(minX + x - CavePools.PAD, y, minZ + z - CavePools.PAD);
                    long bit = 1L << x;
                    int i = (y - LOW) * CavePools.WIDE + z;
                    if (b == ROCK || b == LOOSE) rock[i] |= bit;
                    if (b == WATER) water[i] |= bit;
                }
                int done = 0;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    int k = (c[1] + dz) * 100 + c[0] + dx;
                    long[] was = made.get(k);
                    if (was != null && knowing) CavePools.restore(was, dx, dz, LOW, HIGH, rock, water);
                    else if (was != null) done |= 1 << 3 * (dz + 1) + dx + 1;
                }
                long[] was = new CavePools(WET, (x, y, z) -> true, LOW, HIGH, minX, minZ, done, rock, water, odd).fill(new CavePools.Blocks() {
                    @Override public void water(int x, int y, int z, boolean top) { lay(x, y, z, WATER); }
                    @Override public void cut(int x, int y, int z) { lay(x, y, z, OPEN); }
                    @Override public void bed(int x, int y, int z) { lay(x, y, z, LOOSE); }
                    @Override public void shore(int x, int y, int z) { lay(x, y, z, LOOSE); }
                    @Override public void bank(int x, int y, int z, boolean top, boolean walked) { lay(x, y, z, LOOSE); }
                    @Override public void plug(int x, int y, int z) { lay(x, y, z, ROCK); }

                    void lay(int x, int y, int z, byte b) {
                        assertTrue(x >> 4 == c[0] && z >> 4 == c[1], "another chunk's block");
                        at[index(x, y, z)] = b;
                    }
                });
                made.put(c[1] * 100 + c[0], was);
            }
            return this;
        }

        /** Whether one can stand on a block with dry feet. */
        boolean dry(int x, int y, int z) {
            byte b = get(x, y, z);
            return (b == ROCK || b == LOOSE) && get(x, y + 1, z) == OPEN && get(x, y + 2, z) == OPEN;
        }
    }

    private static List<int[]> order(int kind) {
        List<int[]> all = new ArrayList<>();
        for (int z = 0; z < CHUNKS; z++) for (int x = 0; x < CHUNKS; x++) all.add(new int[]{x, z});
        if (kind == 1) Collections.reverse(all);
        if (kind > 1) Collections.shuffle(all, new Random(kind));
        return all;
    }

    /** Caves with rough floors, as the pack's noise cuts them. */
    private static Open rough(long seed) {
        Perlin a = new Perlin(Hashing.mix(seed, 1, 0, 0)), b = new Perlin(Hashing.mix(seed, 2, 0, 0));
        return (x, y, z) -> a.noise3(x / 21.0, y / 11.0, z / 21.0) + 0.35 * b.noise3(x / 7.0, y / 6.0, z / 7.0) > 0.14;
    }

    /**
     * Passages that run on through all the chunks, side by side: 3 to 16 wide, 5 high, with level floors. Every 48 blocks they
     * turn off sharply to one side or the other, and here and there they widen to a room.
     */
    private static final int[] WIDTHS = {3, 4, 5, 6, 8, 11, 16};
    private static final int APART = 21, FLOOR = 20;

    private static Open passages(Perlin bend) {
        return (x, y, z) -> {
            int i = Math.floorDiv(z, APART);
            if (i < 0 || i >= WIDTHS.length || y <= FLOOR || y > FLOOR + 5) return false;
            int part = Math.floorDiv(x + 7 * i, 48), turn = Math.floorMod(x + 7 * i, 48);
            double free = Math.max(0, APART / 2.0 - 1.5 - WIDTHS[i] / 2.0), half = WIDTHS[i] / 2.0 + Math.max(0, 5 * bend.noise2(x / 20.0 + 40, i * 5));
            double mid = (part & 1) == 0 ? free : -free, was = -mid, from = turn < WIDTHS[i] ? Math.min(mid, was) : mid, to = turn < WIDTHS[i] ? Math.max(mid, was) : mid;
            double off = z + 0.5 - (i + 0.5) * APART + 1.2 * bend.noise2(x / 9.0, i * 7);
            return off > Math.max(from - half, -APART / 2.0 + 1) && off < Math.min(to + half, APART / 2.0 - 1);
        };
    }

    /** Water has rock or water under it and on its four sides, and what was laid by it has something to lie on. */
    private static int[] nothingRuns(Land land, String who) {
        int water = 0, loose = 0;
        // (a pool over the edge of the last chunk waits for the next one)
        for (int y = LOW + 1; y < HIGH; y++) for (int z = 1; z < 16 * CHUNKS - 1; z++) for (int x = 1; x < 16 * CHUNKS - 1; x++) {
            byte b = land.get(x, y, z);
            if (b != WATER && b != LOOSE) continue;
            String where = who + " at " + x + " " + y + " " + z;
            assertTrue(land.get(x, y - 1, z) != OPEN, (b == WATER ? "water over a hole, " : "loose ground over a hole, ") + where);
            if (b == LOOSE) {
                loose++;
                continue;
            }
            water++;
            assertTrue(land.get(x - 1, y, z) != OPEN && land.get(x + 1, y, z) != OPEN && land.get(x, y, z - 1) != OPEN && land.get(x, y, z + 1) != OPEN, "water that runs, " + where);
        }
        return new int[]{water, loose};
    }

    @Test
    void nothingRunsAndNothingFalls() {
        for (long seed : new long[]{1, 2, 3}) for (int kind = 0; kind < 3; kind++) {
            // also where the chunks made before are no longer known, as after the world was loaded again
            for (boolean knowing : new boolean[]{true, false}) {
                String who = "rough " + seed + ", order " + kind + (knowing ? "" : ", not knowing");
                int[] n = nothingRuns(new Land(rough(seed)).make(order(kind), knowing), who);
                System.out.println(who + ": " + n[0] + " water, " + n[1] + " loose");
                assertTrue(n[0] > 400 && n[1] > 400, Arrays.toString(n));
            }
        }
    }

    /**
     * Lakes of the pack's own, each at a level of its own, that end where the next begins, and some with nothing under them: there
     * they would run down into the caves.
     */
    private static Open lakes(long seed) {
        return (x, y, z) -> {
            long h = Hashing.mix(seed, Math.floorDiv(x + 5, 22), 9, Math.floorDiv(z + 9, 22));
            int top = 8 + (int) (30 * Hashing.unit(h, 2));
            return Hashing.unit(h, 1) < 0.5 && y <= top && y > top - 60 * Hashing.unit(h, 3);
        };
    }

    /** The pack's own water stays in its bed too, whichever chunk is made first. */
    @Test
    void lakesStayInTheirBeds() {
        for (long seed : new long[]{1, 2, 3}) {
            Land first = null;
            for (int kind = 0; kind < 3; kind++) {
                Land land = new Land(rough(seed), lakes(seed)).make(order(kind), true);
                String who = "lakes " + seed + ", order " + kind;
                int lake = 0, left = 0, differ = 0;
                for (int i = 0; i < land.at.length; i++) {
                    if (land.was[i] == WATER) {
                        lake++;
                        if (land.at[i] == WATER) left++;
                    }
                    if (first != null && first.at[i] != land.at[i]) differ++;
                }
                System.out.println(who + ": " + left + " of " + lake + " blocks of the lakes left, " + differ + " differ from the first order");
                nothingRuns(land, who);
                assertTrue(left > 0.6 * lake && lake > 5000, who);
                assertEquals(0, differ, who);
                if (first == null) first = land;
            }
            nothingRuns(new Land(rough(seed), lakes(seed)).make(order(1), false), "lakes " + seed + ", not knowing");
        }
    }

    /** However the water lies in a passage, one walks from end to end of it with dry feet. */
    @Test
    void dryWaysPastTheWater() {
        for (long seed : new long[]{1, 2, 3}) {
            Open open = passages(new Perlin(Hashing.mix(seed, 5, 0, 0)));
            for (int kind = 0; kind < 3; kind++) {
                Land land = new Land(open).make(order(kind), true);
                nothingRuns(land, "passages " + seed + ", order " + kind);
                for (int i = 0; i < WIDTHS.length; i++) {
                    int water = 0, floor = 0;
                    boolean[] reached = new boolean[16 * CHUNKS * APART];
                    ArrayDeque<int[]> next = new ArrayDeque<>();
                    for (int z = i * APART; z < (i + 1) * APART; z++) for (int x = 0; x < 16 * CHUNKS; x++) {
                        if (land.get(x, FLOOR, z) == WATER) water++;
                        if (land.get(x, FLOOR + 1, z) == OPEN) floor++;
                        if (x == 0 && land.dry(x, FLOOR, z)) next.add(new int[]{x, z});
                    }
                    int far = 0;
                    while (!next.isEmpty()) {
                        int[] p = next.poll();
                        int x = p[0], z = p[1], k = x * APART + z - i * APART;
                        if (x < 0 || x >= 16 * CHUNKS || z < i * APART || z >= (i + 1) * APART || reached[k] || !land.dry(x, FLOOR, z)) continue;
                        reached[k] = true;
                        far = Math.max(far, x);
                        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) next.add(new int[]{x + d[0], z + d[1]});
                    }
                    String who = "passage " + WIDTHS[i] + " wide, seed " + seed + ", order " + kind + ": " + water + " water of " + floor + ", dry to " + far;
                    if (kind == 0) System.out.println(who);
                    assertEquals(16 * CHUNKS - 1, far, who);
                    if (WIDTHS[i] >= 5) assertTrue(water > 0.05 * floor && water < 0.3 * floor, who);
                }
            }
        }
    }

    /** In rough caves too the floors that hung together before the water came do so after it, but for a nook here and there. */
    @Test
    void floorsHangTogether() {
        for (long seed : new long[]{1, 2, 3}) {
            Land land = new Land(rough(seed)), before = new Land(rough(seed));
            land.make(order(2), true);
            int[] was = ways(before), is = ways(land);
            Map<Integer, Map<Integer, Integer>> left = new HashMap<>();
            for (int i = 0; i < was.length; i++) if (was[i] > 0 && is[i] > 0) left.computeIfAbsent(was[i], k -> new HashMap<>()).merge(is[i], 1, Integer::sum);
            int all = 0, whole = 0;
            for (Map<Integer, Integer> parts : left.values()) {
                int n = parts.values().stream().mapToInt(k -> k).sum();
                if (n < 60) continue;
                all += n;
                whole += Collections.max(parts.values());
            }
            String who = "seed " + seed + ": " + whole + " of " + all + " dry floors still hang together";
            System.out.println(who);
            assertTrue(whole > 0.97 * all && all > 5000, who);
        }
    }

    /** The places one can stand on in the made chunks, by number the same where one can walk from one to the other, by steps of one block. */
    private static int[] ways(Land land) {
        int[] way = new int[land.at.length];
        int n = 0;
        ArrayDeque<int[]> next = new ArrayDeque<>();
        for (int y = LOW + 1; y < HIGH - 2; y++) for (int z = 0; z < 16 * CHUNKS; z++) for (int x = 0; x < 16 * CHUNKS; x++) {
            if (way[Land.index(x, y, z)] != 0 || !land.dry(x, y, z)) continue;
            n++;
            next.add(new int[]{x, y, z});
            while (!next.isEmpty()) {
                int[] p = next.poll();
                if (p[0] < 0 || p[2] < 0 || p[0] >= 16 * CHUNKS || p[2] >= 16 * CHUNKS || !land.dry(p[0], p[1], p[2])) continue;
                int i = Land.index(p[0], p[1], p[2]);
                if (way[i] != 0) continue;
                way[i] = n;
                for (int dy = -1; dy <= 1; dy++) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) next.add(new int[]{p[0] + d[0], p[1] + dy, p[2] + d[1]});
            }
        }
        return way;
    }

    /** What a chunk's neighbours have laid already changes nothing of what it lays itself. */
    @Test
    void theSameWhicheverChunkIsFirst() {
        for (long seed : new long[]{1, 2, 3}) {
            for (Open open : List.of(rough(seed), passages(new Perlin(Hashing.mix(seed, 5, 0, 0))))) {
                Land first = new Land(open).make(order(0), true);
                int laid = 0;
                for (int i = 0; i < first.at.length; i++) if (first.at[i] != first.was[i]) laid++;
                for (int kind = 1; kind < 4; kind++) {
                    Land other = new Land(open).make(order(kind), true);
                    int differ = 0;
                    for (int i = 0; i < first.at.length; i++) if (first.at[i] != other.at[i]) differ++;
                    String who = "seed " + seed + ", order " + kind + ": " + differ + " of " + laid + " differ";
                    System.out.println(who);
                    assertEquals(0, differ, who);
                }
            }
        }
    }
}
