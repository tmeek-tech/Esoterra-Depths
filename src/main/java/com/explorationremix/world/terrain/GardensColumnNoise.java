package com.explorationremix.world.terrain;

import static com.explorationremix.world.terrain.GardensNoise.GX;
import static com.explorationremix.world.terrain.GardensNoise.GY;
import static com.explorationremix.world.terrain.GardensNoise.GZ;
import static com.explorationremix.world.terrain.GardensNoise.fade;

/**
 * {@link GardensNoise#n3} up and down a column, bit for bit: the column's own cell, its place in it and its weights are
 * worked out once, and the eight gradients of a cell (fourteen reads that wait on one another) once for all the rows
 * in it. The sums are the single form's own, in its own order: that is what keeps them bit for bit.
 *
 * <p>Holds its column, so each thread needs its own.
 */
final class GardensColumnNoise {
    private final int[] p;
    private int xc, zc, yc;
    private double x, z, u, w;
    /** Each corner's gradient times its offset along x and along z, and its slope along y. */
    private double x1, x2, x3, x4, x5, x6, x7, x8, z1, z2, z3, z4, z5, z6, z7, z8, y1, y2, y3, y4, y5, y6, y7, y8;

    GardensColumnNoise(int[] p) { this.p = p; }

    /** The column at (x, z), in the noise's own units. */
    void at(double x, double z) {
        double fx = Math.floor(x), fz = Math.floor(z);
        xc = ((int) (long) fx) & 255;
        zc = ((int) (long) fz) & 255;
        this.x = x - fx;
        this.z = z - fz;
        u = fade(this.x);
        w = fade(this.z);
        yc = -1;
    }

    private void cell(int c) {
        yc = c;
        int[] p = this.p;
        int A = p[xc] + c, AA = p[A] + zc, AB = p[A + 1] + zc, B = p[xc + 1] + c, BA = p[B] + zc, BB = p[B + 1] + zc;
        int h1 = p[AA] & 15, h2 = p[BA] & 15, h3 = p[AB] & 15, h4 = p[BB] & 15;
        int h5 = p[AA + 1] & 15, h6 = p[BA + 1] & 15, h7 = p[AB + 1] & 15, h8 = p[BB + 1] & 15;
        double x = this.x, z = this.z, xx = x - 1, zz = z - 1;
        x1 = GX[h1] * x;
        x2 = GX[h2] * xx;
        x3 = GX[h3] * x;
        x4 = GX[h4] * xx;
        x5 = GX[h5] * x;
        x6 = GX[h6] * xx;
        x7 = GX[h7] * x;
        x8 = GX[h8] * xx;
        z1 = GZ[h1] * z;
        z2 = GZ[h2] * z;
        z3 = GZ[h3] * z;
        z4 = GZ[h4] * z;
        z5 = GZ[h5] * zz;
        z6 = GZ[h6] * zz;
        z7 = GZ[h7] * zz;
        z8 = GZ[h8] * zz;
        y1 = GY[h1];
        y2 = GY[h2];
        y3 = GY[h3];
        y4 = GY[h4];
        y5 = GY[h5];
        y6 = GY[h6];
        y7 = GY[h7];
        y8 = GY[h8];
    }

    /** {@code GardensNoise.n3(p, x, y, z)} in the column. */
    double n3(double y) {
        double fy = Math.floor(y);
        int c = ((int) (long) fy) & 255;
        if (c != yc) cell(c);
        y -= fy;
        double v = fade(y), yy = y - 1, u = this.u;
        double g1 = x1 + y1 * y + z1, g2 = x2 + y2 * y + z2, g3 = x3 + y3 * yy + z3, g4 = x4 + y4 * yy + z4;
        double g5 = x5 + y5 * y + z5, g6 = x6 + y6 * y + z6, g7 = x7 + y7 * yy + z7, g8 = x8 + y8 * yy + z8;
        double l1 = g1 + u * (g2 - g1), l2 = g3 + u * (g4 - g3), l3 = g5 + u * (g6 - g5), l4 = g7 + u * (g8 - g7);
        double m1 = l1 + v * (l2 - l1), m2 = l3 + v * (l4 - l3);
        return m1 + w * (m2 - m1);
    }
}
