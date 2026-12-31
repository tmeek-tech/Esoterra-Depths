package com.explorationremix.world.terrain;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;

import static com.explorationremix.world.terrain.GardensPlan.SY;

/**
 * A window's blocks as one bit each. Block {@code b} of a window ({@code column * SY + row}) is bit {@code b & 63} of
 * word {@code b >> 6}, so a column's rows fill {@link #W} whole words, and what is asked of a block and of those over,
 * under and beside it is asked of 64 rows at once. A tile of the Deep Gardens has eight million blocks in its window,
 * and block by block those questions were half of all the work on it.
 */
final class GardensBits {
    /** The words of a column. */
    static final int W = SY >> 6;

    static {
        if ((SY & 63) != 0) throw new IllegalStateException("the Deep Gardens' rows fill no whole words: " + SY);
    }

    private static final VarHandle EIGHT = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);
    private static final long ONES = 0x0101010101010101L, LOW = 0x7f7f7f7f7f7f7f7fL, GATHER = 0x0102040810204080L;

    private GardensBits() {}

    static boolean get(long[] bits, int b) { return (bits[b >> 6] >>> b & 1L) != 0; }

    static void set(long[] bits, int b) { bits[b >> 6] |= 1L << b; }

    /** The rows of a column's word {@code w} at or over row {@code y}. */
    static long from(int w, int y) {
        int r = y - (w << 6);
        return r <= 0 ? -1L : r > 63 ? 0L : -1L << r;
    }

    /** The lowest row set among {@code from..to} (both in 0..SY - 1) of the column whose words start at {@code o}, or -1. */
    static int first(long[] bits, int o, int from, int to) {
        if (from > to) return -1;
        int w = from >> 6, last = to >> 6;
        long v = bits[o + w] & -1L << from;
        while (v == 0) {
            if (++w > last) return -1;
            v = bits[o + w];
        }
        int y = (w << 6) + Long.numberOfTrailingZeros(v);
        return y <= to ? y : -1;
    }

    /** The lowest row set from {@code from} up in the column whose words start at {@code o}, or SY. */
    static int next(long[] bits, int o, int from) {
        int y = from >= SY ? -1 : first(bits, o, from, SY - 1);
        return y < 0 ? SY : y;
    }

    /** The lowest row not set from {@code from} up in the column whose words start at {@code o}, or SY. */
    static int firstOpen(long[] bits, int o, int from) {
        if (from >= SY) return SY;
        int w = from >> 6;
        long v = ~bits[o + w] & -1L << from;
        while (v == 0) {
            if (++w == W) return SY;
            v = ~bits[o + w];
        }
        return (w << 6) + Long.numberOfTrailingZeros(v);
    }

    /** A column's rows {@code from..to} set (or cleared). */
    static void fill(long[] bits, int o, int from, int to, boolean on) {
        for (int w = from >> 6; w <= to >> 6; w++) {
            long m = from(w, from) & ~from(w, to + 1);
            if (on) bits[o + w] |= m;
            else bits[o + w] &= ~m;
        }
    }

    /** The rows of word {@code w} whose block {@code up} rows higher (1 to 63) is set; over the top nothing is. */
    static long over(long[] bits, int o, int w, int up) {
        return bits[o + w] >>> up | (w + 1 < W ? bits[o + w + 1] << 64 - up : 0L);
    }

    /** The rows of word {@code w} whose block {@code down} rows lower (1 to 63) is set; under the bottom nothing is. */
    static long under(long[] bits, int o, int w, int down) {
        return bits[o + w] << down | (w > 0 ? bits[o + w - 1] >>> 64 - down : 0L);
    }

    /** One column's rows from booleans into its words at {@code o}. */
    static void pack(boolean[] row, long[] bits, int o) {
        for (int w = 0; w < W; w++) {
            long v = 0;
            for (int y = 0; y < 64; y++) v |= (row[(w << 6) + y] ? 1L : 0L) << y;
            bits[o + w] = v;
        }
    }

    /** The highest row set at or under row {@code y} of the column whose words start at {@code o}, or -1. */
    static int last(long[] bits, int o, int y) {
        if (y < 0) return -1;
        int w = y >> 6;
        long v = bits[o + w] & -1L >>> 63 - (y & 63);
        while (v == 0) {
            if (--w < 0) return -1;
            v = bits[o + w];
        }
        return (w << 6) + 63 - Long.numberOfLeadingZeros(v);
    }

    /** The highest row not set at or under row {@code y} of the column whose words start at {@code o}, or -1. */
    static int lastOpen(long[] bits, int o, int y) {
        if (y < 0) return -1;
        int w = y >> 6;
        long v = ~bits[o + w] & -1L >>> 63 - (y & 63);
        while (v == 0) {
            if (--w < 0) return -1;
            v = ~bits[o + w];
        }
        return (w << 6) + 63 - Long.numberOfLeadingZeros(v);
    }

    /** The rows of word {@code w} of one column's words with one of its rows set within two of them. */
    static long within2(long[] column, int w) {
        return column[w] | over(column, 0, w, 1) | over(column, 0, w, 2) | under(column, 0, w, 1) | under(column, 0, w, 2);
    }

    /** The five rows {@code y - 2..y + 2} of a column, the lowest first ({@code y} from 2 to SY - 3). */
    static int five(long[] bits, int o, int y) {
        int lo = y - 2, w = lo >> 6, s = lo & 63;
        long v = bits[o + w] >>> s;
        if (s > 59) v |= bits[o + w + 1] << 64 - s;
        return (int) v & 31;
    }

    static boolean none(long[] bits, int o) {
        long v = 0;
        for (int w = 0; w < W; w++) v |= bits[o + w];
        return v == 0;
    }

    /**
     * Every block with one set at its row in its own column or in one whose middle lies within {@code reach} of its own
     * (a disc of columns), over a window of nx by nz columns.
     */
    static long[] spread(long[] bits, int nx, int nz, double reach) {
        long[] out = new long[bits.length];
        int r = (int) reach;
        int[] half = new int[r + 1];
        for (int d = 0; d <= r; d++) half[d] = (int) Math.sqrt(reach * reach - d * d);
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < nz; j++) {
                int o = (i * nz + j) * W;
                if (none(bits, o)) continue;
                for (int ii = Math.max(0, i - r); ii <= Math.min(nx - 1, i + r); ii++) {
                    int h = half[Math.abs(ii - i)];
                    for (int t = (ii * nz + Math.max(0, j - h)) * W; t <= (ii * nz + Math.min(nz - 1, j + h)) * W; t += W)
                        for (int w = 0; w < W; w++) out[t + w] |= bits[o + w];
                }
            }
        return out;
    }

    /** The top bit of each of {@code x}'s eight bytes: whether it is another than its byte in {@code c}. */
    private static long other(long x, long c) {
        long d = x ^ c;
        // a byte's top bit is set unless the byte is nought
        return (d & LOW) + LOW | d;
    }

    private static long gathered(long tops) { return (tops >>> 7 & ONES) * GATHER >>> 56; }

    /** The blocks whose code is neither {@code c1} nor {@code c2}. */
    static long[] neither(byte[] a, byte c1, byte c2) {
        long[] out = new long[a.length >> 6];
        long e1 = (c1 & 0xffL) * ONES, e2 = (c2 & 0xffL) * ONES;
        for (int w = 0, b = 0; w < out.length; w++) {
            long v = 0;
            for (int e = 0; e < 64; e += 8, b += 8) {
                long x = (long) EIGHT.get(a, b);
                v |= gathered(other(x, e1) & other(x, e2)) << e;
            }
            out[w] = v;
        }
        return out;
    }

    /** The blocks whose code is one of {@code codes}, none of which is nought. */
    static long[] oneOf(byte[] a, byte... codes) {
        long[] out = new long[a.length >> 6], each = new long[codes.length];
        int least = 0xff;
        for (int c = 0; c < codes.length; c++) {
            each[c] = (codes[c] & 0xffL) * ONES;
            least = Math.min(least, codes[c] & 0xff);
        }
        if (least == 0) throw new IllegalArgumentException("a code of nought");
        // every one of the codes has a bit at or over the lowest one's highest: most of the blocks have none
        long some = (0xffL & -Integer.highestOneBit(least)) * ONES;
        for (int w = 0, b = 0; w < out.length; w++) {
            long v = 0;
            for (int e = 0; e < 64; e += 8, b += 8) {
                long x = (long) EIGHT.get(a, b);
                if ((x & some) == 0) continue;
                long t = -1L;
                for (long c : each) t &= other(x, c);
                v |= (gathered(t) ^ 0xffL) << e;
            }
            out[w] = v;
        }
        return out;
    }
}
