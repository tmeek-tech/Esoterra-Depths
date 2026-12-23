package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

/**
 * How sand and shingle lie along the water's edge (biome overhaul, Phase 6, 0.45.0), by how far a column is from it. The pack
 * lays its beaches dead level at the sea and drops them straight into fifteen blocks of water. Here the sand runs on under
 * the water and shelves away slowly, so the shallows are light; dunes stand behind the Dune Shores, gapped by the wind;
 * and the Shingle Beaches climb in steep banks, one storm's over the last.
 *
 * <p>Distances are blocks inland, under 0 out in the water; heights are blocks over the ground as it lies.
 */
final class ShoreSand {
    /** The highest any of it is raised. */
    static final int MOST = 9;

    private final Perlin wander, ridges, small;

    ShoreSand(long seed) {
        wander = LandBlocks.noise(seed, 53);
        ridges = LandBlocks.noise(seed, 54);
        small = LandBlocks.noise(seed, 55);
    }

    /** The shoreline as the sand follows it: no bank or dune keeps exactly to the water's edge. */
    private double along(double x, double z, double inland, double by) {
        return inland + by * wander.noise3(x / 38.0, 0, z / 38.0) + 0.35 * by * wander.noise3(x / 13.0 + 50, 0, z / 13.0);
    }

    double dunes(double x, double z, double inland) {
        double d = along(x, z, inland, 6);
        double in = DuneField.smooth((d - 7) / 7);
        if (in <= 0) return 0;
        // the foremost dune follows the shore; those behind it lie every way
        double fore = Math.exp(-(d - 16) * (d - 16) / 42.0) * (3.2 + 2.6 * ridges.noise3(x / 33.0 + 80, 0, z / 33.0));
        double back = DuneField.smooth((d - 18) / 10) * Math.pow(Math.max(0, 1 - 2.4 * Math.abs(ridges.noise3(x / 27.0, 0, z / 27.0))), 1.4) * 5.2;
        double hump = 1.1 * small.noise3(x / 9.0, 0, z / 9.0);
        // gaps blown through them, down to the level of the beach
        double gap = DuneField.smooth((ridges.noise3(x / 23.0 + 300, 0, z / 23.0) + 0.42) / 0.24);
        return Math.max(0, in * (0.7 + fore + back + hump) * gap);
    }

    /** Three banks, each thrown up by a greater storm than the last and swinging in and out along the shore; the hollows between them stay low. */
    double shingle(double x, double z, double inland) {
        double d = along(x, z, inland, 4);
        double swell = ridges.noise3(x / 34.0 + 150, 0, z / 34.0), far = ridges.noise3(x / 47.0 + 420, 0, z / 47.0), cusp = 0.6 * small.noise3(x / 8.0 + 30, 0, z / 8.0);
        double h = bank(d, 8.5 + 3 * swell, 4.5, 8) * (2.9 + 2 * swell);
        h = Math.max(h, bank(d, 23 - 5 * swell, 6, 10) * (4.4 + 2.6 * far));
        h = Math.max(h, bank(d, 39 + 4 * far, 7, 16) * (3.2 - 2.4 * swell));
        return h <= 0 ? 0 : Math.max(0, h + cusp);
    }

    /** One bank: steep toward the sea, long away from it. */
    private static double bank(double d, double at, double up, double down) {
        return DuneField.smooth(d < at ? 1 - (at - d) / up : 1 - (d - at) / down);
    }

    /** A plain beach: level, with a low step the last high tide left. */
    double berm(double x, double z, double inland) {
        double d = along(x, z, inland, 5);
        return DuneField.smooth((d - 8) / 5) * Math.max(0, 0.75 + 0.9 * small.noise3(x / 21.0 + 200, 0, z / 21.0));
    }

    /** How deep the bed lies under the sea's level this far out from sand, or from shingle, which shelves faster. */
    double shelf(double x, double z, double out, boolean shingle) {
        double d = Math.max(0, out + 3 * wander.noise3(x / 27.0 + 400, 0, z / 27.0));
        return 1.6 + (shingle ? 0.55 : 0.1) * d + 0.007 * d * d + 0.9 * small.noise3(x / 12.0 + 90, 0, z / 12.0);
    }
}
