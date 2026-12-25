package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of the swamps' ways into the caves ({@link SwampPools}, 0.45.9, Taran: "Can you build all three of those cave entrance
 * ideas please?") in a made-up swamp:
 * <ul>
 *     <li>swamps have them, open ones and ones a tree stands over, and no other land does;</li>
 *     <li>their water stays where it is: water or rock beside every block of it and under it;</li>
 *     <li>a swimmer gets from the swamp to the air of the room below within a breath, by a way two blocks wide;</li>
 *     <li>the banks are low, stand on the land and never dam the pool, and the tree's roots come down on ground;</li>
 *     <li>all of it lies inside the heights the shapes give out, the same on every thread.</li>
 * </ul>
 */
class SwampPoolsTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64, HALF = 520, SEA = 63;

    /** Wooded swamp about as low as its water, with hummocks and shallows, east of x 0; dry woods west of it; a river every 700 blocks along z. */
    static final class Bog implements Overhead {
        static int ground(int x, int z) {
            double low = 60.8 + 1.6 * Math.sin(x / 13.0 + Math.sin(z / 17.0)) + 1.2 * Math.cos(z / 11.0);
            return (int) Math.round(low + 18 * UpperShapes.smooth((-x - 8) / 60.0));
        }

        static boolean river(int z) { return Math.floorMod(z + 330, 700) < 36; }

        @Override
        public Surface at(int x, int z) {
            boolean wet = river(z);
            return new Surface(ground(x, z), wet ? RootKind.NONE : RootKind.OAK, wet, false, wet ? Cover.OTHER : Cover.FOREST, false, false);
        }

        @Override
        public boolean boggy(int x, int z) { return x >= 0 && !river(z); }

        /** The top block of its ground, for the test. */
        int packTop(int x, int z) { return ground(x, z); }

        /** The pack's caves: tubes along z far down, and one along x every 300 blocks not far under the swamp. */
        @Override
        public double packDensity(int x, int y, int z) {
            int g = ground(x, z);
            if (y > g) return -1;
            double tube = Math.min(Math.hypot(x - Math.round(x / 70.0) * 70.0, y - (4 + 6 * Math.sin(z / 37.0))) - 4,
                    Math.hypot(z - Math.round(z / 300.0) * 300.0, y - (40 + 8 * Math.sin(x / 41.0))) - 3.5);
            return Math.max(-1, Math.min(1, Math.min(tube, g + 0.5 - y) / 6.0));
        }
    }

    private static final Bog LAND = new Bog();
    private static final int AIR = 0, WATER = 1, ROCK = 2;

    private static UpperShapes shapes(long seed) { return new UpperShapes(seed, PACK_FLOOR, LAND, null, LAND::packDensity); }

    private static List<SwampPools.Pool> pools(UpperShapes s) {
        List<SwampPools.Pool> all = s.pools.around(HALF, 0, HALF);
        assertTrue(all.size() >= 12, "only " + all.size() + " pools in " + 2 * HALF + " blocks of swamp");
        return all;
    }

    /** What fills a block in the end, as the game merges the shapes with the pack's ground and its water. */
    private static int kind(UpperShapes s, int x, int y, int z) {
        boolean pack = LAND.packDensity(x, y, z) > 0 || s.seals(x, y, z) || s.rim(x, y, z) || s.pitSeal(x, y, z);
        if (pack && s.carve(x, y, z) >= 0) return ROCK;
        int f = s.fluid(x, y, z);
        if (f == UpperShapes.WATER) return WATER;
        if (f == UpperShapes.AIR) return AIR;
        // the swamp's own water, over the land; the pack's caves are dry here
        return y < SEA && y > LAND.packTop(x, z) ? WATER : AIR;
    }

    @Test
    void onlySwampsHaveThem() {
        int open = 0, rooted = 0;
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed);
            for (SwampPools.Pool k : pools(s)) {
                if (k.rooted) rooted++;
                else open++;
                assertTrue(LAND.boggy((int) Math.floor(k.x), (int) Math.floor(k.z)), "a pool in no swamp at " + k.x + " " + k.z);
                assertEquals(SEA - 1, k.water);
                assertTrue(k.deep() > 9 && k.deep() + k.len <= 43, k.deep() + " deep, " + k.len + " long");
                assertEquals(UpperShapes.POOL, s.wayIn((int) Math.floor(k.x), (int) Math.floor(k.z)));
            }
            assertEquals(0, s.pools.around(-HALF, 0, HALF - 10).size(), "pools in dry woods");
        }
        System.out.printf("%d open pools and %d with a tree over them%n", open, rooted);
        assertTrue(open > 6 && rooted > 6, open + " and " + rooted);
        assertEquals(0, new UpperShapes(SEEDS[0], PACK_FLOOR, new EntrancesTest.World()).pools.around(0, 0, HALF).size());
    }

    @Test
    void theirWaterStaysPut() {
        int water = 0, leaks = 0;
        String first = null;
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed);
            for (SwampPools.Pool k : pools(s))
                for (int x = k.x0; x <= k.x1; x++) for (int z = k.z0; z <= k.z1; z++) {
                    SwampPools.At at = s.poolAt(x, z);
                    if (at == null) continue;
                    for (int y = at.base(); y <= k.water; y++) {
                        if (!at.wet(y)) continue;
                        water++;
                        assertEquals(WATER, kind(s, x, y, z), "no water at " + x + " " + y + " " + z + ": " + s.describe(x, z));
                        for (int d = 0; d < 5; d++) {
                            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0), ny = d == 4 ? y - 1 : y;
                            if (kind(s, nx, ny, nz) != AIR) continue;
                            leaks++;
                            if (first == null) first = x + " " + y + " " + z + " into " + nx + " " + ny + " " + nz + ": " + s.describe(x, z);
                        }
                    }
                }
        }
        System.out.printf("%d blocks of the pools' water, %d of them would run%n", water, leaks);
        assertTrue(water > 15000, "only " + water);
        assertEquals(0, leaks, first);
    }

    @Test
    void aBreathIsEnoughToSwimThrough() {
        int all = 0, longest = 0, narrow = 0;
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed);
            for (SwampPools.Pool k : pools(s)) {
                all++;
                int one = swim(s, k, false), two = swim(s, k, true);
                assertTrue(one > 0, "no way through at " + k.x + " " + k.z + " to the room at " + k.room.x + " " + k.room.fl + " " + k.room.z);
                longest = Math.max(longest, one);
                if (two < 0) narrow++;
            }
        }
        System.out.printf("%d pools swum through, the longest way %d blocks, %d of them by a way one block wide somewhere%n", all, longest, narrow);
        // a swimmer does about 4 blocks a second and holds a breath for 15 seconds
        assertTrue(longest < 58, "a dive of " + longest + " blocks");
        assertTrue(narrow <= all / 8, narrow + " of " + all + " are a squeeze");
    }

    /** The steps from a pool's surface to the surface of the room's, through water, two blocks wide each way if asked; -1 where there is no way. */
    private static int swim(UpperShapes s, SwampPools.Pool k, boolean wide) {
        Map<Long, Boolean> known = new HashMap<>();
        java.util.function.LongPredicate water = p -> known.computeIfAbsent(p, q -> kind(s, (int) (q >> 40) - 32768, (int) (q & 0xFFFF), (int) (q >> 16 & 0xFFFFFF) - 32768) == WATER);
        java.util.function.LongPredicate free = p -> water.test(p) && (!wide || water.test(p + (1L << 40)) && water.test(p + (1L << 16)) && water.test(p + (1L << 40) + (1L << 16)));
        ArrayDeque<Long> todo = new ArrayDeque<>();
        Map<Long, Integer> steps = new HashMap<>();
        long start = ((long) Math.floor(k.x) + 32768) << 40 | ((long) Math.floor(k.z) + 32768) << 16 | k.water;
        if (!free.test(start)) return -1;
        todo.add(start);
        steps.put(start, 0);
        while (!todo.isEmpty()) {
            long p = todo.poll();
            int x = (int) (p >> 40) - 32768, y = (int) (p & 0xFFFF), z = (int) (p >> 16 & 0xFFFFFF) - 32768, n = steps.get(p);
            if (y == k.level && Math.hypot(x + 0.5 - k.room.x, z + 0.5 - k.room.z) < k.well + 1 && kind(s, x, y + 1, z) == AIR) return n;
            for (long d : new long[]{1L << 40, -(1L << 40), 1L << 16, -(1L << 16), 1, -1}) {
                long q = p + d;
                if ((q & 0xFFFF) > k.water || steps.containsKey(q) || !free.test(q)) continue;
                int qx = (int) (q >> 40) - 32768, qz = (int) (q >> 16 & 0xFFFFFF) - 32768;
                if (qx < k.x0 || qx > k.x1 || qz < k.z0 || qz > k.z1) continue;
                steps.put(q, n + 1);
                todo.add(q);
            }
        }
        return -1;
    }

    @Test
    void theirBanksAreLowAndTheirTreesStandOnGround() {
        int banked = 0, feet = 0;
        UpperShapes s = shapes(SEEDS[0]);
        for (SwampPools.Pool k : pools(s)) {
            for (int x = k.x0; x <= k.x1; x++) for (int z = k.z0; z <= k.z1; z++) {
                SwampPools.At at = s.poolAt(x, z);
                if (at == null || at.bank() == Integer.MIN_VALUE) continue;
                banked++;
                assertTrue(at.out() > 0 && at.bank() <= k.water + 2, "a bank " + (at.bank() - k.water) + " over the water, " + at.out() + " out, at " + x + " " + z);
                // (its crest is worn off right over the water)
                for (int y = LAND.packTop(x, z) + 1; y <= at.bank() - (at.out() < 2 ? 1 : 0); y++)
                    assertEquals(ROCK, kind(s, x, y, z), "a bank with a hole in it at " + x + " " + y + " " + z + ": " + s.describe(x, z));
            }
            assertEquals(k.rooted, k.feet.length > 0);
            Set<Integer> sides = new HashSet<>();
            for (int[] f : k.feet) {
                feet++;
                double dx = f[0] + 0.5 - k.x, dz = f[1] + 0.5 - k.z;
                assertTrue(Math.max(Math.abs(dx), Math.abs(dz)) <= 14, "a root comes down out of reach");
                sides.add((int) Math.floor(Math.atan2(dz, dx) / (Math.PI / 2)));
                // on the bank or in water a wader stands in
                int y = k.water + 2;
                while (kind(s, f[0], y, f[1]) != ROCK) y--;
                assertTrue(y >= k.water - 1, "a root comes down " + (k.water - y) + " under water at " + f[0] + " " + f[1]);
            }
            if (k.rooted) assertTrue(k.feet.length >= 4 && sides.size() >= 3, k.feet.length + " roots on " + sides.size() + " sides");
        }
        System.out.printf("%d columns of banks, %d roots%n", banked, feet);
        assertTrue(banked > 1500 && feet > 30, banked + " and " + feet);
    }

    @Test
    void allOfItLiesInsideItsHeights() {
        UpperShapes s = shapes(SEEDS[1]);
        for (SwampPools.Pool k : pools(s))
            for (int x = k.x0 - 2; x <= k.x1 + 2; x++) for (int z = k.z0 - 2; z <= k.z1 + 2; z++) {
                int top = s.top(x, z);
                for (int y = top + 1; y < top + 16; y++) {
                    assertFalse(s.added(x, y, z), "ground over the top " + top + " at " + x + " " + y + " " + z);
                    assertTrue(s.carve(x, y, z) >= 0 || LAND.packDensity(x, y, z) <= 0, "a cut over the top " + top + " at " + x + " " + y + " " + z);
                }
                SwampPools.At at = s.poolAt(x, z);
                if (at != null && at.out() < 0) assertTrue(top >= k.water, "water over the top " + top + " at " + x + " " + z);
            }
    }

    @Test
    void theSameOnEveryThread() {
        UpperShapes one = shapes(SEEDS[1]), many = shapes(SEEDS[1]);
        List<int[]> spots = new ArrayList<>();
        for (SwampPools.Pool k : pools(one)) for (int x = k.x0; x <= k.x1; x += 3) for (int z = k.z0; z <= k.z1; z += 3) spots.add(new int[]{x, z});
        double[] want = spots.stream().mapToDouble(p -> column(one, p)).toArray(), got = new double[want.length];
        List<Integer> order = new ArrayList<>(IntStream.range(0, want.length).boxed().toList());
        Collections.shuffle(order, new Random(7));
        order.parallelStream().forEach(i -> got[i] = column(many, spots.get(i)));
        assertArrayEquals(want, got, 0);
        assertTrue(IntStream.range(0, want.length).filter(i -> want[i] != want[0]).count() > want.length / 4, "nothing but one value");
    }

    /** What the shapes make of a column from the pools' surface to their floors, as one number. */
    private static double column(UpperShapes s, int[] p) {
        double sum = s.openingOut(p[0], p[1]);
        for (int y = 66; y > 24; y -= 4) sum = 1.7 * sum % 1e6 + Math.min(64, s.carve(p[0], y, p[1])) + (s.added(p[0], y, p[1]) ? 13 : 0) + (s.seals(p[0], y, p[1]) ? 5 : 0);
        return sum;
    }
}
