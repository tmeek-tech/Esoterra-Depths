package com.explorationremix.world.surface.land;

import com.explorationremix.world.surface.land.MarshPlants.Land;
import com.explorationremix.world.surface.land.MarshPlants.Plant;
import com.explorationremix.world.surface.land.MarshPlants.Site;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
                sample.add(beds.pick(x, z, site, Land.MARSH, false, .08F));
            }
            boolean floating = site == Site.DEEP || site == Site.SHALLOWS;
            boolean rooted = site == Site.BANK || site == Site.SHALLOWS;
            assertEquals(floating, sample.contains(Plant.DUCKWEED), site.name());
            assertEquals(floating, sample.contains(Plant.LILY), site.name());
            assertEquals(rooted, sample.contains(Plant.CATTAILS), site.name());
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
            Plant plant = beds.pick(x, z, Site.DEEP, Land.MARSH, false, draw);
            if (plant == Plant.NONE) open++;
            if (plant != Plant.DUCKWEED) continue;
            mats++;
            if ((x & 15) == 15) {
                seam++;
                assertEquals(plant, next.pick(x, z, Site.DEEP, Land.MARSH, false, draw));
                if (next.pick(x + 1, z, Site.DEEP, Land.MARSH, false, r.nextFloat()) == plant) both++;
            }
        }
        assertTrue(mats > 65536 / 12);
        assertTrue(open > 65536 * .60);
        assertTrue(seam > 100 && both > seam * .40);
    }

    @Test
    void reedMarshHasMoreShorePlantsThanCypress() {
        Random r = new Random(SEED);
        int cypress = 0, marsh = 0;
        for (int x = 0; x < 128; x++) for (int z = 0; z < 128; z++) {
            float draw = r.nextFloat();
            if (beds.pick(x, z, Site.SHALLOWS, Land.CYPRESS, true, draw) == Plant.CATTAILS) cypress++;
            if (beds.pick(x, z, Site.SHALLOWS, Land.MARSH, false, draw) == Plant.CATTAILS) marsh++;
        }
        assertTrue(cypress > 0 && cypress < marsh / 3, cypress + " against " + marsh);
    }

    /** Hardly any light comes down through the cypresses, so ferns and moss take the ground and duckweed the water. */
    @Test
    void theCypressFloorIsFernsAndMossWithHardlyAFlower() {
        Random r = new Random(SEED);
        int[] land = new int[Plant.values().length], water = new int[Plant.values().length];
        for (int x = 0; x < 256; x++) for (int z = 0; z < 256; z++) {
            land[beds.pick(x, z, Site.TURF, Land.CYPRESS, true, r.nextFloat()).ordinal()]++;
            water[beds.pick(x, z, Site.DEEP, Land.CYPRESS, true, r.nextFloat()).ordinal()]++;
        }
        double all = 256 * 256;
        assertTrue((land[Plant.FERN.ordinal()] + land[Plant.LARGE_FERN.ordinal()]) / all > .15);
        assertTrue(land[Plant.LARGE_FERN.ordinal()] > 0);
        assertTrue(land[Plant.MOSS.ordinal()] / all > .08);
        assertTrue((land[Plant.ORCHID.ordinal()] + land[Plant.COTTONGRASS.ordinal()]) / all < .02);
        double mushrooms = land[Plant.MUSHROOM.ordinal()] / all;
        assertTrue(mushrooms > .001 && mushrooms < .015, "mushrooms on " + mushrooms + " of the floor");
        assertTrue(water[Plant.DUCKWEED.ordinal()] / all > .25);
        for (Plant plant : Plant.values()) if (plant != Plant.NONE && plant != Plant.DUCKWEED && plant != Plant.LILY) assertEquals(0, water[plant.ordinal()], plant.name());
    }

    /** Taran, 27 Dec 2026: "make savannas and swamps look more cohesive": a bed that reaches the border goes on in the next land. */
    @Test
    void bedsRunOnFromOneSwampIntoTheNext() {
        for (Plant plant : new Plant[]{Plant.DUCKWEED, Plant.LILY, Plant.CATTAILS}) {
            for (Land from : Land.values()) for (Land to : Land.values()) {
                int here = 0, both = 0, there = 0;
                for (int x = 0; x < 200; x++) for (int z = 0; z < 200; z++) {
                    Plant a = beds.pick(x, z, Site.SHALLOWS, from, false, .01F), b = beds.pick(x, z, Site.SHALLOWS, to, false, .01F);
                    // (reeds may stand in a raft's place)
                    if (plant != Plant.CATTAILS && (a == Plant.CATTAILS || b == Plant.CATTAILS)) continue;
                    if (a == plant) here++;
                    if (b == plant) there++;
                    if (a == plant && b == plant) both++;
                }
                // whichever land has fewer of them has them where the other's are
                assertTrue(here > 400 && both == Math.min(here, there), plant + " from " + from + " to " + to + ": " + both + " of " + here + " and " + there);
            }
        }
    }

    @Test
    void underATreeTheFloorIsTheSameInEverySwamp() {
        for (Land land : Land.values())
            for (Site site : Site.values()) for (int x = 0; x < 64; x++) for (int z = 0; z < 64; z++)
                assertEquals(beds.pick(x, z, site, Land.CYPRESS, true, .2F), beds.pick(x, z, site, land, true, .2F));
    }

    @Test
    void bothHeightsUseTheSameFiveCattailLooksFromFootToTip() throws IOException {
        Path assets = Path.of("src/main/resources/assets/esoterra_depths");
        String json = Files.readString(assets.resolve("blockstates/cattails.json"));
        var variants = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("variants");
        // SilverCattailsBlock seeds every part from the foot, so variant order must also match.
        for (String part : new String[]{"short_bottom", "short_top", "bottom", "middle", "top"}) {
            String key = "part=" + part + ",waterlogged=";
            var choices = variants.getAsJsonArray(key + "false");
            assertEquals(choices, variants.getAsJsonArray(key + "true"));
            assertEquals(5, choices.size());
            for (int i = 0; i < choices.size(); i++) {
                String sprite = "block/cattails_" + part + (i == 0 ? "" : "_" + (i + 1));
                assertEquals("esoterra_depths:" + sprite, choices.get(i).getAsJsonObject().get("model").getAsString());
                assertTrue(Files.isRegularFile(assets.resolve("textures/" + sprite + ".png")), sprite);
            }
        }
        assertFalse(Files.exists(assets.resolve("blockstates/reeds.json")));
    }

    @Test
    void mossClumpsJoinEvenWhenTheNextBlockPicksAnotherVariant() throws IOException {
        Path assets = Path.of("src/main/resources/assets/esoterra_depths");
        for (String block : new String[]{"hanging_moss", "hanging_moss_plant"}) {
            String states = Files.readString(assets.resolve("blockstates/" + block + ".json"));
            var variants = JsonParser.parseString(states).getAsJsonObject().getAsJsonObject("variants");
            assertEquals(block.endsWith("_plant") ? 5 : 1, variants.size());
            var choices = new ArrayList<JsonElement>();
            for (var length : variants.entrySet()) {
                assertEquals(3, length.getValue().getAsJsonArray().size());
                length.getValue().getAsJsonArray().forEach(choices::add);
            }
            for (var choice : choices) {
                String model = choice.getAsJsonObject().get("model").getAsString().split(":")[1];
                String json = Files.readString(assets.resolve("models/" + model + ".json"));
                var definition = JsonParser.parseString(json).getAsJsonObject();
                assertEquals("esoterra_depths:block/template/hanging_moss", definition.get("parent").getAsString());
                String texture = definition.getAsJsonObject("textures").get("flowers").getAsString().split(":")[1];
                var image = ImageIO.read(assets.resolve("textures/" + texture + ".png").toFile());
                // The two crosses sample columns 0–8 and 9–15. Their centers must meet above and below.
                for (int x : new int[]{4, 12}) {
                    assertEquals(255, image.getRGB(x, 0) >>> 24, texture);
                    if (block.endsWith("_plant")) assertEquals(255, image.getRGB(x, 15) >>> 24, texture);
                }
            }
        }
    }

    /** Taran, 23 Dec 2026: "Give hanging moss a gradient so it's lighter at the ends." */
    @Test
    void hangingMossPalesTowardItsTip() throws IOException {
        Path textures = Path.of("src/main/resources/assets/esoterra_depths/textures/block");
        for (String look : new String[]{"", "_2", "_3"}) {
            double below = brightness(textures.resolve("hanging_moss" + look + ".png"));
            for (int above = 1; above <= 5; above++) {
                double here = brightness(textures.resolve("hanging_moss_plant_above" + above + look + ".png"));
                assertTrue(here < below, "look " + look + ", " + above + " over the tip: " + here + " is no darker than " + below);
                below = here;
            }
            assertTrue(brightness(textures.resolve("hanging_moss" + look + ".png")) > 2 * below, "too little between the ends of look " + look);
        }
    }

    private static double brightness(Path texture) throws IOException {
        var image = ImageIO.read(texture.toFile());
        double sum = 0;
        int n = 0;
        for (int x = 0; x < image.getWidth(); x++) for (int y = 0; y < image.getHeight(); y++) {
            int c = image.getRGB(x, y);
            if (c >>> 24 == 0) continue;
            sum += (c >> 16 & 255) * .299 + (c >> 8 & 255) * .587 + (c & 255) * .114;
            n++;
        }
        return sum / n;
    }

    /** The marsh is a small clearing now, not a patch as wide as the swamps' other lands. */
    @Test
    void reedMarshesAreSmallClearings() throws IOException {
        JsonObject marsh = data("esoterra_depths/sub_biome/reed_marsh"), cypress = data("esoterra_depths/sub_biome/cypress_swamp");
        assertEquals("hidden", marsh.get("kind").getAsString());
        var size = marsh.getAsJsonArray("size");
        assertTrue(size.get(1).getAsInt() <= 160 && size.get(0).getAsInt() >= 48);
        double most = Math.PI / 4 * Math.pow(size.get(1).getAsInt() / (double) marsh.get("spacing").getAsInt(), 2);
        assertTrue(most < .16, "marshes could cover " + most + " of the swamp");
        assertTrue(cypress.get("weight").getAsDouble() > .5);
    }

    private static JsonObject data(String path) throws IOException {
        Path base = Path.of("src/main/resources/data/esoterra_depths");
        return JsonParser.parseString(Files.readString(base.resolve(path + ".json"))).getAsJsonObject();
    }

    @Test
    void mangrovesKeepTheirOwnRootedTreesAndStayOutsideTheMarshDraw() throws IOException {
        JsonObject part = data("esoterra_depths/sub_biome/reed_marsh");
        assertEquals("minecraft:swamp", part.get("parent").getAsString());
        assertFalse(part.has("within"));
        String biome = "minecraft:mangrove_swamp";
        JsonObject strip = data("forge/biome_modifier/mangrove_strip");
        assertEquals(biome, strip.get("biomes").getAsString());
        assertTrue(strip.getAsJsonArray("namespaces").contains(new JsonPrimitive("wythers")));
        assertTrue(strip.getAsJsonArray("features").contains(new JsonPrimitive("minecraft:trees_mangrove")));
        var lands = data("forge/biome_modifier/temperate_lands").getAsJsonArray("lands");
        int found = 0;
        for (var item : lands) {
            JsonObject land = item.getAsJsonObject();
            if (!new JsonPrimitive(biome).equals(land.get("biomes"))) continue;
            found++;
            var trees = land.getAsJsonObject("features").getAsJsonArray("vegetal_decoration");
            assertTrue(trees.contains(new JsonPrimitive("esoterra_depths:land/arch_mangrove")));
            assertFalse(trees.contains(new JsonPrimitive("esoterra_depths:land/marsh_edge")));
            for (var tree : trees) {
                String path = tree.getAsString().split(":")[1];
                JsonObject placed = data("worldgen/placed_feature/" + path);
                assertFalse(placed.get("feature").getAsString().startsWith("wythers:"));
            }
        }
        assertEquals(1, found);
        JsonObject config = data("worldgen/configured_feature/land/arch_mangrove").getAsJsonObject("config");
        assertEquals("minecraft:mangrove_root_placer", config.getAsJsonObject("root_placer").get("type").getAsString());
    }
}
