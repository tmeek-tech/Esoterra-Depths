package com.explorationremix.world.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lower Galleries' last pass that sets gold ores back to rock ({@link GalleriesNoGoldFeature}; Taran, 2026-11-30:
 * "Can you get rid of gold / gold quartz generating in the lower Basalt Galleries?").
 */
class GalleriesNoGoldTest {
    private static final Path DATA = Path.of("src/main/resources/data/explorationremix/worldgen");

    @Test
    void anOreGoesBackToTheRockItsIdNames() {
        // every block of #forge:ores/gold in Taran's pack: Minecraft Remix 0.44.1's nineteen gold quartz ores, vanilla's three
        Map<String, String> rocks = Map.ofEntries(
                Map.entry("gold_quartz_ore", "stone"), Map.entry("deepslate_gold_quartz_ore", "deepslate"),
                Map.entry("granite_gold_quartz_ore", "granite"), Map.entry("diorite_gold_quartz_ore", "diorite"),
                Map.entry("andesite_gold_quartz_ore", "andesite"), Map.entry("tuff_gold_quartz_ore", "tuff"),
                Map.entry("blackstone_gold_quartz_ore", "blackstone"), Map.entry("basalt_gold_quartz_ore", "basalt"),
                Map.entry("smooth_basalt_gold_quartz_ore", "smooth_basalt"), Map.entry("terracotta_gold_quartz_ore", "terracotta"),
                Map.entry("white_terracotta_gold_quartz_ore", "white_terracotta"),
                Map.entry("orange_terracotta_gold_quartz_ore", "orange_terracotta"),
                Map.entry("yellow_terracotta_gold_quartz_ore", "yellow_terracotta"),
                Map.entry("red_terracotta_gold_quartz_ore", "red_terracotta"),
                Map.entry("brown_terracotta_gold_quartz_ore", "brown_terracotta"),
                Map.entry("light_gray_terracotta_gold_quartz_ore", "light_gray_terracotta"),
                Map.entry("limestone_gold_quartz_ore", "limestone"), Map.entry("scorchia_gold_quartz_ore", "scorchia"),
                Map.entry("scoria_gold_quartz_ore", "scoria"),
                Map.entry("gold_ore", "stone"), Map.entry("deepslate_gold_ore", "deepslate"), Map.entry("nether_gold_ore", "netherrack"));
        rocks.forEach((ore, rock) -> assertEquals(rock, GalleriesNoGoldFeature.Hosts.rock(ore), ore));
    }

    @Test
    void lastInEveryGalleriesBiome() throws IOException {
        // the pass comes after every other feature of the five lower Galleries biomes, and the Wasteland has none of it
        for (String biome : new String[]{"basalt_galleries", "caldera", "causeway", "scoria_canyons", "obsidian_tubes", "wasteland"}) {
            List<String> last = new ArrayList<>();
            List<JsonElement> steps = new ArrayList<>();
            JsonParser.parseString(Files.readString(DATA.resolve("biome/" + biome + ".json"))).getAsJsonObject()
                    .getAsJsonArray("features").forEach(steps::add);
            int places = 0;
            for (JsonElement step : steps)
                for (JsonElement f : step.getAsJsonArray()) if (f.getAsString().equals("explorationremix:basalt_galleries/no_gold")) places++;
            for (JsonElement f : steps.get(steps.size() - 1).getAsJsonArray()) last.add(f.getAsString());
            if (biome.equals("wasteland")) {
                assertEquals(0, places, "the Wasteland keeps its gold");
                continue;
            }
            assertEquals(11, steps.size(), biome + ": top_layer_modification is the last step");
            assertEquals(1, places, biome);
            assertEquals("explorationremix:basalt_galleries/no_gold", last.get(last.size() - 1), biome + ": " + last);
        }
        String placed = Files.readString(DATA.resolve("placed_feature/basalt_galleries/no_gold.json"));
        assertTrue(placed.contains("\"placement\": []"), "no biome filter: the pass runs in every chunk, as Minecraft Remix's ore bodies do");
        assertTrue(Files.readString(DATA.resolve("configured_feature/basalt_galleries/no_gold.json")).contains("explorationremix:galleries_no_gold"));
    }
}
