package com.explorationremix.world.terrain;

import static com.explorationremix.world.terrain.GardensNoise.n2;

/**
 * The kinds of garden in the Deep Gardens (0.48.2; Taran: "The Deep Gardens could probably have more variety and maybe
 * biome transitions like in the overworld, but try to keep its identity the same"). The vent field is laid out in lands
 * of about {@link #CELL} blocks, as the overworld is in biomes, and in each one kind of garden leads:
 * <ul>
 * <li>{@link #NEON}: the glow mats, meadows and neon giants the Gardens have always had, the most common;</li>
 * <li>{@link #BLACKLIGHT}: the Blacklight Groves, dusky, where Blacklight Caps of every size take the neon's place;</li>
 * <li>{@link #STARLIT}: the Starlit Seeps, dark halls of glowworms over broad pools of oil;</li>
 * <li>{@link #PLUMES}: the Plume Fields, vents with beds of tube worms spread wide round their feet.</li>
 * </ul>
 * A land reaches from the layer's top to its bottom, so that going down inside one shows the same garden growing richer
 * (GardensDress scales what it adds by the band: hints of it in the Seep Beds, the most in the Vent Domes). Two lands
 * run over into each other: each kind has a weight at each column, they add up to 1, and round a border the weights slide
 * from the one to the other over about {@code 2 * BLEND} blocks. Everything that grows reads them as chances or shares, so
 * a border is a scatter and never a line.
 *
 * <p>The lands are the cells round jittered lattice points (the nearest point's, over coordinates bent by two noises), and
 * the kinds are dealt over the lattice by a low-discrepancy sequence with a little noise, so that neighbours mostly differ
 * and each kind keeps its share ({@link #UPTO}) over any few cells. A pure function of the seed: safe on any thread.
 */
public final class GardensKinds {
    public static final int NEON = 0, BLACKLIGHT = 1, STARLIT = 2, PLUMES = 3, COUNT = 4;

    /** A land's breadth (blocks), how far its point strays from its lattice place (of a cell), half the width of a border. */
    static final double CELL = 112, JITTER = 0.34, BLEND = 11;
    /** Each kind's share of the lands, running on. */
    static final double[] UPTO = {0.40, 0.63, 0.84, 1.0};
    /** The bends of the borders: broad ones, and small ones that fray them. */
    private static final double BEND = 15, BEND_L = 47, FRAY = 5, FRAY_L = 12;

    private final long seed;
    private final int[] bx, bz, fx, fz;

    GardensKinds(GardensPlan plan) {
        seed = Hashing.mix(plan.seed, 0x4B696E6473L, 0, 0);
        bx = plan.perm(plan.seed + 5401);
        bz = plan.perm(plan.seed + 5402);
        fx = plan.perm(plan.seed + 5403);
        fz = plan.perm(plan.seed + 5404);
    }

    /** The kind dealt to a lattice cell. */
    int dealt(int i, int j) {
        double u = 0.7548776662466927 * i + 0.5698402909980532 * j + 0.26 * (Hashing.unit(Hashing.mix(seed, i, j, 3)) - 0.5) + Hashing.unit(seed);
        u -= Math.floor(u);
        for (int k = 0; k < COUNT - 1; k++) if (u < UPTO[k]) return k;
        return COUNT - 1;
    }

    /** The weights of the kinds at a column, into {@code out}: they add up to 1. */
    public void weights(double x, double z, double[] out) {
        double wx = x + BEND * n2(bx, x / BEND_L, z / BEND_L) + FRAY * n2(fx, x / FRAY_L, z / FRAY_L);
        double wz = z + BEND * n2(bz, x / BEND_L, z / BEND_L) + FRAY * n2(fz, x / FRAY_L, z / FRAY_L);
        int ci = (int) Math.floor(wx / CELL), cj = (int) Math.floor(wz / CELL);
        double[] d = new double[25];
        double least = Double.MAX_VALUE;
        for (int a = 0; a < 25; a++) {
            int i = ci + a / 5 - 2, j = cj + a % 5 - 2;
            long h = Hashing.mix(seed, i, j, 1);
            double px = (i + 0.5 + JITTER * (2 * Hashing.unit(h, 1) - 1)) * CELL - wx, pz = (j + 0.5 + JITTER * (2 * Hashing.unit(h, 2) - 1)) * CELL - wz;
            d[a] = Math.sqrt(px * px + pz * pz);
            least = Math.min(least, d[a]);
        }
        java.util.Arrays.fill(out, 0, COUNT, 0);
        double sum = 0;
        for (int a = 0; a < 25; a++) {
            double t = 1 - (d[a] - least) / (2 * BLEND);
            if (t <= 0) continue;
            t = t * t * (3 - 2 * t);
            out[dealt(ci + a / 5 - 2, cj + a % 5 - 2)] += t;
            sum += t;
        }
        for (int k = 0; k < COUNT; k++) out[k] /= sum;
    }

    /** The kind that leads at a column. */
    public int at(double x, double z) {
        double[] w = new double[COUNT];
        weights(x, z, w);
        int best = 0;
        for (int k = 1; k < COUNT; k++) if (w[k] > w[best]) best = k;
        return best;
    }

    /** The columns between two that a window works out for itself; those between are blended from the four round them. */
    private static final int STEP = 4;

    /**
     * The weights over a window of columns, by kind and {@code i * nz + j}: worked out at every {@link #STEP}th column of
     * the world, the same ones for every window, and blended between.
     */
    float[][] window(int x0, int z0, int nx, int nz) {
        int gx = Math.floorDiv(x0, STEP), gz = Math.floorDiv(z0, STEP), wx = Math.floorDiv(x0 + nx - 1, STEP) + 2 - gx, wz = Math.floorDiv(z0 + nz - 1, STEP) + 2 - gz;
        float[][] at = new float[COUNT][wx * wz], out = new float[COUNT][nx * nz];
        double[] w = new double[COUNT];
        for (int i = 0; i < wx; i++)
            for (int j = 0; j < wz; j++) {
                weights((gx + i) * STEP, (gz + j) * STEP, w);
                for (int k = 0; k < COUNT; k++) at[k][i * wz + j] = (float) w[k];
            }
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < nz; j++) {
                int a = Math.floorDiv(x0 + i, STEP) - gx, c = Math.floorDiv(z0 + j, STEP) - gz, o = a * wz + c;
                float fx = Math.floorMod(x0 + i, STEP) / (float) STEP, fz = Math.floorMod(z0 + j, STEP) / (float) STEP;
                for (int k = 0; k < COUNT; k++) {
                    float[] v = at[k];
                    float lo = v[o] + fz * (v[o + 1] - v[o]), hi = v[o + wz] + fz * (v[o + wz + 1] - v[o + wz]);
                    out[k][i * nz + j] = lo + fx * (hi - lo);
                }
            }
        return out;
    }
}
