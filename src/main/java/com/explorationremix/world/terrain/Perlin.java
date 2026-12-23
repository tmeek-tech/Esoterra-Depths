package com.explorationremix.world.terrain;

/**
 * Seeded gradient (Perlin) noise in two and three dimensions. Output is roughly in [-1, 1]. Gradient noise has no
 * visible lattice, unlike value noise, so cave walls and stone patches never line up with the block grid.
 */
public final class Perlin {
    private final int[] p = new int[512];
    private final double ox, oy, oz;

    public Perlin(long seed) {
        int[] perm = new int[256];
        for (int i = 0; i < 256; i++) perm[i] = i;
        long s = seed;
        for (int i = 255; i > 0; i--) {
            s = Hashing.mix(s, i, 0x51, 0x7F);
            int j = (int) Long.remainderUnsigned(s, i + 1L);
            int t = perm[i]; perm[i] = perm[j]; perm[j] = t;
        }
        for (int i = 0; i < 512; i++) p[i] = perm[i & 255];
        ox = Hashing.unit(Hashing.mix(seed, 1, 2, 3)) * 256.0;
        oy = Hashing.unit(Hashing.mix(seed, 4, 5, 6)) * 256.0;
        oz = Hashing.unit(Hashing.mix(seed, 7, 8, 9)) * 256.0;
    }

    private static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }
    private static double lerp(double t, double a, double b) { return a + t * (b - a); }
    private static int floor(double v) { int i = (int) v; return v < i ? i - 1 : i; }

    /**
     * The gradients, from tables: which one comes next can't be guessed, and a wrongly guessed branch costs more than
     * the noise's arithmetic. A 0 times a part of the offset adds nothing, so the sums are bit for bit those of the two
     * (or one) parts a gradient has.
     */
    private static final double[] X3 = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0},
            Y3 = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1},
            Z3 = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};
    private static final double[] X2 = {1, -1, 1, -1, 1.4142, -1.4142, 0, 0}, Z2 = {1, 1, -1, -1, 0, 0, 1.4142, -1.4142};

    private static double grad3(int h, double x, double y, double z) {
        h &= 15;
        return X3[h] * x + Y3[h] * y + Z3[h] * z;
    }

    private static double grad2(int h, double x, double z) {
        h &= 7;
        return X2[h] * x + Z2[h] * z;
    }

    /** 3D gradient noise, roughly in [-1, 1]. */
    public double noise3(double x, double y, double z) {
        x += ox; y += oy; z += oz;
        int X = floor(x), Y = floor(y), Z = floor(z);
        double fx = x - X, fy = y - Y, fz = z - Z;
        X &= 255; Y &= 255; Z &= 255;
        double u = fade(fx), v = fade(fy), w = fade(fz);
        int A = p[X] + Y, AA = p[A] + Z, AB = p[A + 1] + Z;
        int B = p[X + 1] + Y, BA = p[B] + Z, BB = p[B + 1] + Z;
        return lerp(w,
                lerp(v, lerp(u, grad3(p[AA], fx, fy, fz), grad3(p[BA], fx - 1, fy, fz)),
                        lerp(u, grad3(p[AB], fx, fy - 1, fz), grad3(p[BB], fx - 1, fy - 1, fz))),
                lerp(v, lerp(u, grad3(p[AA + 1], fx, fy, fz - 1), grad3(p[BA + 1], fx - 1, fy, fz - 1)),
                        lerp(u, grad3(p[AB + 1], fx, fy - 1, fz - 1), grad3(p[BB + 1], fx - 1, fy - 1, fz - 1))));
    }

    /** 2D gradient noise, roughly in [-1, 1]. */
    public double noise2(double x, double z) {
        x += ox; z += oz;
        int X = floor(x), Z = floor(z);
        double fx = x - X, fz = z - Z;
        X &= 255; Z &= 255;
        double u = fade(fx), v = fade(fz);
        int a = p[X] + Z, b = p[X + 1] + Z;
        return 0.75 * lerp(v, lerp(u, grad2(p[a], fx, fz), grad2(p[b], fx - 1, fz)),
                lerp(u, grad2(p[a + 1], fx, fz - 1), grad2(p[b + 1], fx - 1, fz - 1)));
    }

    /**
     * {@link #noise2} with its gradient: the value, and {@code d[0]} and {@code d[1]} set to its slope along x and z (per
     * unit of the noise's own coordinates). Used where a shape needs the distance to a zero line, |f| / |grad f|.
     */
    public double noise2(double x, double z, double[] d) {
        x += ox; z += oz;
        int X = floor(x), Z = floor(z);
        double fx = x - X, fz = z - Z;
        X &= 255; Z &= 255;
        double u = fade(fx), v = fade(fz);
        double du = 30 * fx * fx * (fx - 1) * (fx - 1), dv = 30 * fz * fz * (fz - 1) * (fz - 1);
        int a = p[X] + Z, b = p[X + 1] + Z;
        int h00 = p[a] & 7, h10 = p[b] & 7, h01 = p[a + 1] & 7, h11 = p[b + 1] & 7;
        double g00 = grad2(h00, fx, fz), g10 = grad2(h10, fx - 1, fz), g01 = grad2(h01, fx, fz - 1), g11 = grad2(h11, fx - 1, fz - 1);
        double lo = lerp(u, g00, g10), hi = lerp(u, g01, g11);
        double loX = lerp(u, X2[h00], X2[h10]) + du * (g10 - g00), hiX = lerp(u, X2[h01], X2[h11]) + du * (g11 - g01);
        double loZ = lerp(u, Z2[h00], Z2[h10]), hiZ = lerp(u, Z2[h01], Z2[h11]);
        d[0] = 0.75 * lerp(v, loX, hiX);
        d[1] = 0.75 * (lerp(v, loZ, hiZ) + dv * (hi - lo));
        return 0.75 * lerp(v, lo, hi);
    }

    /** Fractal 2D noise: {@code octaves} layers, each twice the frequency and half the weight. Normalised to about [-1, 1]. */
    public double fbm2(double x, double z, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise2(x * f + i * 31.7, z * f - i * 17.3);
            norm += amp;
            amp *= 0.5;
            f *= 2.03;
        }
        return sum / norm * 1.35;
    }

    /** Fractal 3D noise, normalised to about [-1, 1]. */
    public double fbm3(double x, double y, double z, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise3(x * f + i * 31.7, y * f + i * 11.1, z * f - i * 17.3);
            norm += amp;
            amp *= 0.5;
            f *= 2.03;
        }
        return sum / norm * 1.3;
    }
}
