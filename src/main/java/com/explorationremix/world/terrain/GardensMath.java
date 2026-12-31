package com.explorationremix.world.terrain;

import java.util.Arrays;

/**
 * The array helpers the Deep Gardens' fields need, written to give what the offline previews' numpy and scipy calls give
 * ({@code scripts/} in project files {@code deep-gardens/shape-options-r2}): the exact Euclidean distance transform, a
 * Gaussian blur with scipy's reflecting edges, a priority flood for the oil's spill levels, and float32 ramps.
 * Arrays are column-major over a window: index {@code i * nz + j} for column (i, j).
 */
final class GardensMath {
    private GardensMath() {}

    /** numpy's float32 smoothstep ramp: clip((v - lo) / (hi - lo), 0, 1), then t * t * (3 - 2 t), all in float32. */
    static float rampF(float v, double lo, double hi) {
        float t = (v - (float) lo) / (float) (hi - lo);
        t = t < 0f ? 0f : (t > 1f ? 1f : t);
        return t * t * (3f - 2f * t);
    }

    static float clipF(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

    /**
     * Exactly {@code Math.hypot(dx, dz) <= r}, without the hypot wherever the squares settle it: they do but within a
     * billionth of r, far wider than either's rounding (hypot is within an ulp, the squares' sum within three). Most of
     * the gates a column looks round lie far outside its reach, and hypot was a few percent of the Deep Gardens'
     * planning (0.39.5).
     */
    static boolean within(double dx, double dz, double r) {
        double d2 = dx * dx + dz * dz, r2 = r * r;
        if (r >= 1e-100 && r <= 1e100) {
            if (d2 <= r2 * (1 - 1e-9)) return true;
            if (d2 >= r2 * (1 + 1e-9)) return false;
        }
        return Math.hypot(dx, dz) <= r;
    }

    /** fields.pull: 1 near (cx, cz), 0 past r1, a smoothstep between (float64, rounded to float32 as numpy stores it). */
    static float pull(double x, double z, double cx, double cz, double r0, double r1) {
        double d = Math.sqrt((x - cx) * (x - cx) + (z - cz) * (z - cz));
        double t = (d - r0) / (r1 - r0);
        t = t < 0 ? 0 : (t > 1 ? 1 : t);
        return (float) (1 - t * t * (3 - 2 * t));
    }

    /**
     * scipy.ndimage.distance_transform_edt of a mask over an (nx, nz) window: for every true cell the distance to the
     * nearest false one (0 on false cells), exact. A window with no false cell in reach gives {@code cap}. Results are
     * capped at {@code cap}.
     *
     * <p>In whole numbers, the squared distances: first along each line of z in two sweeps, then along x (Felzenszwalb and
     * Huttenlocher's lower envelope of parabolas). Between two false cells of a line along x nothing beyond them can be
     * nearer than they are, so each stretch of true cells stands alone, and false cells cost nothing.
     */
    static float[] edt(boolean[] mask, int nx, int nz, float cap) { return edt(mask, nx, nz, cap, 0); }

    /**
     * {@link #edt(boolean[], int, int, float)} without the cells within {@code rim} of the window's edge: they count for
     * the others as ever, but their own distances stay 0.
     */
    static float[] edt(boolean[] mask, int nx, int nz, float cap, int rim) {
        // from this square on a cell is as good as without a false one: the cap's, or one no window reaches (FAR's)
        int none = (int) Math.min(Math.ceil((double) cap * cap), FAR * FAR);
        // the squared distance along z, laid out line by line along x
        int[] g = new int[nx * nz], line = new int[nz];
        for (int i = 0; i < nx; i++) {
            int b = i * nz, d = FAR;
            for (int j = 0; j < nz - rim; j++) {
                d = mask[b + j] ? d + 1 : 0;
                line[j] = d;
            }
            d = FAR;
            for (int j = nz - 1; j >= nz - rim; j--) d = mask[b + j] ? d + 1 : 0;
            for (int j = nz - rim - 1, o = j * nx + i; j >= rim; j--, o -= nx) {
                d = mask[b + j] ? d + 1 : 0;
                int near = line[j] < d ? line[j] : d;
                g[o] = near * near;
            }
        }
        float[] out = new float[nx * nz];
        int[] v = new int[nx + 1], row = new int[nx];
        double[] z = new double[nx + 2];
        for (int j = rim; j < nz - rim; j++) {
            System.arraycopy(g, j * nx, row, 0, nx);
            for (int i = 0; i < nx; i++) {
                if (row[i] == 0) continue;
                int a = i;
                while (i < nx && row[i] != 0) i++;
                // the true cells a to i - 1, with the false ones beside them (where the window holds them)
                int from = Math.max(a, rim), to = Math.min(i, nx - rim);
                if (from < to) stretch(row, Math.max(a - 1, 0), Math.min(i, nx - 1), from, to, none, v, z, out, j, nz, cap);
            }
        }
        return out;
    }

    /** Farther along a line than any window is wide (windows stay under 11,000 columns). */
    private static final int FAR = 1 << 14;

    /** The square roots of the whole numbers under 1600, as floats: every squared distance under the usual cap of 40. */
    private static final float[] ROOTS = new float[1600];

    static {
        for (int s = 0; s < ROOTS.length; s++) ROOTS[s] = (float) Math.sqrt(s);
    }

    /** A stretch this short is looked through cell by cell. */
    private static final int LOOK = 14;

    /**
     * The distances of cells a to b - 1 of a line along x, from the squares {@code g} of its cells lo to hi: into
     * {@code out[i * nz + j]}.
     */
    private static void stretch(int[] g, int lo, int hi, int a, int b, int none, int[] v, double[] z, float[] out, int j, int nz, float cap) {
        if (b - a <= LOOK) {
            for (int i = a; i < b; i++) {
                int best = g[i];
                for (int d = 1, dd = 1; dd < best; dd += 2 * d + 1, d++) {
                    boolean left = i - d >= lo, right = i + d <= hi;
                    if (!left && !right) break;
                    if (left && g[i - d] + dd < best) best = g[i - d] + dd;
                    if (right && g[i + d] + dd < best) best = g[i + d] + dd;
                }
                out[i * nz + j] = root(best, none, cap);
            }
            return;
        }
        int k = -1;
        for (int q = lo; q <= hi; q++) {
            if (g[q] >= none) continue;
            double s = Double.NEGATIVE_INFINITY;
            while (k >= 0) {
                int p = v[k];
                s = ((g[q] + q * q) - (g[p] + p * p)) / (2.0 * (q - p));
                if (s > z[k]) break;
                k--;
            }
            if (k < 0) s = Double.NEGATIVE_INFINITY;
            k++;
            v[k] = q;
            z[k] = s;
        }
        if (k < 0) {
            for (int i = a; i < b; i++) out[i * nz + j] = cap;
            return;
        }
        z[k + 1] = Double.POSITIVE_INFINITY;
        k = 0;
        for (int i = a; i < b; i++) {
            while (z[k + 1] < i) k++;
            int d = i - v[k];
            out[i * nz + j] = root(d * d + g[v[k]], none, cap);
        }
    }

    private static float root(int s, int none, float cap) {
        return s >= none ? cap : s < ROOTS.length ? ROOTS[s] : (float) Math.sqrt(s);
    }

    /**
     * scipy.ndimage.gaussian_filter (mode 'reflect', truncate 4) of a float32 window: along x, then along z, each pass
     * accumulated in double and stored as float32, as scipy does. Each pass runs a whole line at a time, one pair of
     * neighbours after the other: every cell's sum in scipy's order, and loops the compiler makes into vectors.
     */
    static float[] gaussian(float[] a, int nx, int nz, double sigma) { return gaussian(a, nx, nz, sigma, 0); }

    /** How many cells either way {@link #gaussian} reads. */
    static int reach(double sigma) { return (int) (4.0 * sigma + 0.5); }

    /**
     * {@link #gaussian(float[], int, int, double)} without the cells within {@code rim} of the window's edge, which stay
     * 0: only what lies within {@link #reach} of the others has to be there.
     */
    static float[] gaussian(float[] a, int nx, int nz, double sigma, int rim) {
        int r = reach(sigma);
        double[] w = new double[2 * r + 1];
        double s2 = sigma * sigma;
        for (int i = -r; i <= r; i++) w[i + r] = Math.exp(-0.5 / s2 * (double) (i * i));
        double sum = pairwiseSum(w);
        for (int i = 0; i < w.length; i++) w[i] /= sum;
        // the cells of a line that the second pass reads: from skip on, n of them; it writes the kept ones
        int skip = Math.max(0, rim - r), n = nz - 2 * skip, kept = nz - 2 * rim, first = r + rim - skip;
        double[] in = new double[nx * nz], acc = new double[n], line = new double[n + 2 * r];
        for (int i = skip; i < nx - skip; i++) for (int o = i * nz + skip, e = o + n; o < e; o++) in[o] = a[o];
        float[] out = new float[nx * nz];
        // scipy's correlate1d with a symmetric kernel: centre first, then the pairs from the farthest in
        for (int i = rim; i < nx - rim; i++) {
            centre(in, i * nz + skip, w[r], acc, n);
            for (int q = r; q > 0; q--) pair(in, reflect(i - q, nx) * nz + skip, reflect(i + q, nx) * nz + skip, w[r - q], acc, n);
            for (int j = 0; j < n; j++) line[j + r] = (float) acc[j];
            for (int q = 1; q <= r && skip == 0; q++) {
                line[r - q] = line[r + reflect(-q, nz)];
                line[r + nz - 1 + q] = line[r + reflect(nz - 1 + q, nz)];
            }
            centre(line, first, w[r], acc, kept);
            for (int q = r; q > 0; q--) pair(line, first - q, first + q, w[r - q], acc, kept);
            for (int j = 0, o = i * nz + rim; j < kept; j++) out[o + j] = (float) acc[j];
        }
        return out;
    }

    private static void centre(double[] in, int o, double w, double[] acc, int n) {
        for (int j = 0; j < n; j++) acc[j] = in[o + j] * w;
    }

    private static void pair(double[] in, int left, int right, double w, double[] acc, int n) {
        for (int j = 0; j < n; j++) acc[j] += (in[left + j] + in[right + j]) * w;
    }

    /** numpy's pairwise sum of a short float64 array (up to 128 entries: eight running sums, then the rest). */
    static double pairwiseSum(double[] a) {
        int n = a.length;
        if (n < 8) {
            double res = 0;
            for (double v : a) res += v;
            return res;
        }
        if (n > 128) throw new IllegalArgumentException("pairwiseSum: " + n);
        double[] r = new double[8];
        System.arraycopy(a, 0, r, 0, 8);
        int i = 8;
        for (; i < n - (n % 8); i += 8) for (int j = 0; j < 8; j++) r[j] += a[i + j];
        double res = ((r[0] + r[1]) + (r[2] + r[3])) + ((r[4] + r[5]) + (r[6] + r[7]));
        for (; i < n; i++) res += a[i];
        return res;
    }

    /** scipy's 'reflect' (half-sample symmetric) edge: d c b a | a b c d | d c b a. */
    static int reflect(int i, int n) {
        if (n == 1) return 0;
        while (i < 0 || i >= n) {
            if (i < 0) i = -i - 1;
            if (i >= n) i = 2 * n - i - 1;
        }
        return i;
    }

    /** scipy.ndimage.binary_dilation with the cross (4-neighbour) structure, iterated. */
    static boolean[] dilateCross(boolean[] m, int nx, int nz, int iterations) {
        boolean[] cur = m.clone();
        for (int it = 0; it < iterations; it++) {
            boolean[] nxt = cur.clone();
            for (int i = 0; i < nx; i++)
                for (int j = 0; j < nz; j++) {
                    int c = i * nz + j;
                    if (cur[c]) continue;
                    if ((i > 0 && cur[c - nz]) || (i < nx - 1 && cur[c + nz]) || (j > 0 && cur[c - 1]) || (j < nz - 1 && cur[c + 1]))
                        nxt[c] = true;
                }
            cur = nxt;
        }
        return cur;
    }

    static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }
}
