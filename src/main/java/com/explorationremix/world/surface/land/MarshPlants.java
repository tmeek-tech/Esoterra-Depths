package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

/** Beds follow the same continuous fields on both sides of the waterline and across chunk edges. */
final class MarshPlants {
    enum Land { MARSH, CYPRESS }
    enum Site { DEEP, SHALLOWS, BANK, TURF }
    enum Plant { NONE, DUCKWEED, LILY, CATTAILS, SEDGE, FERN, ORCHID, BLUET, GRASS }

    private final Perlin bed, species, drift;

    MarshPlants(long seed) {
        bed = LandBlocks.noise(seed, 19);
        species = LandBlocks.noise(seed, 20);
        drift = LandBlocks.noise(seed, 21);
    }

    Plant pick(int x, int z, Site site, Land land, float draw) {
        boolean marsh = land == Land.MARSH;
        double patch = bed.noise2(x / 9.0, z / 9.0);
        if (site == Site.BANK || site == Site.SHALLOWS) {
            // Keep the clumps full, with longer breaks now that all tall stands have visible seed heads.
            if (patch > (marsh ? .08 : .18) && draw < (marsh ? .54F : .38F)) return Plant.CATTAILS;
        }
        if (site == Site.SHALLOWS || site == Site.DEEP) {
            // An independent field gives open water its own islands, some wrapping the feet of the cattails.
            double raft = drift.noise2(x / 7.0, z / 7.0);
            if (raft > .13 && draw < .72F) return Plant.DUCKWEED;
            if (raft < -.25 && draw < .19F) return Plant.LILY;
            return Plant.NONE;
        }
        if (site == Site.BANK && draw < .66F) return Plant.SEDGE;
        double kind = species.noise2(x / 17.0, z / 17.0);
        if (patch < -.24 && draw < .33F) return kind > 0 ? Plant.ORCHID : Plant.BLUET;
        if (patch > .11 && draw < .48F) return marsh || kind > .02 ? Plant.SEDGE : Plant.FERN;
        return draw < .14F ? Plant.GRASS : Plant.NONE;
    }
}
