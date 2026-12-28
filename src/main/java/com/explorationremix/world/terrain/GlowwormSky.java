package com.explorationremix.world.terrain;

/**
 * How thickly the glowworms lie under the ceilings of their caverns (0.46.3). Seen from a lake's shore they are to look
 * like the night sky, not like a pattern of dots: a thin scatter of lone lights nearly everywhere, and through it a
 * winding band, as the Milky Way has, in which they crowd in clouds with dark lanes between them. A broad noise makes
 * some stretches of the caverns bright and leaves others with only a few lights.
 *
 * <p>A pure function of the seed: safe on any thread.
 */
public final class GlowwormSky {
    private final Perlin broad, band, bendX, bendZ, clouds, lanes;

    public GlowwormSky(long worldSeed) {
        long seed = worldSeed ^ 0x476C6F77736B7953L;
        broad = new Perlin(Hashing.mix(seed, 1, 0, 0));
        band = new Perlin(Hashing.mix(seed, 2, 0, 0));
        bendX = new Perlin(Hashing.mix(seed, 3, 0, 0));
        bendZ = new Perlin(Hashing.mix(seed, 4, 0, 0));
        clouds = new Perlin(Hashing.mix(seed, 5, 0, 0));
        lanes = new Perlin(Hashing.mix(seed, 6, 0, 0));
    }

    /** The share of the open rock overhead that carries glowworms round a block, {@value #LONE} to {@value #MOST}. */
    public double at(int x, int y, int z) {
        double bright = Math.max(0.45, clamp(0.85 + 1.5 * broad.noise2(x / 130.0, z / 130.0)));
        // clouds and the dark lanes that cut through them
        double c = smooth(clamp(0.5 + 1.7 * clouds.noise3(x / 10.0, y / 10.0, z / 10.0)));
        double lane = smooth(clamp(Math.abs(lanes.noise3(x / 15.0, y / 15.0, z / 15.0)) * 9 - 0.2));
        double crowd = (0.20 * c + 0.60 * band(x, y, z) * (0.2 + 0.8 * c)) * lane;
        return Math.min(MOST, LONE + bright * crowd);
    }

    /** Where in the winding band a block lies: 1 along its middle, 0 outside. */
    public double band(int x, int y, int z) {
        double bx = x + 14 * bendX.noise2(x / 50.0, z / 50.0), bz = z + 14 * bendZ.noise2(x / 50.0, z / 50.0);
        return smooth(clamp(1.15 - 5.0 * Math.abs(band.noise3(bx / 46.0, y / 70.0, bz / 46.0))));
    }

    /** How many handfuls a block of them holds: one where they are thin, two and three where they crowd. */
    public static int handfuls(double share, double roll) {
        double three = Math.max(0, share - 0.12) * 0.8, two = 0.12 + share * 0.6;
        return roll < three ? 3 : roll < three + two ? 2 : 1;
    }

    /** The share of lone lights, wherever the caverns are. */
    static final double LONE = 0.045;
    static final double MOST = 0.75;

    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    private static double smooth(double t) { return t * t * (3 - 2 * t); }
}
