package com.explorationremix.world.gen;

import java.util.Arrays;

/**
 * Per thread, a direct-mapped table of a density function's values by a cell corner or a quart column, for the
 * stand-ins that read the pack's density outside a noise chunk ({@link PackProbe}, {@link SurfaceOracle}). A value
 * pushed out is worked out again when next asked for, so a table only ever saves work, never changes an answer.
 */
final class DensityTable {
    final long[] key;
    final double[] value;
    private final int mask;

    DensityTable(int bits) {
        key = new long[1 << bits];
        value = new double[key.length];
        mask = key.length - 1;
        Arrays.fill(key, Long.MIN_VALUE);
    }

    /** The slot a key lives in. */
    int slot(long k) {
        long h = k * 0x9E3779B97F4A7C15L;
        return (int) (h ^ (h >>> 29)) & mask;
    }

    /** The key of the quart column a flat cache reads at (x and z already on the quart corner). */
    static long columnKey(int x, int z) { return ((long) x << 32) ^ (z & 0xFFFFFFFFL); }
}
