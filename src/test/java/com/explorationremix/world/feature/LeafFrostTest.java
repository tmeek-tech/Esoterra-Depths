package com.explorationremix.world.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The surface hoarfrost's stands (0.38.8, Taran: "Have hoarfrost on the surface only generate on leaves and let it be in
 * the same block as snow"): about a third of the snowy forest frosted, in stands tens of blocks across with a rim a tree
 * or two wide, every face frosted inside one, and whether a face is frosted hangs on its place alone, so a tree over a
 * chunk's edge is frosted the same from either chunk. The game's data asks for exactly this: on leaves, nothing else.
 */
class LeafFrostTest {
    private static final Path DATA = Path.of("src/main/resources/data/esoterra_depths/worldgen");

    private static JsonObject config() throws IOException {
        JsonObject f = JsonParser.parseString(Files.readString(DATA.resolve("configured_feature/upper/surface_hoarfrost.json"))).getAsJsonObject();
        assertEquals("esoterra_depths:leaf_frost", f.get("type").getAsString());
        return f.getAsJsonObject("config");
    }

    @Test
    void theSurfaceFrostGrowsOnLeavesAlone() throws IOException {
        JsonObject c = config();
        assertEquals("#minecraft:leaves", c.get("on").getAsString(), "only on leaves");
        assertEquals("#immersive_weathering:icy", c.get("biomes").getAsString());
        JsonObject placed = JsonParser.parseString(Files.readString(DATA.resolve("placed_feature/upper/surface_hoarfrost.json"))).getAsJsonObject();
        assertEquals(0, placed.getAsJsonArray("placement").size(), "once a chunk, over all its columns");
        assertFalse(Files.exists(Path.of("src/main/resources/data/esoterra_depths/tags/blocks/surface_frost_rock.json")), "no rock to grow on");
    }

    @Test
    void aboutAThirdOfTheForestStandsFrosted() throws IOException {
        JsonObject c = config();
        int scale = c.get("scale").getAsInt();
        double threshold = c.get("threshold").getAsDouble(), rim = c.get("rim").getAsDouble();
        for (long seed : new long[]{8675309L, 1L, -42L}) {
            int[] p = LeafFrostFeature.Stands.perm(seed);
            int frosty = 0, full = 0, n = 0;
            for (int x = -2000; x < 2000; x += 7) for (int z = -2000; z < 2000; z += 7) {
                double f = LeafFrostFeature.Stands.frostiness(p, scale, threshold, rim, x, z);
                assertTrue(f >= 0 && f <= 1);
                if (f > 0) frosty++;
                if (f >= 1) full++;
                n++;
            }
            double share = frosty / (double) n;
            assertTrue(share > 0.25 && share < 0.42, "seed " + seed + ": " + share + " of the land in stands");
            assertTrue(full > frosty * 0.5, "seed " + seed + ": most of a stand fully frosted, " + full + " of " + frosty);
            assertTrue(full < frosty * 0.75, "seed " + seed + ": and a rim round it, " + full + " of " + frosty);
        }
    }

    @Test
    void theStandsFadeOutOverATreeOrTwo() throws IOException {
        JsonObject c = config();
        int scale = c.get("scale").getAsInt();
        double threshold = c.get("threshold").getAsDouble(), rim = c.get("rim").getAsDouble();
        int[] p = LeafFrostFeature.Stands.perm(8675309L);
        // walking along lines through the land: from bare to fully frosted takes a few blocks, never one
        int rims = 0;
        double rimBlocks = 0;
        for (int z = -1000; z < 1000; z += 37) {
            int edge = -1;
            for (int x = -1000; x < 1000; x++) {
                double f = LeafFrostFeature.Stands.frostiness(p, scale, threshold, rim, x, z), g = LeafFrostFeature.Stands.frostiness(p, scale, threshold, rim, x + 1, z);
                // (the noise is steepest in a few places, where a stand's rim is a block or two)
                assertTrue(Math.abs(f - g) < 0.7, "no hard edge at " + x + ", " + z + ": " + f + " to " + g);
                if (f == 0 && g > 0) edge = x;
                if (edge >= 0 && g >= 1) {
                    rims++;
                    rimBlocks += x + 1 - edge;
                    edge = -1;
                }
                if (g == 0) edge = -1;
            }
        }
        double mean = rimBlocks / rims;
        assertTrue(rims > 20 && mean >= 4 && mean <= 16, "a rim a tree or two wide: " + mean + " blocks over " + rims + " rims");
    }

    @Test
    void aFaceIsFrostedByItsPlaceAlone() {
        long seed = 8675309L;
        int[] p = LeafFrostFeature.Stands.perm(seed);
        assertSame(p, LeafFrostFeature.Stands.perm(seed), "made once for a world");
        assertFalse(java.util.Arrays.equals(p, LeafFrostFeature.Stands.perm(seed + 1)), "another world, other stands");
        assertArrayEquals(p, LeafFrostFeature.Stands.perm(seed), "the same stands again for the first");
        int frosted = 0, n = 0;
        for (int x = 0; x < 40; x++) for (int y = 60; y < 90; y++) for (int z = 0; z < 40; z++) for (int face = 1; face < 6; face++) {
            boolean a = LeafFrostFeature.Stands.frosted(seed, x, y, z, face, 0.5);
            assertEquals(a, LeafFrostFeature.Stands.frosted(seed, x, y, z, face, 0.5), "the same answer from any chunk");
            assertTrue(LeafFrostFeature.Stands.frosted(seed, x, y, z, face, 1.0), "every face in a stand's heart");
            assertFalse(LeafFrostFeature.Stands.frosted(seed, x, y, z, face, 0.0), "none out of the stands");
            if (a) frosted++;
            n++;
        }
        assertEquals(0.5, frosted / (double) n, 0.02, "halfway up a rim, half the faces");
    }
}
