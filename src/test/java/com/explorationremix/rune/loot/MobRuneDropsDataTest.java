package com.explorationremix.rune.loot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which creatures drop runes (0.34.2, tools/gen_data.py creature_data): the Skein none (Taran: "Have the normal Skein not
 * drop runes."), the Mossback, the giant Skein and the Chimney Spider still theirs; and the chime a creature's runes burst
 * out of its body with (rune.loot.FreedDrops) has its files and its subtitle.
 */
class MobRuneDropsDataTest {
    static final Path RES = Path.of("src/main/resources");
    static final Path ASSETS = RES.resolve("assets/explorationremix"), DATA = RES.resolve("data/explorationremix");

    static JsonObject json(Path p) throws IOException {
        try (Reader r = Files.newBufferedReader(p)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    /** The rune tags a creature's loot table draws from (explorationremix:runes/...), in pool order. */
    static List<String> runeTags(String creature) throws IOException {
        List<String> out = new ArrayList<>();
        JsonArray pools = json(DATA.resolve("loot_tables/entities/" + creature + ".json")).getAsJsonArray("pools");
        for (JsonElement pool : pools) {
            for (JsonElement entry : pool.getAsJsonObject().getAsJsonArray("entries")) {
                String name = entry.getAsJsonObject().has("name") ? entry.getAsJsonObject().get("name").getAsString() : "";
                if (name.startsWith("explorationremix:runes/")) out.add(name);
            }
        }
        return out;
    }

    @Test
    void theSkeinDropsNoRunesAndTheOtherHuntersStillDo() throws IOException {
        assertEquals(List.of(), runeTags("skein"), "a Skein drops no rune");
        String skein = Files.readString(DATA.resolve("loot_tables/entities/skein.json"));
        assertTrue(skein.contains("explorationremix:skein_plate"), "its plates still");
        assertFalse(skein.contains("rune"), "nothing of runes in it");
        assertEquals(List.of("explorationremix:runes/blue_reaches", "explorationremix:runes/deep_gardens", "explorationremix:runes/collect/blue_reaches"),
                runeTags("giant_skein"));
        assertEquals(List.of("explorationremix:runes/upper_caves", "explorationremix:runes/collect/upper_caves"), runeTags("mossback"));
        assertEquals(List.of("explorationremix:runes/deep_gardens", "explorationremix:runes/collect/deep_gardens"), runeTags("chimney_lurker"));
    }

    @Test
    void theBurstsChimeHasItsFilesAndSubtitle() throws IOException {
        JsonObject event = json(ASSETS.resolve("sounds.json")).getAsJsonObject("rune_stone.release");
        JsonArray sounds = event.getAsJsonArray("sounds");
        assertEquals(2, sounds.size());
        for (JsonElement s : sounds) {
            String name = s.getAsJsonObject().get("name").getAsString();
            Path ogg = ASSETS.resolve("sounds/" + name.substring(name.indexOf(':') + 1) + ".ogg");
            assertTrue(Files.size(ogg) > 4000, ogg + " is there");
        }
        String subtitle = event.get("subtitle").getAsString();
        assertEquals("subtitles.explorationremix.rune_stone.release", subtitle);
        assertTrue(json(ASSETS.resolve("lang/en_us.json")).has(subtitle), "its subtitle has words");
    }
}
