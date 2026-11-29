package com.explorationremix.creature.choir;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Choir's bell (its reward, to hang as a trophy) and its braziers (to take home as lights) need the right tool for
 * their drops, so they must be in a mineable tag: until 0.25.1 they were in none, and a pickaxe broke them for nothing,
 * the bell lost for good. Each is mined with a pickaxe and drops itself.
 */
class ChoirBlocksDataTest {
    static final Path RES = Path.of("src/main/resources");

    static JsonObject json(Path p) throws IOException {
        try (Reader r = Files.newBufferedReader(p)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    @Test
    void theBellAndTheBraziersAreMinedWithAPickaxe() throws IOException {
        Set<String> pickaxe = new HashSet<>();
        for (JsonElement e : json(RES.resolve("data/minecraft/tags/blocks/mineable/pickaxe.json")).getAsJsonArray("values"))
            pickaxe.add(e.getAsString());
        assertTrue(pickaxe.contains("explorationremix:choir_bell"), "the Choir Bell is not in mineable/pickaxe");
        assertTrue(pickaxe.contains("explorationremix:choir_brazier"), "the Choir Brazier is not in mineable/pickaxe");
    }

    @Test
    void eachDropsItself() throws IOException {
        for (String id : new String[] {"choir_bell", "choir_brazier"}) {
            JsonArray pools = json(RES.resolve("data/explorationremix/loot_tables/blocks/" + id + ".json")).getAsJsonArray("pools");
            assertEquals(1, pools.size(), id + ": one pool");
            JsonObject entry = pools.get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
            assertEquals("explorationremix:" + id, entry.get("name").getAsString(), id + " drops something else");
        }
    }
}
