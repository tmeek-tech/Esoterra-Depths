package com.explorationremix.world.surface.land;

import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The level part of a pool's footprint (biome overhaul, Phase 4): whole on flat ground, a bench of a slope, nothing on a cliff. */
class ContourPoolTest {
    private static final int N = 31, MID = N / 2;

    @Test
    void theOuterStepsOfALowerPoolKeepTheUpperPoolsBank() {
        // Two pools at y=70 and y=74 on the same hillside. The lower one's second step would cut a spillway.
        assertEquals(72, ContourPool.bankHeight(75, 70, 1.4, false, y -> false));
        assertEquals(74, ContourPool.bankHeight(75, 70, 1.4, false, y -> y == 74 || y == 73));
        assertEquals(74, ContourPool.bankHeight(74, 70, 0, true, y -> y == 74));
        assertEquals(70, ContourPool.bankHeight(74, 70, 0, true, y -> y <= 70));
    }

    private record Ground(int[][] top, boolean[][] firm, boolean[][] inside, int footprint) {}

    /** A round footprint of a radius on ground of a shape. */
    private static Ground ground(int radius, IntBinaryOperator height) {
        int[][] top = new int[N][N];
        boolean[][] firm = new boolean[N][N], inside = new boolean[N][N];
        int footprint = 0;
        for (int i = 0; i < N; i++) {
            for (int j = 0; j < N; j++) {
                double d = Math.hypot(i - MID, j - MID) - radius;
                top[i][j] = ContourPool.NONE;
                if (d > 5.8) continue;
                top[i][j] = height.applyAsInt(i - MID, j - MID);
                firm[i][j] = true;
                if (d < 0) {
                    inside[i][j] = true;
                    footprint++;
                }
            }
        }
        return new Ground(top, firm, inside, footprint);
    }

    /** As WaterholeFeature asks: a pool must take a third of its footprint, and 10 columns at least. */
    private static ContourPool fit(Ground g, int cut) {
        return ContourPool.fit(g.top, g.firm, g.inside, cut, Math.max(10, g.footprint / 3));
    }

    /** Every column of water has ground at the water's height or over it all round, and is dug no deeper than allowed. */
    private static void holdsItsWater(Ground g, ContourPool pool, int cut) {
        int count = 0;
        for (int i = 1; i < N - 1; i++) {
            for (int j = 1; j < N - 1; j++) {
                if (pool.distance[i][j] >= 0) continue;
                count++;
                assertTrue(g.inside[i][j], "water only in the footprint");
                assertTrue(g.top[i][j] >= pool.water && g.top[i][j] <= pool.water + cut, "dug no deeper than the cut");
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) {
                        assertTrue(g.firm[i + a][j + b] && g.top[i + a][j + b] >= pool.water,
                                "no lower ground beside the water at " + (i - MID) + " " + (j - MID));
                    }
                }
            }
        }
        assertEquals(pool.size, count);
    }

    @Test
    void levelGroundHoldsTheWholeFootprint() {
        Ground g = ground(7, (x, z) -> 70);
        ContourPool pool = fit(g, 2);
        assertNotNull(pool);
        assertEquals(70, pool.water);
        assertEquals(g.footprint, pool.size);
        holdsItsWater(g, pool, 2);
        // the middle is deep in the water, the first column of land is the bank at the waterline
        assertTrue(pool.distance[MID][MID] < -5);
        assertEquals(-0.5, pool.distance[MID + 6][MID], 1e-9);
        assertEquals(0.0, pool.distance[MID + 7][MID], 1e-9);
        assertEquals(1.0, pool.distance[MID + 8][MID], 1e-9);
    }

    @Test
    void aGentleSlopeHoldsMostOfAWidePool() {
        // one block of fall in five, the pack's savanna hillsides: a pool needing its whole footprint level found no room
        Ground g = ground(9, (x, z) -> 70 + Math.floorDiv(x, 5));
        ContourPool pool = fit(g, 2);
        assertNotNull(pool);
        holdsItsWater(g, pool, 2);
        assertTrue(pool.size >= g.footprint * 3 / 5, pool.size + " of " + g.footprint);
        System.out.println("A slope of 1 in 5 holds " + pool.size + " of a wide pool's " + g.footprint + " columns, water at "
                + pool.water + " on ground from " + g.top[MID - 9][MID] + " to " + g.top[MID + 9][MID]);
    }

    @Test
    void aSteeperSlopeHoldsASmallerPoolAndACliffNone() {
        Ground third = ground(9, (x, z) -> 70 + Math.floorDiv(x, 3));
        ContourPool pool = fit(third, 2);
        assertNotNull(pool);
        holdsItsWater(third, pool, 2);
        assertTrue(pool.size < third.footprint * 4 / 5 && pool.size >= third.footprint * 2 / 5, pool.size + " of " + third.footprint);
        assertNull(fit(ground(9, (x, z) -> 70 + x), 2), "a slope of 1 in 1 holds no pool");
        assertNull(fit(ground(4, (x, z) -> 70 + x), 1), "nor a small one");
    }

    @Test
    void aSmallPoolIsDugOnlyOneBlockIntoASlope() {
        Ground g = ground(4, (x, z) -> 70 + Math.floorDiv(x, 4));
        ContourPool pool = fit(g, 1);
        assertNotNull(pool);
        holdsItsWater(g, pool, 1);
    }

    @Test
    void aPoolKeepsOffGroundThatCannotBankIt() {
        // a strip of water (another pool, a river) beside the footprint: no firm ground there
        Ground g = ground(7, (x, z) -> 70);
        for (int j = 0; j < N; j++) g.firm[MID + 5][j] = false;
        ContourPool pool = fit(g, 2);
        assertNotNull(pool);
        holdsItsWater(g, pool, 2);
        for (int j = 0; j < N; j++) for (int i = MID + 4; i < N; i++) assertFalse(pool.distance[i][j] < 0, "no water at or past the strip");
    }

    @Test
    void roughGroundNeverSpills() {
        Random r = new Random(42);
        int pools = 0, columns = 0, footprints = 0;
        for (int run = 0; run < 400; run++) {
            int radius = 3 + r.nextInt(7), cut = radius >= 5 ? 2 : 1;
            double sx = (r.nextDouble() - 0.5) * 0.8, sz = (r.nextDouble() - 0.5) * 0.8;
            int[][] bumps = new int[N][N];
            for (int[] row : bumps) for (int j = 0; j < N; j++) row[j] = r.nextInt(8) == 0 ? r.nextInt(3) - 1 : 0;
            Ground g = ground(radius, (x, z) -> 80 + (int) Math.floor(x * sx + z * sz) + bumps[x + MID][z + MID]);
            ContourPool pool = fit(g, cut);
            footprints += g.footprint;
            if (pool == null) continue;
            holdsItsWater(g, pool, cut);
            pools++;
            columns += pool.size;
        }
        System.out.println(pools + " of 400 rough footprints hold a pool, " + columns * 100 / footprints + "% of their columns");
        assertTrue(pools > 150, pools + " pools");
    }
}
