package com.explorationremix.world.nether;

import com.explorationremix.world.terrain.Hashing;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/**
 * Nether quartz in veins of crimsite (0.33.3; Taran, 2026-12-02: "Can you have nether quartz generate in veins in the
 * nether with crimsite?"), as vanilla's ore veins have copper ore in granite and iron ore in tuff.
 *
 * <p>Vanilla's veins come from three noises in the overworld's noise router (OreVeinifier): a broad one marks the
 * stretches of rock that hold veins (where it is far from zero), two finer ones cross in long winding ribbons through
 * them (where both are near zero; {@link #RIBBON} draws them thicker than vanilla's), and in a ribbon seven blocks in ten
 * are vein: filler mostly, ore one block in ten at a stretch's edge up to three in ten deep in it, where a fourth
 * noise leaves no gap. The Nether's noise settings turn ore veins off, so this redraws them with vanilla's own noises, numbers and cell grid (4 by 8 by 4, as the Nether's
 * noise cells), from the Nether's floor to its roof ({@link #MARGIN} rows off each), quartz in either sign of the
 * broad noise where vanilla splits copper from iron by its sign. The vein's rock is Create's crimsite, its ore vanilla's
 * nether quartz ore; vanilla's raw ore blocks have a stand-in here only when {@link #BLOCK_CHANCE} says so.
 *
 * <p>Pure noise: which part of a vein each block is. {@link NetherQuartzVeinsFeature} sets the blocks.
 */
public final class NetherQuartzVeins {
    /** Vanilla's numbers (OreVeinifier, 1.20.1). */
    static final float THRESHOLD = 0.4F, MAX_ROUNDOFF = 0.2F, SOLIDNESS = 0.7F, MIN_RICH = 0.1F, MAX_RICH = 0.3F, RICH_AT = 0.6F,
            GAP_SKIP = -0.3F;
    static final int ROUNDOFF = 20;
    /**
     * A ribbon: both ribbon noises within this of zero. Vanilla's 0.08 draws veins about three blocks thick, which read
     * as thin streaks across the Nether's caverns (Amplified Nether's run a hundred blocks and more); 0.12 draws them
     * about half as thick again, and about twice the vein and quartz, close to the scattered quartz they stand in for.
     */
    static final double RIBBON = 0.12;
    /** Vanilla's raw ore block share is 0.02; quartz has no raw block, so none unless a card asks for one. */
    static final float BLOCK_CHANCE = 0.0F;
    /** The noise cells the broad and ribbon noises are drawn on and blended across, as the Nether's (4 across, 8 up). */
    static final int CELL_W = 4, CELL_H = 8;
    /** Rows kept off the Nether's floor and roof (its bedrock). */
    static final int MARGIN = 8;

    /** What a block of a vein is. */
    public enum Part { FILLER, ORE, BLOCK }

    /** Takes each block of a vein. */
    public interface Sink { void part(int x, int y, int z, Part part); }

    private final long seed;
    private final int floor, depth, lo, hi;
    private final Noise toggle, veinA, veinB, gap;
    private final long solid, rich, block;

    public NetherQuartzVeins(long seed, int floor, int depth) {
        this.seed = seed;
        this.floor = floor;
        this.depth = depth;
        this.lo = floor + MARGIN;
        this.hi = floor + depth - 1 - MARGIN;
        PositionalRandomFactory f = new XoroshiroRandomSource(seed).forkPositional();
        // vanilla's ore_veininess, ore_vein_a, ore_vein_b and ore_gap, under names of their own
        toggle = new Noise(f.fromHashOf("explorationremix:nether_quartz_veininess"), -8);
        veinA = new Noise(f.fromHashOf("explorationremix:nether_quartz_vein_a"), -7);
        veinB = new Noise(f.fromHashOf("explorationremix:nether_quartz_vein_b"), -7);
        gap = new Noise(f.fromHashOf("explorationremix:nether_quartz_gap"), -5);
        solid = Hashing.mix(seed, 0x51756172L, 1, 0);
        rich = Hashing.mix(seed, 0x51756172L, 2, 0);
        block = Hashing.mix(seed, 0x51756172L, 3, 0);
    }

    private static volatile NetherQuartzVeins last;

    /** The veins of a world (one kept: the Nether's generator asks for the same seed and rows every time). */
    public static NetherQuartzVeins of(long seed, int floor, int depth) {
        NetherQuartzVeins v = last;
        if (v == null || v.seed != seed || v.floor != floor || v.depth != depth) last = v = new NetherQuartzVeins(seed, floor, depth);
        return v;
    }

    /** The lowest and highest rows a vein reaches. */
    public int lowest() { return lo; }
    public int highest() { return hi; }

    /** Vanilla's broad noise (veinToggle: ore_veininess at 1.5 times the block's coordinates). */
    double toggle(double x, double y, double z) { return toggle.getValue(x * 1.5, y * 1.5, z * 1.5); }

    /**
     * Vanilla's two ribbon noises (ore_vein_a and ore_vein_b at 4 times the block's coordinates), each blended across
     * the cell signed, as the game blends them; a block lies in a ribbon where both are within {@link #RIBBON} of zero
     * (vanilla's veinRidged, -0.08 + the larger of the two sizes, below zero).
     */
    double veinA(double x, double y, double z) { return veinA.getValue(x * 4.0, y * 4.0, z * 4.0); }
    double veinB(double x, double y, double z) { return veinB.getValue(x * 4.0, y * 4.0, z * 4.0); }

    /** Hands every vein block of the chunk to the sink, bottom up. */
    public void chunk(int chunkX, int chunkZ, Sink sink) {
        if (hi < lo) return;
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        int nx = 16 / CELL_W + 1, nz = nx;
        // the cell rows from the Nether's floor that touch the vein rows
        int j0 = Math.floorDiv(lo - floor, CELL_H), j1 = Math.floorDiv(hi - floor, CELL_H) + 1, ny = j1 - j0 + 1;
        double[] t = new double[nx * ny * nz], a = new double[nx * ny * nz], b = new double[nx * ny * nz];
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < ny; j++)
                for (int k = 0; k < nz; k++) {
                    double x = x0 + i * CELL_W, y = floor + (j0 + j) * CELL_H, z = z0 + k * CELL_W;
                    int at = (i * ny + j) * nz + k;
                    t[at] = toggle(x, y, z);
                    a[at] = veinA(x, y, z);
                    b[at] = veinB(x, y, z);
                }
        for (int j = 0; j < ny - 1; j++) {
            int cy = floor + (j0 + j) * CELL_H;
            for (int i = 0; i < nx - 1; i++)
                for (int k = 0; k < nz - 1; k++) {
                    // a blend of the corners lies between the least and the most of them: a cell whose corners all fall
                    // short of the threshold, or keep a ribbon noise all one side of its ribbon, holds no vein
                    double tMax = 0, aLo = Double.MAX_VALUE, aHi = -Double.MAX_VALUE, bLo = Double.MAX_VALUE, bHi = -Double.MAX_VALUE;
                    for (int c = 0; c < 8; c++) {
                        int at = ((i + (c & 1)) * ny + j + ((c >> 1) & 1)) * nz + k + ((c >> 2) & 1);
                        tMax = Math.max(tMax, Math.abs(t[at]));
                        aLo = Math.min(aLo, a[at]); aHi = Math.max(aHi, a[at]);
                        bLo = Math.min(bLo, b[at]); bHi = Math.max(bHi, b[at]);
                    }
                    if (tMax < THRESHOLD || aLo >= RIBBON || aHi <= -RIBBON || bLo >= RIBBON || bHi <= -RIBBON) continue;
                    cell(t, a, b, i, j, k, ny, nz, x0 + i * CELL_W, cy, z0 + k * CELL_W, sink);
                }
        }
    }

    /** A corner value blended into the cell at (fx, fy, fz), as the game blends its noise cells. */
    private static double blend(double[] v, int a000, int a100, int a010, int a110, double fx, double fy, double fz) {
        return Mth.lerp3(fx, fy, fz, v[a000], v[a100], v[a010], v[a110], v[a000 + 1], v[a100 + 1], v[a010 + 1], v[a110 + 1]);
    }

    /** The blocks of one noise cell, its corner values blended as the game blends its noise cells. */
    private void cell(double[] t, double[] a, double[] b, int i, int j, int k, int ny, int nz, int bx, int by, int bz, Sink sink) {
        int a000 = (i * ny + j) * nz + k, a100 = ((i + 1) * ny + j) * nz + k, a010 = (i * ny + j + 1) * nz + k, a110 = ((i + 1) * ny + j + 1) * nz + k;
        for (int dy = 0; dy < CELL_H; dy++) {
            int y = by + dy;
            if (y < lo || y > hi) continue;
            double fy = dy / (double) CELL_H;
            double roundoff = Mth.clampedMap(Math.min(hi - y, y - lo), 0.0, ROUNDOFF, -MAX_ROUNDOFF, 0.0);
            for (int dx = 0; dx < CELL_W; dx++) {
                double fx = dx / (double) CELL_W;
                for (int dz = 0; dz < CELL_W; dz++) {
                    double fz = dz / (double) CELL_W;
                    double strength = Math.abs(blend(t, a000, a100, a010, a110, fx, fy, fz));
                    if (strength + roundoff < THRESHOLD) continue;
                    int x = bx + dx, z = bz + dz;
                    if (unit(solid, x, y, z) > SOLIDNESS) continue;
                    double ridged = -RIBBON + Math.max(Math.abs(blend(a, a000, a100, a010, a110, fx, fy, fz)),
                            Math.abs(blend(b, a000, a100, a010, a110, fx, fy, fz)));
                    if (ridged >= 0) continue;
                    double richness = Mth.clampedMap(strength, THRESHOLD, RICH_AT, MIN_RICH, MAX_RICH);
                    Part p = unit(rich, x, y, z) < richness && gap.getValue(x, y, z) > GAP_SKIP
                            ? (unit(block, x, y, z) < BLOCK_CHANCE ? Part.BLOCK : Part.ORE) : Part.FILLER;
                    sink.part(x, y, z, p);
                }
            }
        }
    }

    private static double unit(long salt, int x, int y, int z) { return Hashing.unit(Hashing.mix(salt, x, y, z)); }

    /**
     * Vanilla's NormalNoise with one octave of amplitude 1 (two Perlin noises, the second read a touch farther out, summed
     * and scaled by a sixth over 0.2), built straight from its Perlin noises: NormalNoise's parameters record reaches
     * the game's registries as its class loads, so it cannot be made before the game has started (in tests).
     */
    static final class Noise {
        private static final double INPUT_FACTOR = 1.0181268882175227, FACTOR = (1.0 / 6.0) / 0.2;
        private final PerlinNoise first, second;

        Noise(RandomSource random, int firstOctave) {
            first = PerlinNoise.create(random, firstOctave, 1.0);
            second = PerlinNoise.create(random, firstOctave, 1.0);
        }

        double getValue(double x, double y, double z) {
            return (first.getValue(x, y, z) + second.getValue(x * INPUT_FACTOR, y * INPUT_FACTOR, z * INPUT_FACTOR)) * FACTOR;
        }
    }
}
