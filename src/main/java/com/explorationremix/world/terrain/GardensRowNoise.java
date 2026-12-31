package com.explorationremix.world.terrain;

import static com.explorationremix.world.terrain.GardensNoise.C35;
import static com.explorationremix.world.terrain.GardensNoise.GX;
import static com.explorationremix.world.terrain.GardensNoise.GY;
import static com.explorationremix.world.terrain.GardensNoise.GZ;
import static com.explorationremix.world.terrain.GardensNoise.S35;
import static com.explorationremix.world.terrain.GardensNoise.SLICE;
import static com.explorationremix.world.terrain.GardensNoise.fade;

/**
 * {@link GardensNoise}'s 2D noise for a row of places at once, bit for bit what {@code n2}, {@code fbm2} and {@code n2d}
 * give at each of them. Neighbours mostly share a cell of the noise's lattice, so the cell's eight gradients (fourteen
 * reads that wait on one another, half the noise's cost) are looked up once for all of them, and what is left is plain
 * sums over arrays in short loops, which the compiler turns into vector instructions. The sums are the single form's own,
 * in its own order: that is what keeps them bit for bit.
 *
 * <p>Holds its scratch, so each thread needs its own.
 */
final class GardensRowNoise {
    /** A shorter run of places in one cell is worked out place by place: the loops over arrays cost more to start. */
    private static final int SHORT = 6;

    private final double[] x, z, fx, fz, u, w, m1, m2, d1, d2, d3, d4, bx, bz, one;

    /** Rows of at most {@code cap} places. */
    GardensRowNoise(int cap) {
        x = new double[cap];
        z = new double[cap];
        fx = new double[cap];
        fz = new double[cap];
        u = new double[cap];
        w = new double[cap];
        m1 = new double[cap];
        m2 = new double[cap];
        d1 = new double[cap];
        d2 = new double[cap];
        d3 = new double[cap];
        d4 = new double[cap];
        bx = new double[cap];
        bz = new double[cap];
        one = new double[cap];
    }

    /** {@code out[j] = n2(p, ax, az[j])} for j from {@code from} up to {@code to}, not with it. */
    void n2(int[] p, double ax, double[] az, int from, int to, double[] out) {
        turn(ax, az, from, to);
        cells(p, from, to, out);
    }

    /** {@code out[j] = n2(p, ax[j], az[j])}. */
    void n2(int[] p, double[] ax, double[] az, int from, int to, double[] out) {
        turn(ax, az, from, to);
        cells(p, from, to, out);
    }

    /** {@code out[j] = fbm2(p, ax, az[j], octaves)}. */
    void fbm2(int[] p, double ax, double[] az, int octaves, int from, int to, double[] out) {
        double a = 1, f = 1, norm = 0;
        java.util.Arrays.fill(out, from, to, 0.0);
        for (int i = 0; i < octaves; i++) {
            scaled(az, f, -9.1 * i, from, to, bz);
            n2(p, ax * f + 17.3 * i, bz, from, to, one);
            add(one, a, from, to, out);
            norm += a;
            a *= 0.5;
            f *= 2.03;
        }
        gain(out, norm, from, to);
    }

    /** {@code out[j] = fbm2(p, ax[j], az[j], octaves)}. */
    void fbm2(int[] p, double[] ax, double[] az, int octaves, int from, int to, double[] out) {
        double a = 1, f = 1, norm = 0;
        java.util.Arrays.fill(out, from, to, 0.0);
        for (int i = 0; i < octaves; i++) {
            scaled(ax, f, 17.3 * i, from, to, bx);
            scaled(az, f, -9.1 * i, from, to, bz);
            n2(p, bx, bz, from, to, one);
            add(one, a, from, to, out);
            norm += a;
            a *= 0.5;
            f *= 2.03;
        }
        gain(out, norm, from, to);
    }

    private static void scaled(double[] a, double f, double o, int from, int to, double[] out) {
        for (int j = from; j < to; j++) out[j] = a[j] * f + o;
    }

    private static void add(double[] one, double a, int from, int to, double[] t) {
        for (int j = from; j < to; j++) t[j] += a * one[j];
    }

    private static void gain(double[] t, double norm, int from, int to) {
        for (int j = from; j < to; j++) t[j] = t[j] / norm * 1.35;
    }

    // ============================================================================================ the lattice

    /** Every place turned onto the noise's lattice: its cell (fx, fz), its place in it (x, z) and the two weights. */
    private void turn(double ax, double[] az, int from, int to) {
        double[] x = this.x, z = this.z, fx = this.fx, fz = this.fz;
        double cx = C35 * ax, sx = S35 * ax;
        for (int j = from; j < to; j++) {
            double v = cx - S35 * az[j], f = Math.floor(v);
            fx[j] = f;
            x[j] = v - f;
        }
        for (int j = from; j < to; j++) {
            double v = sx + C35 * az[j], f = Math.floor(v);
            fz[j] = f;
            z[j] = v - f;
        }
        weights(x, u, from, to);
        weights(z, w, from, to);
    }

    private void turn(double[] ax, double[] az, int from, int to) {
        double[] x = this.x, z = this.z, fx = this.fx, fz = this.fz;
        for (int j = from; j < to; j++) {
            double v = C35 * ax[j] - S35 * az[j], f = Math.floor(v);
            fx[j] = f;
            x[j] = v - f;
        }
        for (int j = from; j < to; j++) {
            double v = S35 * ax[j] + C35 * az[j], f = Math.floor(v);
            fz[j] = f;
            z[j] = v - f;
        }
        weights(x, u, from, to);
        weights(z, w, from, to);
    }

    private static void weights(double[] t, double[] out, int from, int to) {
        for (int j = from; j < to; j++) out[j] = fade(t[j]);
    }

    /** The slice's own offsets from the lattice's planes under and over it, and its weight between them. */
    private static final double Y0 = SLICE, Y1 = SLICE - 1, V = fade(SLICE);

    /** How many of the places from s on lie in s's cell. */
    private int run(int s, int to) {
        double cx = fx[s], cz = fz[s];
        int e = s + 1;
        while (e < to && fx[e] == cx && fz[e] == cz) e++;
        return e;
    }

    private void cells(int[] p, int from, int to, double[] out) {
        for (int s = from; s < to; ) {
            int e = run(s, to);
            int X = ((int) (long) fx[s]) & 255, Z = ((int) (long) fz[s]) & 255;
            int A = p[X], AA = p[A] + Z, AB = p[A + 1] + Z, B = p[X + 1], BA = p[B] + Z, BB = p[B + 1] + Z;
            int h1 = p[AA] & 15, h2 = p[BA] & 15, h3 = p[AB] & 15, h4 = p[BB] & 15;
            int h5 = p[AA + 1] & 15, h6 = p[BA + 1] & 15, h7 = p[AB + 1] & 15, h8 = p[BB + 1] & 15;
            if (e - s < SHORT) single(h1, h2, h3, h4, h5, h6, h7, h8, s, e, out);
            else {
                face(x, z, 0.0, u, h1, h2, h3, h4, s, e, m1);
                face(x, z, 1.0, u, h5, h6, h7, h8, s, e, m2);
                between(m1, m2, w, s, e, out);
            }
            s = e;
        }
    }

    /** The places s to e of one cell, one after another. */
    private void single(int h1, int h2, int h3, int h4, int h5, int h6, int h7, int h8, int s, int e, double[] out) {
        double c1 = GY[h1] * Y0, c2 = GY[h2] * Y0, c3 = GY[h3] * Y1, c4 = GY[h4] * Y1;
        double c5 = GY[h5] * Y0, c6 = GY[h6] * Y0, c7 = GY[h7] * Y1, c8 = GY[h8] * Y1;
        for (int j = s; j < e; j++) {
            double x = this.x[j], z = this.z[j], xx = x - 1, zz = z - 1, u = this.u[j];
            double g1 = GX[h1] * x + c1 + GZ[h1] * z, g2 = GX[h2] * xx + c2 + GZ[h2] * z;
            double g3 = GX[h3] * x + c3 + GZ[h3] * z, g4 = GX[h4] * xx + c4 + GZ[h4] * z;
            double g5 = GX[h5] * x + c5 + GZ[h5] * zz, g6 = GX[h6] * xx + c6 + GZ[h6] * zz;
            double g7 = GX[h7] * x + c7 + GZ[h7] * zz, g8 = GX[h8] * xx + c8 + GZ[h8] * zz;
            double l1 = g1 + u * (g2 - g1), l2 = g3 + u * (g4 - g3);
            double l3 = g5 + u * (g6 - g5), l4 = g7 + u * (g8 - g7);
            double a = l1 + V * (l2 - l1), b = l3 + V * (l4 - l3);
            out[j] = (a + w[j] * (b - a)) * 1.25;
        }
    }

    /**
     * One face of a cell's cube, the one {@code dz} on along z: the noise's four corners there, met along x and then
     * across the slice. (Kept this short on purpose: a longer loop is not unrolled, and then not made into vectors.)
     */
    private static void face(double[] x, double[] z, double dz, double[] u, int h1, int h2, int h3, int h4, int s, int e, double[] m) {
        double x1 = GX[h1], x2 = GX[h2], x3 = GX[h3], x4 = GX[h4], z1 = GZ[h1], z2 = GZ[h2], z3 = GZ[h3], z4 = GZ[h4];
        double c1 = GY[h1] * Y0, c2 = GY[h2] * Y0, c3 = GY[h3] * Y1, c4 = GY[h4] * Y1;
        for (int j = s; j < e; j++) {
            double a = x[j], b = a - 1, c = z[j] - dz, t = u[j];
            double g1 = x1 * a + c1 + z1 * c, g3 = x3 * a + c3 + z3 * c;
            double l1 = g1 + t * (x2 * b + c2 + z2 * c - g1), l2 = g3 + t * (x4 * b + c4 + z4 * c - g3);
            m[j] = l1 + V * (l2 - l1);
        }
    }

    private static void between(double[] m1, double[] m2, double[] w, int s, int e, double[] out) {
        for (int j = s; j < e; j++) out[j] = (m1[j] + w[j] * (m2[j] - m1[j])) * 1.25;
    }

    // ============================================================================================ with its slope

    /**
     * How far each place lies from the zero line of a noise ({@link GardensPlan#zldA}), for places given as warped world
     * columns: {@code out[j] = zldA(p, scale, wx[j], wz[j])}.
     */
    void zeroLine(int[] p, double scale, double[] wx, double[] wz, int from, int to, double[] out) {
        over(wx, scale, from, to, bx);
        over(wz, scale, from, to, bz);
        turn(bx, bz, from, to);
        double[] val = one;
        for (int s = from; s < to; ) {
            int e = run(s, to);
            int X = ((int) (long) fx[s]) & 255, Z = ((int) (long) fz[s]) & 255;
            int A = p[X], AA = p[A] + Z, AB = p[A + 1] + Z, B = p[X + 1], BA = p[B] + Z, BB = p[B + 1] + Z;
            int h1 = p[AA] & 15, h2 = p[BA] & 15, h3 = p[AB] & 15, h4 = p[BB] & 15;
            int h5 = p[AA + 1] & 15, h6 = p[BA + 1] & 15, h7 = p[AB + 1] & 15, h8 = p[BB + 1] & 15;
            // the value, and on the way what the slope along x needs of the corners
            steps(x, z, 0.0, h1, h2, h3, h4, s, e, d1, d2);
            face(x, z, 0.0, u, h1, h2, h3, h4, s, e, m1);
            slope(x, u, d1, d2, h1, h2, h3, h4, s, e, d3);
            steps(x, z, 1.0, h5, h6, h7, h8, s, e, d1, d2);
            face(x, z, 1.0, u, h5, h6, h7, h8, s, e, m2);
            slope(x, u, d1, d2, h5, h6, h7, h8, s, e, d4);
            between(m1, m2, w, s, e, val);
            mix(d3, d4, w, s, e, bx);
            rise(z, u, w, m1, m2, GZ[h1], GZ[h2], GZ[h3], GZ[h4], GZ[h5], GZ[h6], GZ[h7], GZ[h8], s, e, bz);
            s = e;
        }
        distance(val, bx, bz, scale, from, to, out);
    }

    private static void over(double[] a, double scale, int from, int to, double[] out) {
        for (int j = from; j < to; j++) out[j] = a[j] / scale;
    }

    /** The corners' steps along x on one face: under the slice (d1) and over it (d2). */
    private static void steps(double[] x, double[] z, double dz, int h1, int h2, int h3, int h4, int s, int e, double[] d1, double[] d2) {
        double x1 = GX[h1], x2 = GX[h2], x3 = GX[h3], x4 = GX[h4], z1 = GZ[h1], z2 = GZ[h2], z3 = GZ[h3], z4 = GZ[h4];
        double c1 = GY[h1] * Y0, c2 = GY[h2] * Y0, c3 = GY[h3] * Y1, c4 = GY[h4] * Y1;
        for (int j = s; j < e; j++) {
            double a = x[j], b = a - 1, c = z[j] - dz;
            d1[j] = x2 * b + c2 + z2 * c - (x1 * a + c1 + z1 * c);
            d2[j] = x4 * b + c4 + z4 * c - (x3 * a + c3 + z3 * c);
        }
    }

    /** The slope along x on one face. */
    private static void slope(double[] x, double[] u, double[] d1, double[] d2, int h1, int h2, int h3, int h4, int s, int e, double[] out) {
        double x1 = GX[h1], x3 = GX[h3], s1 = GX[h2] - GX[h1], s2 = GX[h4] - GX[h3];
        for (int j = s; j < e; j++) {
            double t = x[j], du = 30.0 * t * t * (t * (t - 2.0) + 1.0);
            double a1 = x1 + u[j] * s1 + du * d1[j], a2 = x3 + u[j] * s2 + du * d2[j];
            out[j] = a1 + V * (a2 - a1);
        }
    }

    private static void mix(double[] a, double[] b, double[] w, int s, int e, double[] out) {
        for (int j = s; j < e; j++) out[j] = a[j] + w[j] * (b[j] - a[j]);
    }

    /** The slope along z. */
    private static void rise(double[] z, double[] u, double[] w, double[] m1, double[] m2, double z1, double z2, double z3, double z4,
                             double z5, double z6, double z7, double z8, int s, int e, double[] out) {
        double s1 = z2 - z1, s2 = z4 - z3, s3 = z6 - z5, s4 = z8 - z7;
        for (int j = s; j < e; j++) {
            double t = u[j], v = z[j];
            double c1 = z1 + t * s1, c2 = z3 + t * s2, c3 = z5 + t * s3, c4 = z7 + t * s4;
            double e1 = c1 + V * (c2 - c1), e2 = c3 + V * (c4 - c3);
            out[j] = e1 + w[j] * (e2 - e1) + 30.0 * v * v * (v * (v - 2.0) + 1.0) * (m2[j] - m1[j]);
        }
    }

    /** From the value and its slope on the lattice to the distance: n2d's turn back, then zldA's rule. */
    private static void distance(double[] val, double[] dX, double[] dZ, double scale, int from, int to, double[] out) {
        double least = 0.3 / scale;
        for (int j = from; j < to; j++) {
            double gx = 1.25 * (dX[j] * C35 + dZ[j] * S35) / scale, gz = 1.25 * (-dX[j] * S35 + dZ[j] * C35) / scale;
            out[j] = Math.sqrt(gx * gx + gz * gz);
        }
        for (int j = from; j < to; j++) out[j] = Math.abs(val[j]) / Math.max(out[j], least);
    }
}
