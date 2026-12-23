package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The caves under jungles (0.44.2): the Lush Fern Rift and the Lush Root Cavern hold veridium in their walls and moss over
 * their ledges (Palette.lushRift, lushIvory), and lie under the whole of a jungle, the rivers and glades in it too
 * (UpperShapes.underJungle).
 */
class LushCavesTest {
    private static final Terrain T = new Terrain(TerrainSettings.defaults(), -64, 8675309L);

    /** Flat ground at y 70 under jungle west of x 0 and oak woods east of it, a river 16 wide through each. */
    private static final Overhead WOODS = (x, z) -> Math.floorMod(z, 200) < 16 ? new Overhead.Surface(60, RootKind.NONE, true, false)
            : new Overhead.Surface(70, x < 0 ? RootKind.JUNGLE : RootKind.OAK, false, true);

    private static double share(Map<Rock, Integer> seen, Rock... rocks) {
        int all = 0, some = 0;
        for (int n : seen.values()) all += n;
        for (Rock r : rocks) some += seen.getOrDefault(r, 0);
        return some / (double) all;
    }

    @Test
    void theRiftIsMossyAndItsWallsAreVeridium() {
        Palette p = T.palette;
        Random random = new Random(11);
        for (int band = 0; band < 3; band++) {
            Map<Rock, Integer> ledges = new EnumMap<>(Rock.class), walls = new EnumMap<>(Rock.class);
            for (int k = 0; k < 40000; k++) {
                int x = random.nextInt(4000) - 2000, z = random.nextInt(4000) - 2000, y = T.shape.packFloor + 3 + random.nextInt(52);
                if (p.riftBand(band, x, y, z) < 1) continue;
                Rock top = p.lushRift(x, y, z, 1, 9, false);
                ledges.merge(top, 1, Integer::sum);
                walls.merge(p.lushRift(x, y, z, 9, 9, false), 1, Integer::sum);
                // moss is never one block thin over a ledge
                if (top == Rock.MOSS) assertEquals(Rock.MOSS, p.lushRift(x, y - 1, z, 2, 9, false), "thin moss at " + x + " " + y + " " + z);
            }
            System.out.printf("band %d: ledges %s, walls %s%n", band, ledges, walls);
            boolean deep = band == Palette.RIFT_BLUE;
            double moss = share(ledges, Rock.MOSS), veridium = share(walls, Rock.VERIDIUM), asurine = share(walls, Rock.ASURINE);
            assertTrue(deep ? moss > 0.45 && moss < 0.8 : moss > 0.85, "moss over the ledges of band " + band + ": " + moss);
            assertTrue(deep ? veridium < 0.05 && asurine > 0.4 : veridium > 0.35 && veridium < 0.75 && asurine == 0,
                    "band " + band + " veridium " + veridium + ", asurine " + asurine);
            assertTrue(share(walls, deep ? Rock.ASURINE_CHALCOPYRITE : Rock.VERIDIUM_CHALCOPYRITE) > 0, "copper in the stone of band " + band);
        }
    }

    @Test
    void theHallsKeepTheirCreamStoneAndWhiteLips() {
        Palette p = T.palette;
        Random random = new Random(12);
        Map<Rock, Integer> treads = new EnumMap<>(Rock.class), walls = new EnumMap<>(Rock.class);
        for (int k = 0; k < 40000; k++) {
            int x = random.nextInt(4000) - 2000, z = random.nextInt(4000) - 2000, y = random.nextInt(40), lake = y - random.nextInt(24);
            assertEquals(Rock.CALCITE, p.lushIvory(x, y, z, 1, 9, false, lake, true), "a terrace's lip is white");
            treads.merge(p.lushIvory(x, y, z, 1, 9, false, lake, false), 1, Integer::sum);
            Rock wall = p.lushIvory(x, y, z, 9, 9, false, lake, false), usual = p.ivory(x, y, z, 9, 9, false, lake);
            walls.merge(wall, 1, Integer::sum);
            assertTrue(wall == usual || wall == Rock.VERIDIUM, "the layers lie where they lie elsewhere: " + usual + " and " + wall);
            assertFalse(wall == Rock.STONE, "no grey feet");
        }
        System.out.printf("treads %s, walls %s%n", treads, walls);
        double moss = share(treads, Rock.MOSS), veridium = share(walls, Rock.VERIDIUM), cream = share(walls, Rock.LIMESTONE, Rock.LIMESTONE_HEMATITE);
        assertTrue(moss > 0.6 && moss < 0.85, "moss over the treads: " + moss);
        assertTrue(veridium > 0.25 && veridium < 0.5 && cream > 0.4, "veridium " + veridium + " in cream " + cream);
    }

    @Test
    void theyLieUnderTheWholeJungle() {
        UpperShapes s = new UpperShapes(8675309L, -64, WOODS);
        for (int z = -400; z < 400; z += 7) {
            for (int x = -400; x < -40; x += 9) assertTrue(s.underJungle(x, z), "a jungle's river cuts them at " + x + " " + z);
            for (int x = 40; x < 400; x += 9) assertFalse(s.underJungle(x, z), "under oak woods at " + x + " " + z);
        }
    }

    /** Whatever hangs here asks for the cave's own rock or moss over it, and the halls' glowing caps are neither. */
    @Test
    void nothingHangsFromTheJellyfishCaps() throws IOException {
        Path data = Path.of("src/main/resources/data/esoterra_depths");
        assertFalse(Files.readString(data.resolve("tags/blocks/cave_rock.json")).contains("jellyfish"), "the caps count as rock");
        for (String plant : List.of("configured_feature/lush_fern_rift/vines", "configured_feature/lush_fern_rift/weeping_ivy",
                "configured_feature/lush_root_cavern/vines", "configured_feature/lush_root_cavern/weeping_ivy",
                "placed_feature/lush_caves/spore_blossoms"))
            assertTrue(Files.readString(data.resolve("worldgen/" + plant + ".json")).contains("\"esoterra_depths:cave_rock\""),
                    plant + " may hang from anything");
    }
}
