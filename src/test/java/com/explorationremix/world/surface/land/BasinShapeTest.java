package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class BasinShapeTest {
    @Test
    void everyWetCellFitsItsBanksInsideTheWritableRegion() {
        Random random = new Random(8374);
        Perlin n = new Perlin(48);
        for (int k = 0; k < 300; k++) {
            int radius = 3 + k % 8;
            BasinShape b = new BasinShape(radius, 0.65 + random.nextDouble() * 0.32, random.nextDouble() * Math.PI,
                    random.nextDouble() * 6.28, n, random.nextInt(5000) - 2500, random.nextInt(5000) - 2500);
            assertTrue(b.distance(0, 0) < 0);
            int area = 0;
            for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) {
                double d = b.distance(x, z);
                if (d >= 0) continue;
                area++;
                assertTrue(Math.max(Math.abs(x), Math.abs(z)) + 1 <= BasinShape.REACH);
                assertTrue(b.depth(d, 4) >= 1 && b.depth(d, 4) <= 4);
                assertTrue(b.depth(d, 2) <= 2);
                assertTrue(b.depth(d - 1, 4) >= b.depth(d, 4));
            }
            assertTrue(area >= radius * radius);
        }
    }

    @Test
    void windExposesTundraButNeverStripsSummitsBare() {
        for (int i = -100; i <= 100; i++) {
            double wind = i / 40.0;
            int snow = ColdGroundFeature.Land.SNOW.layers(wind);
            assertTrue(snow > 0 && snow <= 6);
        }
        assertEquals(0, ColdGroundFeature.Land.TUNDRA.layers(-0.4));
        assertTrue(ColdGroundFeature.Land.TUNDRA.layers(0.5) >= 3);
    }
}
