package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

/** Beds follow the same continuous fields on both sides of the waterline and across chunk edges. */
final class MarshPlants {
    enum Land { MARSH, CYPRESS, PARENT }
    enum Site { DEEP, SHALLOWS, BANK, TURF }
    enum Plant { NONE, DUCKWEED, LILY, CATTAILS, REEDS, SEDGE, FERN, ORCHID, BLUET, GRASS }

    private final Perlin bed, species, drift;

    MarshPlants(long seed) {
        bed = LandBlocks.noise(seed, 19);
        species = LandBlocks.noise(seed, 20);
        drift = LandBlocks.noise(seed, 21);
    }

    Plant pick(int x, int z, Site site, Land land, float draw) {
        boolean parent = land == Land.PARENT, marsh = land == Land.MARSH;
        // The parent swamps keep their own ground cover, with occasional fronds and cattails at the water.
        if (parent && site == Site.TURF) return Plant.NONE;
        double patch = bed.noise2(x / 9.0, z / 9.0);
        double kind = species.noise2(x / 17.0, z / 17.0);
        if (site == Site.BANK || site == Site.SHALLOWS) {
            if (parent) {
                if (patch > .21 && kind > -.06 && draw < .33F) return Plant.CATTAILS;
            } else if (patch > (marsh ? -.02 : .10) && draw < (marsh ? .59F : .42F)) {
                return kind > (marsh ? .08 : -.02) ? Plant.CATTAILS : Plant.REEDS;
            }
        }
        if (site == Site.SHALLOWS || site == Site.DEEP) {
            // An independent field gives open water its own islands, some wrapping the feet of the reeds.
            double raft = drift.noise2(x / 7.0, z / 7.0);
            if (raft > (parent ? .25 : .13) && draw < .72F) return Plant.DUCKWEED;
            if (!parent && raft < -.25 && draw < .19F) return Plant.LILY;
            return Plant.NONE;
        }
        if (parent) return Plant.NONE;
        if (site == Site.BANK && draw < .66F) return Plant.SEDGE;
        if (patch < -.24 && draw < .33F) return kind > 0 ? Plant.ORCHID : Plant.BLUET;
        if (patch > .11 && draw < .48F) return marsh || kind > .02 ? Plant.SEDGE : Plant.FERN;
        return draw < .14F ? Plant.GRASS : Plant.NONE;
    }
}
