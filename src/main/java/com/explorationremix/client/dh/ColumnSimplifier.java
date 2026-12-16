package com.explorationremix.client.dh;

import java.util.Arrays;

/**
 * Fits a far column of the deep world into the few slabs Distant Horizons draws it with, keeping its caves open and its
 * rock its own colour (0.39.3; used by client.dh.DhColumns while the camera is deep in a layer). Pure arithmetic on
 * Distant Horizons' packed points with no game or Distant Horizons classes, so the tests run it as it is.
 *
 * <p>Why. Distant Horizons draws a far column as at most a few slabs (at its default quality six near the camera and four
 * further out) and, when a column has more points than that, merges the smallest into their neighbours, the higher one
 * growing down over the lower. A layer's rock is many points (stones, ores, biomes), so far columns always merge: a lava
 * pool on the Wasteland's floor grows down over the whole rock under it and the Basalt Galleries' ceiling shows as a
 * bright red wall, a moss floor colours the cave walls under it, and when there are still too many the gaps go, so far
 * caves close. Here a column's solid stretches between its gaps (runs) are each drawn as its main rock, with the top
 * point (a lake, lava pool or floor cover) and the bottom point (the ceiling of the cave under it) kept as they are
 * where there is room, and the smallest gaps closed first only when there are more runs than slabs. A column that fits
 * as it is comes back as it is, and Distant Horizons never merges what comes out.
 *
 * <p>Not thread safe: each of Distant Horizons' builder threads has its own (client.dh.DhColumns).
 */
public final class ColumnSimplifier {
    /** A point Distant Horizons draws nothing for: air, or what it leaves out (plants, open blocks). */
    public static final byte OPEN = 0;
    /** A solid point. */
    public static final byte SOLID = 1;
    /** A liquid point (water, lava): drawn, and never a run's main rock. */
    public static final byte LIQUID = 2;

    private final int heightShift, heightMask, bottomShift, bottomMask;
    private final long heightBits, bottomBits;

    // the runs, top down: first and last point, solid points in them, how many points each is drawn with
    private int[] runFirst = new int[16], runLast = new int[16], runCount = new int[16], runKeep = new int[16];
    private int[] order = new int[16];
    private long[] score = new long[16];
    // the main rock of a stretch: its groups' total heights
    private int[] groups = new int[16], totals = new int[16];

    public ColumnSimplifier(int heightShift, int heightMask, int bottomShift, int bottomMask) {
        this.heightShift = heightShift;
        this.heightMask = heightMask;
        this.bottomShift = bottomShift;
        this.bottomMask = bottomMask;
        this.heightBits = (long) heightMask << heightShift;
        this.bottomBits = (long) bottomMask << bottomShift;
    }

    int bottom(long p) {
        return (int) ((p >>> bottomShift) & bottomMask);
    }

    int height(long p) {
        return (int) ((p >>> heightShift) & heightMask);
    }

    int top(long p) {
        return bottom(p) + height(p);
    }

    /** The point {@code p} moved to cover {@code bottom} up to {@code bottom + height}, its block and light kept. */
    long cover(long p, int bottom, int height) {
        return (p & ~heightBits & ~bottomBits) | ((long) (height & heightMask) << heightShift) | ((long) (bottom & bottomMask) << bottomShift);
    }

    /**
     * Simplifies a column to at most {@code budget} drawn points.
     *
     * @param in     the column's points, top down, each touching the next (Distant Horizons' full data)
     * @param kind   each point's kind: {@link #OPEN}, {@link #SOLID} or {@link #LIQUID}
     * @param group  each point's block (points of one block in different biomes share a group), for its main rock
     * @param n      how many points
     * @param out    where the simplified column goes (at least {@code n} long)
     * @param budget the most drawn (not open) points Distant Horizons keeps for this column
     * @return how many points were written to {@code out}, or -1 when the column fits as it is
     */
    public int simplify(long[] in, byte[] kind, int[] group, int n, long[] out, int budget) {
        if (budget < 1) budget = 1;
        int drawn = 0;
        for (int i = 0; i < n; i++) if (kind[i] != OPEN) drawn++;
        if (drawn <= budget) return -1;

        // the runs of drawn points between open ones
        int runs = 0;
        for (int i = 0; i < n; i++) {
            if (kind[i] == OPEN) continue;
            if (i == 0 || kind[i - 1] == OPEN) {
                grow(runs + 1);
                runFirst[runs] = i;
                runCount[runs] = 0;
                runs++;
            }
            runLast[runs - 1] = i;
            runCount[runs - 1]++;
        }
        // more runs than slabs: close the smallest gaps, joining the runs on either side
        while (runs > budget) {
            int best = 0, bestGap = Integer.MAX_VALUE;
            for (int r = 0; r + 1 < runs; r++) {
                int gap = bottom(in[runLast[r]]) - top(in[runFirst[r + 1]]);
                if (gap < bestGap) {
                    bestGap = gap;
                    best = r;
                }
            }
            runLast[best] = runLast[best + 1];
            runCount[best] += runCount[best + 1];
            for (int r = best + 1; r + 1 < runs; r++) {
                runFirst[r] = runFirst[r + 1];
                runLast[r] = runLast[r + 1];
                runCount[r] = runCount[r + 1];
            }
            runs--;
        }

        // every run is drawn as one point; the room left over keeps tops, then bottoms, then whole runs
        int spare = budget - runs;
        for (int r = 0; r < runs; r++) runKeep[r] = 1;
        if (spare > 0) spare = keepEnds(in, kind, group, n, runs, spare, true);
        if (spare > 0) spare = keepEnds(in, kind, group, n, runs, spare, false);
        if (spare > 0) {
            // runs with no gap closed inside them, the fewest extra points first
            int m = 0;
            for (int r = 0; r < runs; r++) {
                if (runCount[r] > runKeep[r] && runCount[r] == runLast[r] - runFirst[r] + 1) {
                    order[m] = r;
                    score[m] = runCount[r] - runKeep[r];
                    m++;
                }
            }
            sortByScore(m, false);
            for (int k = 0; k < m && spare > 0; k++) {
                int r = order[k];
                int extra = runCount[r] - runKeep[r];
                if (extra <= spare) {
                    spare -= extra;
                    runKeep[r] = runCount[r];
                }
            }
        }

        // write it out: open points between runs as they are, each run as it was given
        int w = 0, i = 0;
        for (int r = 0; r < runs; r++) {
            while (i < runFirst[r]) out[w++] = in[i++];
            w = writeRun(in, kind, group, r, out, w);
            i = runLast[r] + 1;
        }
        while (i < n) out[w++] = in[i++];
        return w;
    }

    /** Gives a run's top point (tops) or bottom point a slab of its own, the runs that show most first. */
    private int keepEnds(long[] in, byte[] kind, int[] group, int n, int runs, int spare, boolean tops) {
        int m = 0;
        for (int r = 0; r < runs; r++) {
            int need = tops ? 1 : 2;
            if (runKeep[r] != need || runCount[r] <= need) continue;
            int first = runFirst[r], last = runLast[r];
            int end = tops ? first : last;
            int main = mainRock(in, kind, group, first + 1, tops ? last : last - 1, -1);
            if (main >= 0 && group[end] == group[main] && kind[end] == kind[main]) continue;
            long s;
            if (tops) {
                // a lake or lava pool first, then the floors of the biggest caves
                int above = first == 0 ? 0 : top(in[openTop(kind, first)]) - top(in[first]);
                s = (kind[first] == LIQUID ? 1L << 40 : 0) + Math.max(0, above);
            } else {
                // the ceilings of the biggest caves
                int below = last + 1 >= n ? 0 : bottom(in[last]) - openBottom(in, kind, n, last);
                s = Math.max(0, below);
            }
            order[m] = r;
            score[m] = s;
            m++;
        }
        sortByScore(m, true);
        for (int k = 0; k < m && spare > 0; k++) {
            runKeep[order[k]]++;
            spare--;
        }
        return spare;
    }

    /** The index of the highest point of the open stretch right above point {@code first}. */
    private static int openTop(byte[] kind, int first) {
        int i = first - 1;
        while (i > 0 && kind[i - 1] == OPEN) i--;
        return i;
    }

    /** The bottom Y of the open stretch right under point {@code last}. */
    private int openBottom(long[] in, byte[] kind, int n, int last) {
        int i = last + 1;
        while (i + 1 < n && kind[i + 1] == OPEN) i++;
        return bottom(in[i]);
    }

    private int writeRun(long[] in, byte[] kind, int[] group, int r, long[] out, int w) {
        int first = runFirst[r], last = runLast[r], keep = runKeep[r];
        if (keep >= runCount[r]) {
            for (int i = first; i <= last; i++) out[w++] = in[i];
            return w;
        }
        int runBottom = bottom(in[last]), runTop = top(in[first]);
        if (keep == 1) {
            int main = mainRock(in, kind, group, first, last, first);
            out[w++] = cover(in[main], runBottom, runTop - runBottom);
            return w;
        }
        // the top as it is, the rest as its main rock, and with three the bottom as it is too
        out[w++] = in[first];
        int bodyTop = bottom(in[first]);
        int bodyBottom = keep >= 3 ? top(in[last]) : runBottom;
        if (bodyTop > bodyBottom) {
            int main = mainRock(in, kind, group, first + 1, keep >= 3 ? last - 1 : last, -1);
            if (main < 0) main = mainRock(in, kind, group, first, last, first);
            out[w++] = cover(in[main], bodyBottom, bodyTop - bodyBottom);
        }
        if (keep >= 3) out[w++] = in[last];
        return w;
    }

    /**
     * The thickest point of the block that fills most of points {@code from} to {@code to}: solid points only, or if
     * there are none the thickest drawn point, or {@code fallback}.
     */
    int mainRock(long[] in, byte[] kind, int[] group, int from, int to, int fallback) {
        int m = 0;
        for (int i = from; i <= to; i++) {
            if (kind[i] != SOLID) continue;
            int g = group[i], k = 0;
            while (k < m && groups[k] != g) k++;
            if (k == m) {
                if (m == groups.length) {
                    groups = Arrays.copyOf(groups, m * 2);
                    totals = Arrays.copyOf(totals, m * 2);
                }
                groups[m] = g;
                totals[m] = 0;
                m++;
            }
            totals[k] += height(in[i]);
        }
        if (m > 0) {
            int bestK = 0;
            for (int k = 1; k < m; k++) if (totals[k] > totals[bestK]) bestK = k;
            int g = groups[bestK], best = -1;
            for (int i = from; i <= to; i++) {
                if (kind[i] == SOLID && group[i] == g && (best < 0 || height(in[i]) > height(in[best]))) best = i;
            }
            return best;
        }
        int best = -1;
        for (int i = from; i <= to; i++) {
            if (kind[i] != OPEN && (best < 0 || height(in[i]) > height(in[best]))) best = i;
        }
        return best >= 0 ? best : fallback;
    }

    /** Sorts {@code order[0..m)} by {@code score}, highest first or lowest first (a few runs: insertion sort). */
    private void sortByScore(int m, boolean highestFirst) {
        for (int a = 1; a < m; a++) {
            int o = order[a];
            long s = score[a];
            int b = a - 1;
            while (b >= 0 && (highestFirst ? score[b] < s : score[b] > s)) {
                order[b + 1] = order[b];
                score[b + 1] = score[b];
                b--;
            }
            order[b + 1] = o;
            score[b + 1] = s;
        }
    }

    private void grow(int size) {
        if (size <= runFirst.length) return;
        int n = Math.max(size, runFirst.length * 2);
        runFirst = Arrays.copyOf(runFirst, n);
        runLast = Arrays.copyOf(runLast, n);
        runCount = Arrays.copyOf(runCount, n);
        runKeep = Arrays.copyOf(runKeep, n);
        order = Arrays.copyOf(order, n);
        score = Arrays.copyOf(score, n);
    }
}
