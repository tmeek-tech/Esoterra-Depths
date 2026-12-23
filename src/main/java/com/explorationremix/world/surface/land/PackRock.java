package com.explorationremix.world.surface.land;

import java.util.concurrent.ConcurrentHashMap;

/**
 * The pack's own rock in and round a chunk, at any point (biome overhaul, Phase 6, 0.45.0): its density read at the corners
 * of the noise cells and straight between them, as the world builds its ground. A feature that shapes a cliff asks it, not
 * the blocks that stand there, so what the chunk next door has already cut or laid changes nothing here, and a cliff's
 * ledges run on over the chunks' borders whichever is made first.
 */
final class PackRock {
    /** A noise cell's width and height, vanilla's and Tectonic's. */
    private static final int WIDE = 4, TALL = 8;
    /** How many cells round the chunk are read: a cliff's face is never moved this far. */
    private static final int AROUND = 3, N = 16 / WIDE + 2 * AROUND + 1;
    /** How far under the sea and over it the rock is read. */
    static final int BELOW = 40, ABOVE = 72;
    static final int UP = (BELOW + ABOVE) / TALL + 2;

    private final int cx, cz;
    /** The lowest height read. */
    final int low;
    private final double[][] columns = new double[N * N][];

    /** The corner columns worked out so far: each is asked for by every chunk round it. */
    private static final class Made {
        final PackLand land;
        final ConcurrentHashMap<Long, double[]> columns = new ConcurrentHashMap<>();

        Made(PackLand land) { this.land = land; }
    }

    private static volatile Made made;

    PackRock(PackLand land, int x0, int z0) {
        cx = Math.floorDiv(x0, WIDE) - AROUND;
        cz = Math.floorDiv(z0, WIDE) - AROUND;
        low = Math.floorDiv(land.seaLevel() - BELOW, TALL) * TALL;
        Made m = made;
        if (m == null || !m.land.equals(land) || m.columns.size() > 8192) made = m = new Made(land);
        for (int i = 0; i < N; i++) {
            for (int j = 0; j < N; j++) {
                int x = (cx + i) * WIDE, z = (cz + j) * WIDE;
                long key = ((long) x << 32) ^ (z & 0xffffffffL);
                double[] column = m.columns.get(key);
                if (column == null) {
                    column = new double[UP];
                    for (int k = 0; k < UP; k++) column[k] = land.density(x, low + k * TALL, z);
                    m.columns.put(key, column);
                }
                columns[i * N + j] = column;
            }
        }
    }

    /** The pack's density at a point: over 0 in its rock. Past the ground that was read, the nearest that was. */
    double at(double x, double y, double z) {
        double fx = clamp(x / WIDE - cx, N - 1), fy = clamp((y - low) / TALL, UP - 1), fz = clamp(z / WIDE - cz, N - 1);
        int i = Math.min((int) fx, N - 2), k = Math.min((int) fy, UP - 2), j = Math.min((int) fz, N - 2);
        fx -= i;
        fy -= k;
        fz -= j;
        double[] a = columns[i * N + j], b = columns[(i + 1) * N + j], c = columns[i * N + j + 1], d = columns[(i + 1) * N + j + 1];
        double lo = lerp(fz, lerp(fx, a[k], b[k]), lerp(fx, c[k], d[k])), hi = lerp(fz, lerp(fx, a[k + 1], b[k + 1]), lerp(fx, c[k + 1], d[k + 1]));
        return lerp(fy, lo, hi);
    }

    private static double clamp(double v, double most) { return v < 0 ? 0 : v > most ? most : v; }

    private static double lerp(double t, double a, double b) { return a + t * (b - a); }
}
