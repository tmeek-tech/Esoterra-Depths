package com.explorationremix.world.compat;

import it.unimi.dsi.fastutil.bytes.ByteList;

/** Which of the 64 by 64 columns of a piece of Distant Horizons' far land have been made ({@link WideFirst}, 0.49.9). */
public final class PieceLand {
    /** Columns along a side, however wide the piece. */
    public static final int SIDE = 64;

    /** By x, a bit for each z. */
    private final long[] made = new long[SIDE];
    private final int count;

    private PieceLand(ByteList steps) {
        int n = 0;
        for (int x = 0, i = 0; x < SIDE; x++) for (int z = 0; z < SIDE; z++, i++) {
            if (steps.getByte(i) == 0) continue;
            made[x] |= 1L << z;
            n++;
        }
        count = n;
    }

    /** {@code steps}: how far the making of each column has come, by x and then z, 0 where it has not begun (Distant Horizons' own numbers). */
    public static PieceLand of(ByteList steps) { return new PieceLand(steps); }

    public boolean whole() { return count == SIDE * SIDE; }

    public boolean none() { return count == 0; }

    /**
     * Whether {@code wider} has land where this piece has none. It is 2^{@code up} times as wide, and this piece the
     * {@code x}th and {@code z}th of its width in it, from 0.
     */
    public boolean lacks(PieceLand wider, int up, int x, int z) {
        if (whole() || wider.count == 0) return false;
        for (int cx = 0; cx < SIDE; cx++) {
            long gaps = ~made[cx], there = wider.made[(x * SIDE + cx) >> up];
            if (there == 0) continue;
            for (; gaps != 0; gaps &= gaps - 1) {
                if ((there >>> ((z * SIDE + Long.numberOfTrailingZeros(gaps)) >> up) & 1) != 0) return true;
            }
        }
        return false;
    }

    /** Whether all of the part of this piece is made that a piece 2^{@code up} times narrower takes up, the {@code x}th and {@code z}th of its width. */
    public boolean covers(int up, int x, int z) {
        int side = Math.max(1, SIDE >> up), x0 = x * SIDE >> up, z0 = z * SIDE >> up;
        long all = side == SIDE ? -1L : (1L << side) - 1 << z0;
        for (int cx = x0; cx < x0 + side; cx++) if ((made[cx] & all) != all) return false;
        return true;
    }
}
