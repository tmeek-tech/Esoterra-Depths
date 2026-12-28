package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

/**
 * What stands in the water, on the banks and on the floor of the swamps' lands, a column at a time. Beds follow the same
 * continuous fields on both sides of the waterline and across chunk edges, and since 0.46.2 in all four lands (Taran: "make
 * savannas and swamps look more cohesive"): a bed of reeds, a raft of duckweed or a drift of cottongrass runs on over the
 * border from one land into the next. A land only says how much of each it holds, and under a tree the shade decides, so
 * the floor there is the cypress swamp's whichever land the tree stands in.
 */
final class MarshPlants {
    enum Land {
        MARSH(-.04, .62F, .16, .7F, -.3, .19F), CYPRESS(.4, .3F, .02, .8F, -.42, .08F),
        FEN(.04, .6F, .22, .6F, -.3, .16F), SWAMP(.2, .55F, .3, .6F, -.1, .28F);

        /** Reeds stand where the beds' field is over this, duckweed lies where the rafts' is over this and lilies where it is under this; each on this share of the columns there. */
        final double reeds, duckweed, lilies;
        final float reedsKept, duckweedKept, liliesKept;

        Land(double reeds, float reedsKept, double duckweed, float duckweedKept, double lilies, float liliesKept) {
            this.reeds = reeds;
            this.reedsKept = reedsKept;
            this.duckweed = duckweed;
            this.duckweedKept = duckweedKept;
            this.lilies = lilies;
            this.liliesKept = liliesKept;
        }
    }

    enum Site { DEEP, SHALLOWS, BANK, TURF }
    enum Plant { NONE, DUCKWEED, LILY, CATTAILS, SEDGE, TALL_SEDGE, COTTONGRASS, FERN, LARGE_FERN, MOSS, MUSHROOM, ORCHID, GRASS }

    /** How wide the beds of reeds and the rafts are, and the drifts of flowers and moss, in blocks from one to the next, about half of it. */
    private static final double BEDS = 9, DRIFTS = 15;

    private final Perlin bed, species, drift;

    MarshPlants(long seed) {
        bed = LandBlocks.noise(seed, 19);
        species = LandBlocks.noise(seed, 20);
        drift = LandBlocks.noise(seed, 21);
    }

    /** @param shade whether a tree's crown hangs over the column */
    Plant pick(int x, int z, Site site, Land land, boolean shade, float draw) {
        if (shade) land = Land.CYPRESS;
        // (a slice of the solid noise: the flat one is nought along the lines of its lattice, and a bed's edge would run straight there)
        double patch = bed.noise3(x / BEDS, 0, z / BEDS);
        if (site == Site.SHALLOWS || site == Site.DEEP) {
            if (site == Site.SHALLOWS && patch > land.reeds && draw < land.reedsKept) return Plant.CATTAILS;
            // a field of its own gives the open water its islands, some of them round the feet of the cattails
            double raft = drift.noise3(x / BEDS, 0, z / BEDS);
            if (raft > land.duckweed && draw < land.duckweedKept) return Plant.DUCKWEED;
            return raft < land.lilies && draw < land.liliesKept ? Plant.LILY : Plant.NONE;
        }
        if (site == Site.BANK && patch > land.reeds && draw < (land == Land.CYPRESS ? .3F : .52F)) return Plant.CATTAILS;
        double kind = species.noise3(x / DRIFTS, 0, z / DRIFTS);
        return switch (land) {
            case MARSH -> open(site, patch, kind, draw);
            case CYPRESS -> shaded(mud(x, z, site), site, patch, kind, draw);
            case FEN -> misty(site, patch, kind, draw);
            case SWAMP -> bright(site, patch, kind, draw);
        };
    }

    /**
     * The Mistfens (0.44.1): reeds and sedge crowd the edges of the dark pools and close some of them in, and white
     * cottongrass comes out over the wet ground in broad drifts.
     */
    private static Plant misty(Site site, double patch, double kind, float draw) {
        if (patch > .3 && draw < .5F) return Plant.CATTAILS;
        if (kind > .04 && draw < .2 + 1.1 * kind) return Plant.COTTONGRASS;
        if (site == Site.BANK && draw < .5F) return draw < .16F ? Plant.TALL_SEDGE : Plant.SEDGE;
        if (patch < .02 && draw < .46F) return draw < .15F ? Plant.TALL_SEDGE : Plant.SEDGE;
        return draw < .12F ? Plant.FERN : draw < .3F ? Plant.GRASS : draw > .86F ? Plant.MOSS : Plant.NONE;
    }

    /** The open swamp (0.44.1), out in the light: sedge and grass, the fens' cottongrass in smaller drifts, an orchid here and there. */
    private static Plant bright(Site site, double patch, double kind, float draw) {
        if (site == Site.BANK && draw < .46F) return draw < .12F ? Plant.TALL_SEDGE : Plant.SEDGE;
        if (kind > .24 && draw < .1 + .9 * kind) return Plant.COTTONGRASS;
        if (kind < -.4 && draw < .1F) return Plant.ORCHID;
        if (patch > .06 && draw < .5F) return draw < .12F ? Plant.TALL_SEDGE : Plant.SEDGE;
        return draw < .4F ? Plant.GRASS : draw > .93F ? Plant.FERN : draw > .87F ? Plant.MOSS : Plant.NONE;
    }

    /** The Reed Marsh, out in the light too. */
    private static Plant open(Site site, double patch, double kind, float draw) {
        if (site == Site.BANK && draw < .66F) return draw < .12F ? Plant.TALL_SEDGE : Plant.SEDGE;
        if (kind > .16 && draw < .1 + .9 * kind) return Plant.COTTONGRASS;
        if (patch > .06 && draw < .5F) return draw < .12F ? Plant.TALL_SEDGE : Plant.SEDGE;
        return draw < .2F ? Plant.GRASS : draw > .9F ? Plant.MOSS : Plant.NONE;
    }

    /**
     * Under the cypresses (0.43.3) hardly any light reaches the ground: duckweed skins over the still water, ferns stand
     * in brakes, moss creeps over the ground between them with a ring of mushrooms here and there, and there is next to
     * nothing in flower.
     */
    private static Plant shaded(boolean mud, Site site, double patch, double kind, float draw) {
        float full = mud ? .24F : .5F;
        if (patch > .02 && draw < full) return draw < .13F ? Plant.LARGE_FERN : Plant.FERN;
        if (kind > .44 && draw > .9F) return Plant.MUSHROOM;
        if (kind > .06 && draw < full) return Plant.MOSS;
        if (kind < -.4 && draw < .05F) return Plant.ORCHID;
        return draw < .1F ? site == Site.BANK ? Plant.SEDGE : Plant.GRASS : Plant.NONE;
    }

    /** Where the ground under the cypresses is bare black mud: in pools of it, wider toward the water. */
    boolean mud(int x, int z, Site site) {
        return site != Site.DEEP && site != Site.SHALLOWS && drift.noise2(x / 13.0 + 61.5, z / 13.0) > (site == Site.BANK ? .02 : .2);
    }
}
