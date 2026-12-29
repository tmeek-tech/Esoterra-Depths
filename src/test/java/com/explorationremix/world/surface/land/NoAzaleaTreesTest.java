package com.explorationremix.world.surface.land;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** No azalea trees over the lush caves (0.48.7, Taran: "Can you also stop vanilla's azalea trees from generating?"). */
class NoAzaleaTreesTest {
    private static final Path DATA = Path.of("src/main/resources/data/esoterra_depths");

    @Test
    void everyBiomeDropsThem() throws IOException {
        JsonObject m = JsonParser.parseString(Files.readString(DATA.resolve("forge/biome_modifier/no_azalea_trees.json"))).getAsJsonObject();
        assertEquals("forge:remove_features", m.get("type").getAsString());
        assertEquals("forge:any", m.getAsJsonObject("biomes").get("type").getAsString());
        assertEquals("minecraft:rooted_azalea_tree", m.get("features").getAsString());
    }

    @Test
    void theModPlantsNoneItself() throws IOException {
        try (Stream<Path> files = Files.walk(DATA.resolve("worldgen"))) {
            List<Path> json = files.filter(p -> p.toString().endsWith(".json")).toList();
            assertTrue(json.size() > 100, "the mod's world generation was not found");
            for (Path p : json) {
                String s = Files.readString(p);
                assertTrue(!s.contains("rooted_azalea_tree") && !s.contains("minecraft:azalea_tree"), p + " grows azalea trees");
            }
        }
    }
}
