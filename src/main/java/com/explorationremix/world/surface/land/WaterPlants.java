package com.explorationremix.world.surface.land;

import com.explorationremix.world.surface.land.SeaFloor.Sea;
import com.explorationremix.world.terrain.Perlin;

/**
 * What grows in the rivers and the seas (biome overhaul, Phase 6, 0.45.1), each in stands of its own with open bed between
 * them: kelp in forests over the reefs of mild and cold seas, sea grass in meadows on the sand, coral gardens in warm ones,
 * and on the Reed Banks cattails out in the shallows with sedge along the bank and mats of reed in the still bends.
 */
final class WaterPlants {
    enum Plant { NONE, KELP, SEAGRASS, TALL_SEAGRASS, CORAL, FAN, PICKLES, CATTAILS, SEDGE, TALL_SEDGE, REED_MAT, DUCKWEED, LILY, BEACH_GRASS, TALL_BEACH_GRASS }

    private final Perlin drift, kind;

    WaterPlants(long seed) {
        drift = LandBlocks.noise(seed, 64);
        kind = LandBlocks.noise(seed, 65);
    }

    private double drift(double x, double z, double size, double at) {
        return drift.noise3(x / size + at, 0.5, z / size) + 0.3 * drift.noise3(x / (size / 4) + at, 0.5, z / (size / 4));
    }

    /**
     * On a sea's bed.
     *
     * @param deep  how many blocks of water stand over it
     * @param reef  how much of a reef is here ({@link SeaFloor#reef})
     * @param coral whether the bed's top is living coral
     * @param loose whether it is loose ground
     * @param u     this column's own chance, 0 to 1
     */
    Plant sea(Sea sea, int x, int z, int deep, double reef, boolean coral, boolean loose, double u) {
        if (deep < 2) return Plant.NONE;
        if (coral) return u < 0.3 ? Plant.CORAL : u < 0.46 ? Plant.FAN : u < 0.51 ? Plant.PICKLES : Plant.NONE;
        if (!sea.coral() && deep >= 6 && deep <= 52) {
            // the forests stand over the reefs and reach out from them, more of them in the cold
            double d = drift(x, z, 41, 0) + 0.3 * reef - (sea == Sea.COLD ? 0.06 : sea == Sea.MILD ? 0.13 : 0.34);
            if (d > 0) return u < Math.min(0.21, 0.05 + 0.5 * d) ? Plant.KELP : Plant.NONE;
        }
        if (!loose || sea == Sea.FROZEN || deep > 46) return Plant.NONE;
        double d = drift(x, z, sea == Sea.WARM ? 34 : 27, 200) - (sea == Sea.COLD ? 0.22 : 0.05) - 0.4 * reef;
        if (d <= 0 || u > Math.min(0.62, 0.16 + 1.1 * d)) return Plant.NONE;
        return deep >= 4 && u < 0.2 * Math.min(1, 3 * d) ? Plant.TALL_SEAGRASS : Plant.SEAGRASS;
    }

    /** On an atoll's islets: grass on the sand that stands clear of the waves, thickest on its crown. */
    Plant islet(int x, int z, int over, double u) {
        if (over < 2) return Plant.NONE;
        double d = drift(x, z, 15, 800) + 0.09 * (over - 2) - 0.02;
        if (d <= 0 || u > Math.min(0.6, 0.12 + 1.2 * d)) return Plant.NONE;
        return u < 0.12 ? Plant.TALL_BEACH_GRASS : Plant.BEACH_GRASS;
    }

    /** How high kelp grows, by the water over its foot: near the surface in the shallows, half as high in the deep. */
    static int kelp(int deep, double u) {
        int most = Math.min(deep - 2, 24);
        return Math.max(2, (int) Math.round(most * (0.45 + 0.55 * u)));
    }

    /**
     * Along a river that is no Reed Bank: grass in the stream here and there.
     */
    Plant stream(int x, int z, int deep, boolean loose, double u) {
        if (deep < 2 || !loose) return Plant.NONE;
        double d = drift(x, z, 17, 400) - 0.1;
        if (d <= 0 || u > Math.min(0.55, 0.15 + 1.2 * d)) return Plant.NONE;
        return deep >= 4 && u < 0.12 ? Plant.TALL_SEAGRASS : Plant.SEAGRASS;
    }

    /**
     * Along the rivers of the hot lands (0.46.0), in small stands with open bank between them: cattails in the shallows and sedge
     * by a savanna's river, a few cattails and beach grass in a desert's sand, lilies in a jungle's slack water. Nothing by the
     * badlands' own.
     *
     * @param shallow in water one block deep
     * @param out     how far out in the water, under 0 on the bank
     */
    Plant bank(WaterGroundFeature.Stream kind, int x, int z, boolean water, boolean shallow, double out, double u) {
        double stand = drift(x, z, 12, 1000);
        return switch (kind) {
            case SAVANNA -> water ? shallow && stand > 0.12 && u < 0.6 ? Plant.CATTAILS : Plant.NONE
                    : out < -6 || stand < -0.02 ? Plant.NONE : u < 0.12 ? Plant.TALL_SEDGE : u < 0.42 ? Plant.SEDGE : Plant.NONE;
            case SAND -> water ? shallow && stand > 0.26 && u < 0.6 ? Plant.CATTAILS : Plant.NONE
                    : out < -9 || stand < 0.12 ? Plant.NONE : u < 0.05 ? Plant.TALL_BEACH_GRASS : u < 0.3 ? Plant.BEACH_GRASS : Plant.NONE;
            case JUNGLE -> water && out < 12 && stand < -0.24 && u < 0.3 ? Plant.LILY : Plant.NONE;
            case RIVER, ICY, REEDS, RED -> Plant.NONE;
        };
    }

    /** On the Reed Banks: in water one block deep ({@code shallow}), out over deeper water, or on the bank ({@code water} false). */
    Plant reeds(int x, int z, boolean water, boolean shallow, double out, double u) {
        double stand = drift(x, z, 13, 600);
        if (!water) {
            if (out < -7) return Plant.NONE;
            if (stand > 0.05 && out > -3.5) return u < 0.42 ? Plant.CATTAILS : u < 0.6 ? Plant.TALL_SEDGE : Plant.NONE;
            return u < 0.36 + 0.04 * out ? u < 0.13 ? Plant.TALL_SEDGE : Plant.SEDGE : Plant.NONE;
        }
        // lanes of open water run through the reeds, which stand close together or not at all
        double lane = Math.abs(kind.noise3(x / 16.0, 0.5, z / 16.0));
        if (shallow) {
            double thick = lane < 0.05 ? 0 : 0.84 * DuneField.smooth((stand + 0.2) / 0.3);
            return u < thick ? Plant.CATTAILS : u > 0.985 ? Plant.LILY : u > 0.93 && stand < 0 ? Plant.DUCKWEED : Plant.NONE;
        }
        if (out > 22) return Plant.NONE;
        // on the still water before them mats of reed, small and torn, with duckweed drifting round them
        double raft = kind.noise3(x / 7.0 + 90, 0.5, z / 7.0) + 0.45 * kind.noise3(x / 2.6 + 90, 0.5, z / 2.6);
        if (raft > 0.46) return u < 0.9 ? Plant.REED_MAT : Plant.DUCKWEED;
        if (raft > 0.2) return u < 0.5 ? Plant.DUCKWEED : Plant.NONE;
        return raft < -0.33 && u < 0.24 ? Plant.LILY : Plant.NONE;
    }
}
