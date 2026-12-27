package com.explorationremix.world.surface.land;

import com.explorationremix.world.surface.land.CoastGroundFeature.Land;
import com.explorationremix.world.terrain.Perlin;

/**
 * What grows low along the coasts, chosen a column at a time (biome overhaul, Phase 6, 0.45.0). Everything comes in drifts
 * with open ground between, each by a field of its own: beach grass holds the dunes' crests and thins to nothing toward the
 * water, thrift cushions gather along the cliffs' edges, heather and flowers in stands farther in. The chalk's downs carry
 * one colour of flower at a time.
 */
final class CoastPlants {
    enum Plant { NONE, BEACH_GRASS, TALL_BEACH_GRASS, THRIFT, GRASS, HEATHER, POPPY, CORNFLOWER, DAISY, FERN, LARGE_FERN, TALL_GRASS, DEAD_BUSH }

    enum Soil { SAND, SHINGLE, TURF, ROCK }

    private final Perlin drift, kind;

    CoastPlants(long seed) {
        drift = LandBlocks.noise(seed, 57);
        kind = LandBlocks.noise(seed, 58);
    }

    /** A drift's field, a few blocks' raggedness on its edges: over 0 on half the ground. */
    private double drift(double x, double z, double size, double at) {
        return drift.noise3(x / size + at, 0, z / size) + 0.3 * drift.noise3(x / 4.5 + at, 0, z / 4.5);
    }

    /**
     * @param inland how far from the water, in blocks
     * @param over   how high the plant would stand over the sea
     * @param high   the share of high ground round it ({@link CoastChunk#high}): a half on a cliff's edge
     * @param u      this column's own chance, 0 to 1
     */
    Plant pick(Land land, Soil soil, int x, int z, double inland, int over, double high, double u) {
        return switch (land) {
            case BEACH, SNOWY -> beach(soil, x, z, inland, u, land == Land.SNOWY ? 0.55 : 1);
            case DUNES -> dunes(soil, x, z, inland, over, u);
            case SHINGLE -> shingle(soil, x, z, inland, u);
            case SHORE, STACKS -> cliffs(soil, x, z, over, high, u);
            case CHALK -> downs(soil, x, z, over, high, u);
            case SNOW_CLIFFS -> soil == Soil.TURF && over >= 4 && u < 0.07 ? Plant.GRASS : Plant.NONE;
            case RED_CLIFFS -> soil == Soil.SAND && over >= 4 && u < 0.35 * (drift(x, z, 15, 300) - 0.22) ? Plant.DEAD_BUSH : Plant.NONE;
            case SUN_CLIFFS -> dry(soil, x, z, over, u);
            case FERN_CLIFFS -> ferns(soil, x, z, over, u);
        };
    }

    /** Tufts of dry grass on a sandstone cliff's turf, beach grass caught in its sand. */
    private Plant dry(Soil soil, int x, int z, int over, double u) {
        if (over < 4) return Plant.NONE;
        double d = drift(x, z, 14, 0);
        if (soil == Soil.TURF) return u < Math.max(0.12, 0.42 + 0.9 * d) ? u < 0.09 ? Plant.TALL_GRASS : Plant.GRASS : Plant.NONE;
        if (soil != Soil.SAND || d < 0.12) return Plant.NONE;
        return u < 0.03 ? Plant.DEAD_BUSH : u < Math.min(0.4, 1.4 * (d - 0.1)) ? Plant.BEACH_GRASS : Plant.NONE;
    }

    /** Ferns over all of a mossy cliff's top, the big ones together. */
    private Plant ferns(Soil soil, int x, int z, int over, double u) {
        if (soil != Soil.TURF || over < 3) return Plant.NONE;
        double d = drift(x, z, 12, 0), much = Math.max(0.2, 0.5 + 0.9 * d);
        if (u > much) return Plant.NONE;
        return d > 0.1 && u < 0.3 * much ? Plant.LARGE_FERN : u < 0.72 * much ? Plant.FERN : Plant.GRASS;
    }

    private Plant beach(Soil soil, int x, int z, double inland, double u, double much) {
        if (soil == Soil.TURF) return u < 0.2 * much ? Plant.GRASS : Plant.NONE;
        if (soil == Soil.ROCK || inland < 7) return Plant.NONE;
        double d = drift(x, z, 19, 0) + Math.min(0.12, 0.012 * (inland - 8)) - 0.2;
        if (d <= 0 || u > much * Math.min(0.55, 0.12 + 2.2 * d)) return Plant.NONE;
        return d > 0.2 && u < 0.12 ? Plant.TALL_BEACH_GRASS : Plant.BEACH_GRASS;
    }

    private Plant dunes(Soil soil, int x, int z, double inland, int over, double u) {
        if (soil == Soil.TURF) return u < 0.22 ? Plant.GRASS : u < 0.3 ? Plant.BEACH_GRASS : Plant.NONE;
        if (soil == Soil.ROCK || inland < 8) return Plant.NONE;
        double d = drift(x, z, 15, 0);
        // the sand that stands up is what the grass has caught; the wind keeps the gaps between bare
        double much = over <= 1 ? 0.5 * (d - 0.26) : over == 2 ? 0.2 + 0.9 * d : 0.42 + 0.08 * Math.min(4, over - 3) + 0.8 * d;
        if (u > Math.min(0.85, much)) return Plant.NONE;
        return over >= 4 && u < 0.32 * much ? Plant.TALL_BEACH_GRASS : Plant.BEACH_GRASS;
    }

    private Plant shingle(Soil soil, int x, int z, double inland, double u) {
        if (soil == Soil.TURF) return u < 0.2 ? Plant.GRASS : Plant.NONE;
        if (soil == Soil.ROCK || inland < 11) return Plant.NONE;
        double grass = drift(x, z, 16, 0) - 0.24, thrift = drift(x, z, 13, 60) - 0.3;
        if (thrift > 0) return u < Math.min(0.4, 0.1 + 2 * thrift) ? Plant.THRIFT : Plant.NONE;
        return grass > 0 && u < Math.min(0.34, 0.08 + 1.6 * grass) ? Plant.BEACH_GRASS : Plant.NONE;
    }

    private Plant cliffs(Soil soil, int x, int z, int over, double high, double u) {
        if (over < 4) return Plant.NONE;
        double thrift = drift(x, z, 10, 60);
        if (soil != Soil.TURF) return thrift > 0.12 && u < 0.11 ? Plant.THRIFT : Plant.NONE;
        // cushions of thrift along the edge, where nothing taller stands the wind
        if (high < 0.86 && thrift > -0.04) return u < Math.min(0.5, 0.2 + 1.2 * thrift) ? Plant.THRIFT : Plant.NONE;
        double heather = kind.noise3(x / 27.0, 0, z / 27.0) + 0.3 * drift.noise3(x / 5.0, 0, z / 5.0) - 0.16;
        if (high > 0.72 && heather > 0) return u < Math.min(0.85, 0.12 + 2.6 * heather) ? Plant.HEATHER : u > 0.93 ? Plant.GRASS : Plant.NONE;
        return u < Math.max(0.06, 0.3 + 0.9 * drift(x, z, 14, 0)) ? Plant.GRASS : Plant.NONE;
    }

    private Plant downs(Soil soil, int x, int z, int over, double high, double u) {
        if (soil != Soil.TURF || over < 3) return Plant.NONE;
        double thrift = drift(x, z, 9, 60);
        if (high < 0.72 && thrift > 0.05) return u < 0.35 ? Plant.THRIFT : Plant.NONE;
        double stand = drift(x, z, 13, 200) - 0.17;
        if (stand > 0 && u < Math.min(0.42, 0.1 + 1.6 * stand)) {
            double k = kind.noise3(x / 46.0 + 70, 0, z / 46.0);
            return k < -0.09 ? Plant.POPPY : k < 0.1 ? Plant.DAISY : Plant.CORNFLOWER;
        }
        return u < Math.max(0.1, 0.34 + 0.8 * drift(x, z, 17, 0)) ? Plant.GRASS : Plant.NONE;
    }
}
