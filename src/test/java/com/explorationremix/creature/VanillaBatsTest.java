package com.explorationremix.creature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.entity.MobSpawnType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * No vanilla bats anywhere ({@link VanillaBats}; 0.30.7, Taran, 2026-12-01: "Remove vanilla bats everywhere."): none of
 * the mod's biomes lists them, the biome modifier takes them out of every other biome, the data generator writes both,
 * and only a bat someone asks for (a spawn egg or a command) still comes.
 */
class VanillaBatsTest {
    private static final Path DATA = Path.of("src/main/resources/data/explorationremix");

    @Test
    void noBiomeOfTheModListsThem() throws IOException {
        List<Path> biomes;
        try (Stream<Path> files = Files.list(DATA.resolve("worldgen/biome"))) {
            biomes = files.filter(p -> p.toString().endsWith(".json")).toList();
        }
        assertTrue(biomes.size() > 10, "the mod's biomes were not found");
        for (Path b : biomes) {
            JsonObject spawners = JsonParser.parseString(Files.readString(b)).getAsJsonObject().getAsJsonObject("spawners");
            for (Map.Entry<String, JsonElement> group : spawners.entrySet())
                for (JsonElement s : group.getValue().getAsJsonArray())
                    assertNotEquals("minecraft:bat", s.getAsJsonObject().get("type").getAsString(),
                            b.getFileName() + " lists vanilla's bat under " + group.getKey());
        }
    }

    @Test
    void everyOtherBiomeLosesThem() throws IOException {
        JsonObject m = JsonParser.parseString(Files.readString(DATA.resolve("forge/biome_modifier/no_vanilla_bats.json"))).getAsJsonObject();
        assertEquals("forge:remove_spawns", m.get("type").getAsString());
        assertEquals("forge:any", m.getAsJsonObject("biomes").get("type").getAsString(), "every biome, of every mod and dimension");
        assertEquals("minecraft:bat", m.get("entity_types").getAsString());
        // the data is generated: tools/gen_data.py wipes the forge folder and writes back only what it declares
        assertTrue(Files.readString(Path.of("tools/gen_data.py")).contains("\"no_vanilla_bats.json\""),
                "no_vanilla_bats.json is not written by tools/gen_data.py");
    }

    @Test
    void onlyABatSomeoneAsksForComes() {
        for (MobSpawnType asked : List.of(MobSpawnType.SPAWN_EGG, MobSpawnType.DISPENSER, MobSpawnType.COMMAND))
            assertTrue(VanillaBats.askedFor(asked), asked.name());
        for (MobSpawnType world : List.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION, MobSpawnType.SPAWNER,
                MobSpawnType.STRUCTURE, MobSpawnType.EVENT, MobSpawnType.PATROL, MobSpawnType.JOCKEY, MobSpawnType.REINFORCEMENT,
                MobSpawnType.MOB_SUMMONED, MobSpawnType.TRIGGERED, MobSpawnType.CONVERSION, MobSpawnType.BREEDING, MobSpawnType.BUCKET))
            assertFalse(VanillaBats.askedFor(world), world.name());
    }
}
