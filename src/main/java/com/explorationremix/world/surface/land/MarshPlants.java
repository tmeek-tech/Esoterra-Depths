package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

/** Beds follow the same continuous fields on both sides of the waterline and across chunk edges. */
final class MarshPlants {
    enum Land { MARSH, CYPRESS }
    enum Site { DEEP, SHALLOWS, BANK, TURF }
    enum Plant { NONE, DUCKWEED, LILY, CATTAILS, SEDGE, FERN, LARGE_FERN, MOSS, MUSHROOM, ORCHID, BLUET, GRASS }

    private final Perlin bed, species, drift;

    MarshPlants(long seed) {
        bed = LandBlocks.noise(seed, 19);
        species = LandBlocks.noise(seed, 20);
        drift = LandBlocks.noise(seed, 21);
    }

    Plant pick(int x, int z, Site site, Land land, float draw) {
        return land == Land.MARSH ? open(x, z, site, draw) : shaded(x, z, site, draw);
    }

    /** The Reed Marsh, out in the light. */
    private Plant open(int x, int z, Site site, float draw) {
        double patch = bed.noise2(x / 9.0, z / 9.0);
        // Keep the clumps full, with longer breaks now that all tall stands have visible seed heads.
        if ((site == Site.BANK || site == Site.SHALLOWS) && patch > .08 && draw < .54F) return Plant.CATTAILS;
        if (site == Site.SHALLOWS || site == Site.DEEP) {
            // An independent field gives open water its own islands, some wrapping the feet of the cattails.
            double raft = drift.noise2(x / 7.0, z / 7.0);
            if (raft > .13 && draw < .72F) return Plant.DUCKWEED;
            if (raft < -.25 && draw < .19F) return Plant.LILY;
            return Plant.NONE;
        }
        if (site == Site.BANK && draw < .66F) return Plant.SEDGE;
        if (patch < -.24 && draw < .33F) return species.noise2(x / 17.0, z / 17.0) > 0 ? Plant.ORCHID : Plant.BLUET;
        if (patch > .11 && draw < .48F) return Plant.SEDGE;
        return draw < .14F ? Plant.GRASS : Plant.NONE;
    }

    /**
     * Under the cypresses (0.43.3) hardly any light reaches the ground: duckweed skins over the still water, ferns stand
     * in brakes, moss creeps over the ground between them with a ring of mushrooms here and there, and there is next to
     * nothing in flower.
     */
    private Plant shaded(int x, int z, Site site, float draw) {
        double patch = bed.noise2(x / 9.0, z / 9.0);
        if (site == Site.SHALLOWS || site == Site.DEEP) {
            double raft = drift.noise2(x / 11.0, z / 11.0);
            if (raft > .02 && draw < .8F) return Plant.DUCKWEED;
            if (site == Site.SHALLOWS && patch > .34 && draw < .3F) return Plant.CATTAILS;
            return raft < -.36 && draw < .08F ? Plant.LILY : Plant.NONE;
        }
        if (site == Site.BANK && patch > .36 && draw < .3F) return Plant.CATTAILS;
        double kind = species.noise2(x / 13.0, z / 13.0);
        float full = mud(x, z, site) ? .24F : .5F;
        if (patch > .02 && draw < full) return draw < .13F ? Plant.LARGE_FERN : Plant.FERN;
        if (kind > .38 && draw > .9F) return Plant.MUSHROOM;
        if (kind > .06 && draw < full) return Plant.MOSS;
        if (kind < -.3 && draw < .09F) return Plant.ORCHID;
        return draw < .1F ? site == Site.BANK ? Plant.SEDGE : Plant.GRASS : Plant.NONE;
    }

    /** Where the ground under the cypresses is bare black mud: in pools of it, wider toward the water. */
    boolean mud(int x, int z, Site site) {
        return site != Site.DEEP && site != Site.SHALLOWS && drift.noise2(x / 13.0 + 61.5, z / 13.0) > (site == Site.BANK ? .02 : .2);
    }
}
