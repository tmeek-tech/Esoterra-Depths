package com.explorationremix.world.surface.land;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.util.function.Function;

/**
 * What a chunk by the sea knows of the shore round it (biome overhaul, Phase 6, 0.45.0): how far each of its columns lies
 * from the water's edge, how near each kind of coast is, and which way a cliff faces. All of it is worked out from the
 * pack's own ground on a lattice of 4 by 4 columns ({@link PackLand}), never from what stands in the world, and out to a reach
 * wider than any answer it gives, so two chunks side by side say the same of the ground between them.
 *
 * @param <K> the kinds of coast
 */
final class CoastChunk<K extends Enum<K>> {
    /** How far the shore is looked for, in blocks: {@link #inland} goes no further either way. */
    static final int REACH = 40;
    /** How near a kind of coast still counts, and how high ground is a cliff's top. */
    static final int NEAR = 24, HIGH = 8;
    private static final int Q = 4, OUT = REACH / Q, KEPT = 8, W = KEPT + 2 * OUT;

    final int x0, z0, sea;
    private final double[][] inland = new double[KEPT][KEPT], high = new double[KEPT][KEPT], crest = new double[KEPT][KEPT], cove = new double[KEPT][KEPT];
    private final double[][][] near;
    /** The least and the most of the pack's ground on the lattice, in blocks over the sea. */
    final int lowest, highest;

    private CoastChunk(PackLand land, int x0, int z0, int[][] h, int[][] kinds, int count) {
        this.x0 = x0;
        this.z0 = z0;
        sea = land.seaLevel();
        near = new double[count][][];
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int a = 0; a < W; a++) {
            for (int b = 0; b < W; b++) {
                lo = Math.min(lo, h[a][b]);
                hi = Math.max(hi, h[a][b]);
                if (kinds[a][b] >= 0 && near[kinds[a][b]] == null) near[kinds[a][b]] = new double[KEPT][KEPT];
            }
        }
        lowest = lo;
        highest = hi;
        for (int i = 0; i < KEPT; i++) for (int j = 0; j < KEPT; j++) knot(i, j, h, kinds);
    }

    /** The chunk's coast, or null where none of the kinds lies within reach. */
    @Nullable
    static <K extends Enum<K>> CoastChunk<K> of(PackLand land, int x0, int z0, int count, Function<Holder<Biome>, K> kind) {
        int[][] h = new int[W][W], kinds = new int[W][W];
        boolean any = false;
        for (int a = 0; a < W; a++) {
            for (int b = 0; b < W; b++) {
                int x = x0 + (a - OUT - 2) * Q + 2, z = z0 + (b - OUT - 2) * Q + 2;
                K k = kind.apply(land.biome(x, z));
                kinds[a][b] = k == null ? -1 : k.ordinal();
                h[a][b] = land.ground(x, z);
                any |= k != null;
            }
        }
        return any ? new CoastChunk<>(land, x0, z0, h, kinds, count) : null;
    }

    /** Ground under water: the sea's top block lies one under its level, so ground two under it is a block deep. */
    private static boolean wet(int h) { return h <= -2; }

    private void knot(int i, int j, int[][] h, int[][] kinds) {
        int a = i + OUT, b = j + OUT;
        boolean wet = wet(h[a][b]);
        double other = REACH + 2, top = 0, tops = 0, all = 0, crests = 0, dry = 0, round = 0;
        double[] far = new double[near.length];
        java.util.Arrays.fill(far, NEAR + 2);
        for (int da = -OUT; da <= OUT; da++) {
            for (int db = -OUT; db <= OUT; db++) {
                double d = Q * Math.sqrt(da * da + db * db);
                if (d > REACH) continue;
                int g = h[a + da][b + db], k = kinds[a + da][b + db];
                if (wet(g) != wet && d < other) other = d;
                if (k >= 0 && d < far[k]) far[k] = d;
                if (d < 14) {
                    double w = 1 - d / 14;
                    all += w;
                    if (g >= HIGH) top += w;
                }
                if (d < 26) {
                    double w = 1 - d / 26;
                    if (g >= HIGH) {
                        tops += w;
                        crests += w * g;
                    }
                    round += w;
                    if (!wet(g)) dry += w;
                }
            }
        }
        inland[i][j] = Math.min(REACH, other - 2) * (wet ? -1 : 1);
        high[i][j] = top / all;
        crest[i][j] = tops > 0 ? crests / tops : HIGH;
        cove[i][j] = dry / round;
        for (int k = 0; k < near.length; k++) if (near[k] != null) near[k][i][j] = Math.max(0, 1 - Math.max(0, far[k] - 3) / (NEAR - 3.0));
    }

    private double read(double[][] of, double x, double z) {
        double fx = (x - x0 - 2) / Q + 2, fz = (z - z0 - 2) / Q + 2;
        int i = Math.max(0, Math.min(KEPT - 2, (int) Math.floor(fx))), j = Math.max(0, Math.min(KEPT - 2, (int) Math.floor(fz)));
        double u = Math.max(0, Math.min(1, fx - i)), v = Math.max(0, Math.min(1, fz - j));
        return (of[i][j] * (1 - u) + of[i + 1][j] * u) * (1 - v) + (of[i][j + 1] * (1 - u) + of[i + 1][j + 1] * u) * v;
    }

    /** How far inland a column lies, in blocks: under 0 out in the water. */
    double inland(double x, double z) { return read(inland, x, z); }

    /** The share of high ground close round a column: a half on a cliff's edge. */
    double high(double x, double z) { return read(high, x, z); }

    /** How high the cliffs' tops near a column stand over the sea. */
    double crest(double x, double z) { return read(crest, x, z); }

    /** How much of what lies round a column is dry land: over a half in a cove, under it on a headland. */
    double cove(double x, double z) { return read(cove, x, z); }

    /** How near a kind of coast lies: 1 in it, nothing from {@link #NEAR} blocks off. */
    double near(K kind, double x, double z) { return near[kind.ordinal()] == null ? 0 : read(near[kind.ordinal()], x, z); }

    boolean has(K kind) { return near[kind.ordinal()] != null; }

    /** The way a cliff near a column faces, out to the open, as {x, z, how plainly}: nothing on level ground. */
    double[] faces(double x, double z) {
        double gx = high(x - 3, z) - high(x + 3, z), gz = high(x, z - 3) - high(x, z + 3), g = Math.hypot(gx, gz);
        return g < 0.02 ? new double[3] : new double[]{gx / g, gz / g, Math.min(1, g / 0.12)};
    }
}
