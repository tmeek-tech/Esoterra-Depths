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

    /** So far round a column a cliff, a pit or water is felt. */
    static final int NEAR = 8;
    /** What lies so much lower and takes no sand is a pit. */
    private static final int PIT = 5;
    /** How far off the columns of that square are, row by row. */
    private static final double[] FAR = new double[(2 * NEAR + 1) * (2 * NEAR + 1)];

    static { for (int k = 0; k < FAR.length; k++) FAR[k] = Math.hypot(k / (2 * NEAR + 1) - NEAR, k % (2 * NEAR + 1) - NEAR); }

    /**
     * How high a dune stands on a column with the land round it in mind (0.50.8): it runs out toward water and the brink of a pit, and climbs back from
     * the edge of a cliff in a slope. Down a hillside it goes on whole, as what lies lower there has a dune on it too. Until then any place five blocks
     * lower held it down, and wherever the desert sloped it lay in trenches up to six blocks deep along the slope.
     *
     * @param height how high the dune would stand on open ground
     * @param lay    how high the land lies round the column, {@link #NEAR} columns to each side at least
     * @param wet    where water lies
     * @param bare   where the ground is none that a dune lies on
     */
    static double beside(double height, int[][] lay, boolean[][] wet, boolean[][] bare, int a, int b) {
        double most = height;
        for (int da = -NEAR, k = 0; da <= NEAR; da++) {
            for (int db = -NEAR; db <= NEAR; db++, k++) {
                boolean water = wet[a + da][b + db];
                int down = lay[a][b] - lay[a + da][b + db];
                double d = FAR[k];
                if (down <= 2 && !water || d > NEAR + 0.5) continue;
                // as steep as sand lies, up to a block down for every block along and one more, a dune follows the ground
                double follows = water || down >= PIT && bare[a + da][b + db] ? 0 : height - Math.max(0, down - 1 - d);
                double off = Math.max(0, d - (water ? 1.5 : 0.5));
                most = Math.min(most, Math.max(follows, off * (1.1 + 0.06 * off)));
            }
        }
        return Math.max(0, most);
    }

    private static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    static double smooth(double v) {
        v = clamp(v);
        return v * v * (3 - 2 * v);
    }
}
