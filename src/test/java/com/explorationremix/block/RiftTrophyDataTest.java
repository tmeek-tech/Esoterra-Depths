package com.explorationremix.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Rift Trophy's shipped files (0.28.9, tools/gen_data.py kind trophy and tools/giant_skein.py): its blockstate turns
 * the lower half's model to each wall and draws the upper half as its empty model; each half drops the spine only while
 * the other still stands, so a trophy gives back exactly one; the model keeps to what the game accepts (an element's
 * corners within -16 to 32, turns of 22.5 degrees at most 45); and the giant Skein drops one spine, so each trophy is
 * one rift.
 */
class RiftTrophyDataTest {
    static final Path RES = Path.of("src/main/resources");
    static final Path ASSETS = RES.resolve("assets/explorationremix"), DATA = RES.resolve("data/explorationremix");

    static JsonObject json(Path p) throws IOException {
        try (Reader r = Files.newBufferedReader(p)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    @Test
    void blockstateTurnsTheLowerHalfAndHidesTheUpper() throws IOException {
        JsonObject variants = json(ASSETS.resolve("blockstates/rift_trophy.json")).getAsJsonObject("variants");
        assertEquals(8, variants.size());
        Map<String, Integer> turns = Map.of("north", 0, "east", 90, "south", 180, "west", 270);
        for (Map.Entry<String, Integer> t : turns.entrySet()) {
            JsonObject lower = variants.getAsJsonObject("facing=" + t.getKey() + ",half=lower");
            assertEquals("explorationremix:block/rift_trophy", lower.get("model").getAsString());
            assertEquals((int) t.getValue(), lower.has("y") ? lower.get("y").getAsInt() : 0, t.getKey());
            JsonObject upper = variants.getAsJsonObject("facing=" + t.getKey() + ",half=upper");
            assertEquals("explorationremix:block/rift_trophy_top", upper.get("model").getAsString());
        }
        JsonObject top = json(ASSETS.resolve("models/block/rift_trophy_top.json"));
        assertFalse(top.has("elements"), "the upper half draws nothing");
        assertTrue(top.getAsJsonObject("textures").has("particle"), "the upper half breaks into the spine's bits");
    }

    @Test
    void modelKeepsToWhatTheGameAccepts() throws IOException {
        JsonObject model = json(ASSETS.resolve("models/block/rift_trophy.json"));
        JsonObject textures = model.getAsJsonObject("textures");
        for (String key : new String[] {"plate", "spine", "glow", "particle"}) {
            String id = textures.get(key).getAsString();
            Path png = ASSETS.resolve("textures/" + id.substring(id.indexOf(':') + 1) + ".png");
            assertTrue(Files.exists(png), key + ": " + png);
        }
        int lit = 0;
        for (JsonElement e : model.getAsJsonArray("elements")) {
            JsonObject el = e.getAsJsonObject();
            for (String corner : new String[] {"from", "to"}) {
                JsonArray c = el.getAsJsonArray(corner);
                for (JsonElement v : c) assertTrue(v.getAsDouble() >= -16 && v.getAsDouble() <= 32, corner + " " + c);
            }
            if (el.has("rotation")) {
                double angle = el.getAsJsonObject("rotation").get("angle").getAsDouble();
                assertTrue(Set.of(-45.0, -22.5, 0.0, 22.5, 45.0).contains(angle), "angle " + angle);
            }
            if (el.has("forge_data")) lit++;
        }
        assertTrue(lit >= 1, "the tip is drawn lit");
        JsonArray glowing = json(ASSETS.resolve("glowing_blocks.json")).getAsJsonArray("blocks");
        assertTrue(glowing.contains(new com.google.gson.JsonPrimitive("rift_trophy")), "shaders light its tip");
    }

    @Test
    void eachHalfDropsTheSpineOnlyWithTheOtherStanding() throws IOException {
        JsonArray pools = json(DATA.resolve("loot_tables/blocks/rift_trophy.json")).getAsJsonArray("pools");
        assertEquals(2, pools.size());
        for (JsonElement p : pools) {
            JsonObject pool = p.getAsJsonObject();
            assertEquals("explorationremix:giant_skein_spine",
                    pool.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString());
            String half = null, other = null;
            for (JsonElement c : pool.getAsJsonArray("conditions")) {
                JsonObject cond = c.getAsJsonObject();
                switch (cond.get("condition").getAsString()) {
                    case "minecraft:block_state_property" -> half = cond.getAsJsonObject("properties").get("half").getAsString();
                    case "minecraft:location_check" -> other = cond.getAsJsonObject("predicate").getAsJsonObject("block")
                            .getAsJsonObject("state").get("half").getAsString();
                    default -> { }
                }
            }
            assertTrue(("lower".equals(half) && "upper".equals(other)) || ("upper".equals(half) && "lower".equals(other)),
                    half + " drops with " + other);
        }
    }

    @Test
    void giantDropsOneSpine() throws IOException {
        JsonArray pools = json(DATA.resolve("loot_tables/entities/giant_skein.json")).getAsJsonArray("pools");
        int spines = 0;
        for (JsonElement p : pools) {
            for (JsonElement e : p.getAsJsonObject().getAsJsonArray("entries")) {
                JsonObject entry = e.getAsJsonObject();
                if (!entry.has("name") || !entry.get("name").getAsString().equals("explorationremix:giant_skein_spine")) continue;
                spines++;
                assertEquals(1, p.getAsJsonObject().get("rolls").getAsInt());
                assertFalse(entry.has("functions"), "no more than one spine, looting or not");
            }
        }
        assertEquals(1, spines);
    }
}
