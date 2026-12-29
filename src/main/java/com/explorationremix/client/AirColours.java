package com.explorationremix.client;

/**
 * How softly the colours of the caves' air and light change on the way from one place to the next ({@link CaveAtmosphere};
 * Taran, 2026-12-28: "I think the camera color shifts are way too noticeable when you move between different locations").
 * Until 0.48.3 the colours were read within 4 to 6 blocks of the camera and followed in a third of a second, and the fog's
 * brightness followed the light in the camera's own block, so it flared by every glowing plant. Now they are read from so
 * far round that the next place's come in over some thirty blocks of way, and follow slowly.
 */
final class AirColours {
    private AirColours() {}

    /** How long (seconds) the colours of the air and the light, and the fog as such, take to come two thirds of the way. */
    static final float COLOUR_TIME = 2.5F, FOG_TIME = 0.8F;
    /** A camera this far (blocks) from where it was a frame ago has been moved there, and sees the new place as it is at once. */
    static final double JUMP = 32;
    /** Where the colours are read round the camera (blocks), and how much each place counts, all together 1. */
    static final int[][] ROUND = new int[75][];
    static final float[] COUNTS = new float[75];

    static {
        float all = 0;
        int n = 0;
        for (int dx = -18; dx <= 18; dx += 9) for (int dy = -8; dy <= 8; dy += 8) for (int dz = -18; dz <= 18; dz += 9) {
            ROUND[n] = new int[]{dx, dy, dz};
            all += COUNTS[n++] = (float) Math.exp(-(dx * dx + dz * dz) / 200.0 - dy * dy / 72.0);
        }
        for (int i = 0; i < n; i++) COUNTS[i] /= all;
    }

    /** The share of the way to its target that a value goes in {@code seconds}, for one that takes {@code time} to come two thirds of it. */
    static float share(double seconds, float time) { return (float) (1 - Math.exp(-seconds / time)); }
}
