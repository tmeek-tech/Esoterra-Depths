package com.explorationremix.world.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Gold above the first band (0.28.7; Taran, 2026-11-30: "Can you keep gold quartz from generating in the upper caves?
 * Have vanilla gold ore generate rarely in badlands biomes and name it native gold."): the pass that takes Minecraft
 * Remix's gold quartz out ({@link UpperNoGoldQuartzFeature}) and Native Gold ({@link NativeGoldFeature}).
 */
class UpperGoldTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path DATA = RES.resolve("data/explorationremix");

    private static JsonObject json(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    @Test
    void bothRunLastOncePerChunk() throws IOException {
        // after Minecraft Remix's ore bodies (underground_ores) in the same chunk, with no placement: once per chunk
        String[][] passes = {{"no_gold_quartz", "#minecraft:is_overworld", "explorationremix:upper_no_gold_quartz"},
                {"native_gold", "#minecraft:is_badlands", "explorationremix:native_gold"}};
        for (String[] p : passes) {
            JsonObject mod = json(DATA.resolve("forge/biome_modifier/" + p[0] + ".json"));
            assertEquals("forge:add_features", mod.get("type").getAsString(), p[0]);
            assertEquals(p[1], mod.get("biomes").getAsString(), p[0]);
            assertEquals("top_layer_modification", mod.get("step").getAsString(), p[0]);
            assertEquals("explorationremix:upper/" + p[0], mod.get("features").getAsString(), p[0]);
            assertEquals(0, json(DATA.resolve("worldgen/placed_feature/upper/" + p[0] + ".json")).getAsJsonArray("placement").size(), p[0]);
            assertEquals(p[2], json(DATA.resolve("worldgen/configured_feature/upper/" + p[0] + ".json")).get("type").getAsString(), p[0]);
        }
    }

    @Test
    void inNoBiomeFileOfTheMod() throws IOException {
        // only the biome modifiers add them, so every biome holds them in one order (no feature order cycle, as with Quark)
        try (Stream<Path> biomes = Files.list(DATA.resolve("worldgen/biome"))) {
            for (Path b : (Iterable<Path>) biomes::iterator) {
                String s = Files.readString(b);
                assertFalse(s.contains("upper/no_gold_quartz") || s.contains("upper/native_gold"), b.toString());
            }
        }
    }

    @Test
    void vanillaGoldOreIsNativeGold() throws IOException {
        // the gold ores take keys of the mod's own (NativeGoldFeature.rename), named in the mod's lang; a copy of vanilla's
        // keys in assets/minecraft/lang would lose to vanilla's own file, laid over the mods' resources in Forge 1.20.1
        JsonObject lang = json(RES.resolve("assets/explorationremix/lang/en_us.json"));
        assertEquals("Native Gold", lang.get(NativeGoldFeature.NAME_KEY).getAsString());
        assertEquals("Deepslate Native Gold", lang.get(NativeGoldFeature.DEEPSLATE_NAME_KEY).getAsString());
        assertFalse(Files.exists(RES.resolve("assets/minecraft/lang")));
    }

    @Test
    void aClusterIsSmallAndNearTheSurface() {
        // the card answers: a cluster of 3 to 6 in about one badlands chunk in three, in the stone from y 32 up
        assertEquals(1.0 / 3.0, NativeGoldFeature.CHANCE, 1e-9);
        assertEquals(3, NativeGoldFeature.SIZE_MIN);
        assertEquals(6, NativeGoldFeature.SIZE_MAX);
        assertEquals(32, NativeGoldFeature.MIN_Y);
        // a cluster's first ore and the faces round it stay inside its chunk
        assertTrue(NativeGoldFeature.EDGE >= 1);
    }
}
