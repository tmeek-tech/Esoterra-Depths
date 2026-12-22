package com.explorationremix.world.surface.land;

import com.explorationremix.world.surface.land.MarshPlants.Land;
import com.explorationremix.world.surface.land.MarshPlants.Plant;
import com.explorationremix.world.surface.land.MarshPlants.Site;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MarshPlantsTest {
    private static final long SEED = 8675309L;
    private final MarshPlants beds = new MarshPlants(SEED);

    @Test
    void seedHeadsNeedShallowsOrBanksAndFrondsNeedWater() {
        for (Site site : Site.values()) {
            EnumSet<Plant> sample = EnumSet.noneOf(Plant.class);
            for (int x = -64; x < 64; x++) for (int z = -64; z < 64; z++) {
                sample.add(beds.pick(x, z, site, Land.MARSH, .08F));
            }
            boolean floating = site == Site.DEEP || site == Site.SHALLOWS;
            boolean rooted = site == Site.BANK || site == Site.SHALLOWS;
            assertEquals(floating, sample.contains(Plant.DUCKWEED), site.name());
            assertEquals(floating, sample.contains(Plant.LILY), site.name());
            assertEquals(rooted, sample.contains(Plant.CATTAILS), site.name());
            assertEquals(rooted, sample.contains(Plant.REEDS), site.name());
            if (site == Site.DEEP) assertEquals(EnumSet.of(Plant.NONE, Plant.DUCKWEED, Plant.LILY), sample);
        }
    }

    @Test
    void floatingBedsCrossChunkSeamsButLeaveMostWaterOpen() {
        Random r = new Random(SEED);
        int mats = 0, open = 0, both = 0, seam = 0;
        MarshPlants next = new MarshPlants(SEED);
        for (int x = -128; x < 128; x++) for (int z = -128; z < 128; z++) {
            float draw = r.nextFloat();
            Plant plant = beds.pick(x, z, Site.DEEP, Land.MARSH, draw);
            if (plant == Plant.NONE) open++;
            if (plant != Plant.DUCKWEED) continue;
            mats++;
            if ((x & 15) == 15) {
                seam++;
                assertEquals(plant, next.pick(x, z, Site.DEEP, Land.MARSH, draw));
                if (next.pick(x + 1, z, Site.DEEP, Land.MARSH, r.nextFloat()) == plant) both++;
            }
        }
        assertTrue(mats > 65536 / 12);
        assertTrue(open > 65536 * .60);
        assertTrue(seam > 100 && both > seam * .40);
    }

    @Test
    void parentSwampsKeepTheirGroundCoverAndGetFewerShorePlants() {
        Random r = new Random(SEED);
        int parent = 0, cypress = 0, marsh = 0;
        for (int x = 0; x < 128; x++) for (int z = 0; z < 128; z++) {
            float draw = r.nextFloat();
            assertEquals(Plant.NONE, beds.pick(x, z, Site.TURF, Land.PARENT, draw));
            Plant at = beds.pick(x, z, Site.SHALLOWS, Land.PARENT, draw);
            assertTrue(at == Plant.NONE || at == Plant.DUCKWEED || at == Plant.CATTAILS);
            if (at != Plant.NONE) parent++;
            if (beds.pick(x, z, Site.SHALLOWS, Land.CYPRESS, draw) != Plant.NONE) cypress++;
            if (beds.pick(x, z, Site.SHALLOWS, Land.MARSH, draw) != Plant.NONE) marsh++;
        }
        assertTrue(parent > 100 && parent * 2 < cypress && cypress < marsh);
    }
}
