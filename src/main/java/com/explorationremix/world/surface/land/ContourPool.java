package com.explorationremix.world.surface.land;

import java.util.function.IntPredicate;

/**
 * The part of a pool's footprint that can hold level water (biome overhaul, Phase 4, 0.42.0). On level ground that is
 * the whole footprint. On a slope it is the bench of the footprint that lies within a block or two of one height: the
 * water stands flush with the ground on its low side, its high side is dug a little into the hill, and its low edge
 * follows the ground's own contour. So a wetland on a hillside holds pools one above another like the steps of a
 * terrace, where a pool that needed its whole footprint level found room for puddles only.
 *
 * <p>No column of water is ever next to lower ground, not even at a corner, so nothing spills.
 */
final class ContourPool {
    /** A column with no ground read for it. */
    static final int NONE = Integer.MIN_VALUE;
    /** A bank may stand this far over the deepest the pool is dug into a slope and still be cut flush with the water. */
    static final int BANK = 3;

    /** The water's height: the ground's own on the pool's low side. */
    final int water;
    /** How many columns hold water. */
    final int size;
    /** Each column's distance from the waterline in blocks: under zero in the water, zero or more on the land. */
    final double[][] distance;

    private ContourPool(int water, int size, double[][] distance) {
        this.water = water;
        this.size = size;
        this.distance = distance;
    }

    /**
     * The widest pool a footprint can hold, or null when that is under {@code least} columns.
     *
     * @param top    each column's ground, {@link #NONE} where none was read
     * @param firm   columns whose ground a pool may be dug into or banked by
     * @param inside the footprint: the columns the pool may fill
     * @param cut    how many blocks the ground may stand over the water and still be dug out for it
     */
    static ContourPool fit(int[][] top, boolean[][] firm, boolean[][] inside, int cut, int least) {
        int n = top.length;
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int i = 1; i < n - 1; i++) {
            for (int j = 1; j < n - 1; j++) {
                if (!inside[i][j] || !firm[i][j]) continue;
                low = Math.min(low, top[i][j]);
                high = Math.max(high, top[i][j]);
            }
        }
        if (low > high) return null;
        int[] columns = new int[high - low + 1];
        for (int i = 1; i < n - 1; i++)
            for (int j = 1; j < n - 1; j++) if (inside[i][j] && firm[i][j]) columns[top[i][j] - low]++;
        // the footprint's own middle height, where a pool lies widest: between two heights that hold as much, the nearer
        int middle = top[n / 2][n / 2] == NONE ? (low + high) / 2 : top[n / 2][n / 2];
        boolean[][] best = null;
        int size = 0, water = 0;
        for (int l = low; l <= high; l++) {
            int most = 0;
            for (int k = l; k <= Math.min(high, l + cut); k++) most += columns[k - low];
            if (most < size || most < least) continue;
            boolean[][] bench = bench(top, firm, inside, l, cut);
            int count = largest(bench);
            if (count > size || count == size && count > 0 && Math.abs(l - middle) < Math.abs(water - middle)) {
                best = bench;
                size = count;
                water = l;
            }
        }
        if (best == null || size < least) return null;
        double[][] toWater = spread(best, true), toLand = spread(best, false);
        double[][] distance = new double[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) distance[i][j] = best[i][j] ? 0.5 - toLand[i][j] : toWater[i][j] - 1.0;
        return new ContourPool(water, size, distance);
    }

    /**
     * Step the bank back into a slope. A lower pool's outer steps can reach the bank of a higher pool
     * outside its footprint. Stop cutting at the highest neighbouring fluid, including waterlogged reeds.
     */
    static int bankHeight(int ground, int water, double distance, boolean bank, IntPredicate besideFluid) {
        int target = bank ? water : Math.min(ground, water + 1 + (int) distance);
        for (int y = ground; y > target; y--) if (besideFluid.test(y)) return y;
        return target;
    }

    /** The columns that can hold water at a height: ground at it or up to {@code cut} over it, and none lower round them. */
    private static boolean[][] bench(int[][] top, boolean[][] firm, boolean[][] inside, int water, int cut) {
        int n = top.length;
        boolean[][] bench = new boolean[n][n];
        for (int i = 1; i < n - 1; i++) {
            next:
            for (int j = 1; j < n - 1; j++) {
                if (!inside[i][j] || !firm[i][j] || top[i][j] < water || top[i][j] > water + cut) continue;
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) {
                        int t = top[i + a][j + b];
                        if (!firm[i + a][j + b] || t < water || t > water + cut + BANK) continue next;
                    }
                }
                bench[i][j] = true;
            }
        }
        return bench;
    }

    /** Keeps the largest patch of columns joined side to side, clears the others, and returns its size. */
    private static int largest(boolean[][] bench) {
        int n = bench.length;
        int[][] patch = new int[n][n];
        int[] stack = new int[n * n];
        int best = 0, bestSize = 0, patches = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (!bench[i][j] || patch[i][j] != 0) continue;
                int id = ++patches, count = 0, held = 0;
                stack[held++] = i * n + j;
                patch[i][j] = id;
                while (held > 0) {
                    int at = stack[--held], x = at / n, z = at % n;
                    count++;
                    for (int side = 0; side < 4; side++) {
                        int u = x + (side == 0 ? 1 : side == 1 ? -1 : 0), v = z + (side == 2 ? 1 : side == 3 ? -1 : 0);
                        if (u < 0 || v < 0 || u >= n || v >= n || !bench[u][v] || patch[u][v] != 0) continue;
                        patch[u][v] = id;
                        stack[held++] = u * n + v;
                    }
                }
                if (count > bestSize) {
                    bestSize = count;
                    best = id;
                }
            }
        }
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) bench[i][j] &= patch[i][j] == best;
        return bestSize;
    }

    /** Each column's distance to the nearest one that is ({@code to}) or is not part of the pool: one a side, 1.41 a corner. */
    private static double[][] spread(boolean[][] pool, boolean to) {
        int n = pool.length;
        double far = 1e9, corner = Math.sqrt(2);
        double[][] d = new double[n][n];
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) d[i][j] = pool[i][j] == to ? 0 : far;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i > 0) d[i][j] = Math.min(d[i][j], d[i - 1][j] + 1);
                if (j > 0) d[i][j] = Math.min(d[i][j], d[i][j - 1] + 1);
                if (i > 0 && j > 0) d[i][j] = Math.min(d[i][j], d[i - 1][j - 1] + corner);
                if (i > 0 && j < n - 1) d[i][j] = Math.min(d[i][j], d[i - 1][j + 1] + corner);
            }
        }
        for (int i = n - 1; i >= 0; i--) {
            for (int j = n - 1; j >= 0; j--) {
                if (i < n - 1) d[i][j] = Math.min(d[i][j], d[i + 1][j] + 1);
                if (j < n - 1) d[i][j] = Math.min(d[i][j], d[i][j + 1] + 1);
                if (i < n - 1 && j < n - 1) d[i][j] = Math.min(d[i][j], d[i + 1][j + 1] + corner);
                if (i < n - 1 && j > 0) d[i][j] = Math.min(d[i][j], d[i + 1][j - 1] + corner);
            }
        }
        return d;
    }
}
