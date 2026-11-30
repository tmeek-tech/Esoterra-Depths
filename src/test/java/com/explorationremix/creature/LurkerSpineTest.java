package com.explorationremix.creature;

import com.explorationremix.block.Neon;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Coloured spines (0.29.1): the Chimney Spider's loot table gives each spine its spider's colour (one alternative for
 * each of its Colour values, in block.Neon's order, and a plain spine last for one with none yet), the spine's model
 * picks a coloured look by explorationremix:neon as client.ClientSetup reads it, and each colour has its words.
 */
class LurkerSpineTest {
    static final Path RES = Path.of("src/main/resources");
    static final String SPINE = "explorationremix:chimney_lurker_fang";

    static JsonObject read(String path) throws IOException {
        try (Reader r = Files.newBufferedReader(RES.resolve(path))) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    @Test
    void aSpineKeepsItsSpidersColour() throws IOException {
        JsonObject pool = read("data/explorationremix/loot_tables/entities/chimney_lurker.json").getAsJsonArray("pools").get(0).getAsJsonObject();
        JsonObject entry = pool.getAsJsonArray("entries").get(0).getAsJsonObject();
        assertEquals("minecraft:alternatives", entry.get("type").getAsString());
        JsonArray children = entry.getAsJsonArray("children");
        Neon[] neons = Neon.values();
        assertEquals(neons.length + 1, children.size());
        for (int k = 0; k < neons.length; k++) {
            JsonObject c = children.get(k).getAsJsonObject();
            assertEquals(SPINE, c.get("name").getAsString());
            JsonObject when = c.getAsJsonArray("conditions").get(0).getAsJsonObject();
            assertEquals("minecraft:entity_properties", when.get("condition").getAsString());
            assertEquals("this", when.get("entity").getAsString());
            // the spider saves its colour as the byte Colour (ChimneyLurkerEntity), its Neon's ordinal
            assertEquals("{Colour:" + k + "b}", when.getAsJsonObject("predicate").get("nbt").getAsString());
            JsonObject set = c.getAsJsonArray("functions").get(0).getAsJsonObject();
            assertEquals("minecraft:set_nbt", set.get("function").getAsString());
            assertEquals("{\"" + LurkerSpineItem.TAG + "\":\"" + neons[k].getSerializedName() + "\"}", set.get("tag").getAsString());
        }
        JsonObject plain = children.get(neons.length).getAsJsonObject();
        assertEquals(SPINE, plain.get("name").getAsString());
        assertFalse(plain.has("conditions"));
        assertFalse(plain.has("functions"));
        // one or two whatever the colour, and looting as before
        assertEquals(2, pool.getAsJsonArray("functions").size());
    }

    @Test
    void itsLookAndWords() throws IOException {
        JsonArray overrides = read("assets/explorationremix/models/item/chimney_lurker_fang.json").getAsJsonArray("overrides");
        JsonObject lang = read("assets/explorationremix/lang/en_us.json");
        Neon[] neons = Neon.values();
        assertEquals(neons.length, overrides.size());
        for (int k = 0; k < neons.length; k++) {
            String name = neons[k].getSerializedName();
            JsonObject o = overrides.get(k).getAsJsonObject();
            assertEquals((k + 1) / (float) neons.length, o.getAsJsonObject("predicate").get("explorationremix:neon").getAsFloat(), 1e-6);
            assertEquals("explorationremix:item/chimney_lurker_fang_" + name, o.get("model").getAsString());
            assertTrue(Files.exists(RES.resolve("assets/explorationremix/models/item/chimney_lurker_fang_" + name + ".json")), name);
            assertTrue(Files.exists(RES.resolve("assets/explorationremix/textures/item/chimney_lurker_fang_" + name + ".png")), name);
            assertTrue(lang.has("item.explorationremix.chimney_lurker_fang.neon." + name), name);
        }
        assertTrue(lang.has("item.explorationremix.chimney_lurker_fang.argon"));
    }
}
