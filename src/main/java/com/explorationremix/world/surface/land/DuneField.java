package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

/**
 * The Dune Sea's sand (biome overhaul, Phase 4, 0.42.0): how far the dunes stand over the desert floor at each column,
 * from the world's seed alone. Tectonic lays its deserts within a few blocks of the sea and has no dunes of its own, so
 * the dunes are sand raised on that floor; every chunk raises its own columns by this height and the crests run on
 * over chunk borders.
 *
 * <p>The dunes lie across the world's one prevailing wind (the wind the windbent trees lean with): long winding
 * crests about {@link #WAVELENGTH} blocks apart, each with a long gentle back toward the wind and a short steep slip
 * face away from it. A crest rises and falls along its length, and whole stretches build up or thin out over a few
 * hundred blocks, on a low swell, with small dunes crossing the troughs.
 */
public final class DuneField {
    /** The tallest a dune stands over the floor. */
    public static final double MAX = 24.0;
    /** From one crest to the next, and the share of it the windward back takes. */
    static final double WAVELENGTH = 64.0, RISE = 0.7;
    private static final double MAIN = 17.0, SWELL = 6.0, SMALL = 2.2;

    private final Perlin warp, build, crest, swell;
    private final double windX, windZ;

    public DuneField(long seed) {
        warp = new Perlin(seed ^ 0xD00E5EA1L);
        build = new Perlin(seed ^ 0xD00E5EA2L);
        crest = new Perlin(seed ^ 0xD00E5EA3L);
        swell = new Perlin(seed ^ 0xD00E5EA4L);
        double bearing = 2 * Math.PI * Hashing.unit(Hashing.mix(seed, 0x57494E44L, 0, 0));
        windX = Math.cos(bearing);
        windZ = Math.sin(bearing);
    }

    /** The way the wind blows, as a unit vector (x, z): the slip faces look this way. */
    public double[] wind() { return new double[]{windX, windZ}; }

    /** How far the sand stands over the floor at a column, 0 to {@link #MAX}. */
    public double height(int x, int z) {
        // along the wind and across it
        double u = x * windX + z * windZ, v = z * windX - x * windZ;
        double w = 30.0 * warp.fbm2(x / 150.0, z / 150.0, 2);
        double p = (u + w) / WAVELENGTH;
        double k = Math.floor(p), t = p - k;
        double shape = t < RISE ? Math.pow(t / RISE, 1.25) : Math.pow((1 - t) / (1 - RISE), 0.9);
        // each crest its own rise and fall: the troughs, where the shape is nothing, hide the step from one to the next
        double along = 0.5 + 0.5 * crest.noise2(v / 60.0 + k * 31.7, k * 7.3 + 0.5);
        double grown = smooth(0.5 + 0.8 * build.noise2(x / 230.0, z / 230.0));
        double main = MAIN * (0.3 + 0.7 * grown) * (0.4 + 0.6 * clamp(along)) * shape;
        double base = SWELL * grown * clamp(0.5 + 0.5 * swell.noise2(x / 190.0, z / 190.0));
        // small dunes cross the troughs at an angle to the great ones, lying the same way round. A stretch of them
        // stands whole or not at all, with rounded crests: a small dune that faded out slowly ended in a tail one block
        // wide, a scratch across the sand.
        // Bend the small crests around the toes of the big ones. Moving their phase along
        // the ridge keeps the sand smooth, including at the joins between chunks.
        double curl = 5.0 * warp.noise3(v / 42.0, 0, u / 36.0);
        double p2 = (u * 0.82 + v * 0.57 + 0.6 * w + curl) / 24.0;
        double t2 = p2 - Math.floor(p2);
        double small = SMALL * (1 - 0.7 * shape) * smooth(t2 < RISE ? t2 / RISE : (1 - t2) / (1 - RISE))
                * smooth((swell.noise2(x / 45.0 + 91.0, z / 45.0) + 0.05) / 0.12);
        return Math.min(MAX, Math.max(0, base + main + small));
    }

    private static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    static double smooth(double v) {
        v = clamp(v);
        return v * v * (3 - 2 * v);
    }
}
