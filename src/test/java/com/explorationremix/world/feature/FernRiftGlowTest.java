package com.explorationremix.world.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Silver Fern Rift's floor plants as the game's data gives them (0.37.6, Taran, 2026-12-03: "Remove the blue lichen
 * from Silver Fern Rifts and have the glowbell and blue glow mushrooms generate in patches"): no blue lichen anywhere in
 * the rift, and its glowbells and blue glow mushrooms in patches by the floor, both plants in one patch, each try of a
 * patch looking down for its floor; and a few lone ones between the patches (0.37.8, Taran, 2026-12-04: "Can you also
 * scatter a few stragglers between the clumps?").
 */
class FernRiftGlowTest {
    private static final Path DATA = Path.of("src/main/resources/data/esoterra_depths/worldgen");
    private static final String MOD = "esoterra_depths:";

    private static JsonObject json(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    /** Every feature the rift's biome places, by id. */
    private static Set<String> riftFeatures() throws IOException {
        Set<String> out = new HashSet<>();
        for (JsonElement step : json(DATA.resolve("biome/silver_fern_rift.json")).getAsJsonArray("features"))
            for (JsonElement f : step.getAsJsonArray()) out.add(f.getAsString());
        return out;
    }

    /** The configured feature behind a placed feature id. */
    private static String configured(String placedId) throws IOException {
        Path placed = DATA.resolve("placed_feature/" + placedId.substring(placedId.indexOf(':') + 1) + ".json");
        if (!Files.exists(placed)) return "";  // a vanilla feature
        String cf = json(placed).get("feature").getAsString();
        if (!cf.startsWith(MOD)) return "";
        return Files.readString(DATA.resolve("configured_feature/" + cf.substring(MOD.length()) + ".json"));
    }

    @Test
    void noBlueLichenInTheRift() throws IOException {
        for (String f : riftFeatures())
            assertFalse(configured(f).contains(MOD + "blue_lichen"), f + " places blue lichen in the Silver Fern Rift");
        try (Stream<Path> files = Files.list(DATA.resolve("configured_feature/silver_fern_rift"))) {
            for (Path p : (Iterable<Path>) files::iterator)
                assertFalse(Files.readString(p).contains("blue_lichen"), p.toString());
        }
    }

    @Test
    void glowPlantsGrowInPatchesWithAFewStragglers() throws IOException {
        Set<String> withGlow = new HashSet<>();
        for (String f : riftFeatures()) {
            String cf = configured(f);
            if (cf.contains(MOD + "glowbell") || cf.contains(MOD + "blue_glow_mushroom")) withGlow.add(f);
        }
        assertEquals(Set.of(MOD + "silver_fern_rift/glow_patches", MOD + "silver_fern_rift/glow_stragglers"), withGlow,
                "the rift's glowbells and mushrooms come only from its patches and the stragglers between them");

        JsonObject patch = json(DATA.resolve("configured_feature/silver_fern_rift/glow_patches.json"));
        assertEquals("minecraft:random_patch", patch.get("type").getAsString());
        JsonObject inner = patch.getAsJsonObject("config").getAsJsonObject("feature");
        JsonObject plants = inner.getAsJsonObject("feature").getAsJsonObject("config").getAsJsonObject("to_place");
        String kinds = plants.toString();
        assertTrue(kinds.contains(MOD + "glowbell") && kinds.contains(MOD + "blue_glow_mushroom"), "both plants grow in a patch");
        assertEquals("minecraft:noise_threshold_provider", plants.get("type").getAsString(), "the two in clumps of each");
        // each try looks down for the floor under it, so a patch follows its ground
        JsonObject scan = inner.getAsJsonArray("placement").get(0).getAsJsonObject();
        assertEquals("minecraft:environment_scan", scan.get("type").getAsString());
        assertEquals("down", scan.get("direction_of_search").getAsString());

        // by the floor, in the blue band, and started in the air over the floor
        JsonArray placement = json(DATA.resolve("placed_feature/silver_fern_rift/glow_patches.json")).getAsJsonArray("placement");
        assertTrue(placement.toString().contains("\"band\":\"blue\""), "patches keep to the blue band");
        JsonObject last = placement.get(placement.size() - 1).getAsJsonObject();
        assertEquals("minecraft:random_offset", last.get("type").getAsString());
        assertTrue(last.get("y_spread").getAsInt() > 0, "the patch's tries start in the air over its floor");

        // the stragglers: one plant a try, each the plant its spot's clump would grow, on the blue band's floor, and few
        JsonObject stray = json(DATA.resolve("configured_feature/silver_fern_rift/glow_stragglers.json"));
        assertEquals("minecraft:simple_block", stray.get("type").getAsString(), "a straggler is one plant");
        assertEquals(plants, stray.getAsJsonObject("config").getAsJsonObject("to_place"), "the patches' own clumps");
        JsonArray strayPlacement = json(DATA.resolve("placed_feature/silver_fern_rift/glow_stragglers.json")).getAsJsonArray("placement");
        String sp = strayPlacement.toString();
        assertTrue(sp.contains("\"band\":\"blue\"") && sp.contains("\"direction_of_search\":\"down\""), "on the blue band's floor");
        int strays = count(strayPlacement), patches = count(placement);
        int perPatch = patch.getAsJsonObject("config").get("tries").getAsInt();
        assertTrue(strays > 0 && strays * 4 <= patches * perPatch,
                "a few stragglers: " + strays + " tries a chunk against " + patches * perPatch + " patch tries");
    }

    /** A placement's count a chunk (its minecraft:count, 1 without one). */
    private static int count(JsonArray placement) {
        for (JsonElement e : placement) {
            JsonObject m = e.getAsJsonObject();
            if (m.get("type").getAsString().equals("minecraft:count")) return m.get("count").getAsInt();
        }
        return 1;
    }
}
