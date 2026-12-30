package com.explorationremix.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The files behind the surface's sounds (0.49.2; tools/synth_surface_sounds.py, tools/sounds.py, tools/surface_sounds.py):
 * the loops are stereo, long and streamed, the sounds set in the world mono (the game places no stereo sound), all of them
 * soft and with a subtitle; and the lands' tags name them.
 */
class LandSoundsDataTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path ASSETS = RES.resolve("assets/esoterra_depths"), TAGS = RES.resolve("data/esoterra_depths/tags");
    private static final List<String> PLACED = List.of("wave", "lap", "creak", "call", "snow", "cricket");

    private static JsonObject json(Path p) throws IOException {
        try (Reader r = Files.newBufferedReader(p)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    /** An OGG's channels, from Vorbis's first header. */
    private static int channels(Path ogg) throws IOException {
        try (InputStream in = Files.newInputStream(ogg)) {
            byte[] head = in.readNBytes(64);
            int at = new String(head, StandardCharsets.ISO_8859_1).indexOf("\u0001vorbis");
            assertTrue(at > 0, ogg + " is no Vorbis file");
            return head[at + 11];
        }
    }

    private static void event(JsonObject all, JsonObject lang, String name, boolean loop) throws IOException {
        JsonObject event = all.getAsJsonObject("ambient.land." + name);
        assertTrue(event != null, "no event for " + name);
        assertTrue(lang.has(event.get("subtitle").getAsString()), name + " has no subtitle");
        JsonArray sounds = event.getAsJsonArray("sounds");
        assertTrue(loop ? sounds.size() == 1 : sounds.size() >= 3, name + ": one loop, or a few takes of a small sound");
        for (JsonElement e : sounds) {
            JsonObject s = e.getAsJsonObject();
            String file = s.get("name").getAsString();
            Path ogg = ASSETS.resolve("sounds/" + file.substring(file.indexOf(':') + 1) + ".ogg");
            assertEquals(loop ? 2 : 1, channels(ogg), ogg + ": channels");
            assertEquals(loop, s.has("stream") && s.get("stream").getAsBoolean(), file + " streamed");
            assertTrue(s.get("volume").getAsFloat() <= 0.5F, file + " is meant to be soft");
            if (loop) assertTrue(Files.size(ogg) > 200_000, file + " is long enough not to be heard coming round");
            else assertTrue(s.get("attenuation_distance").getAsInt() >= 16, file + " says how far it carries");
        }
    }

    @Test
    void everySoundHasItsFiles() throws IOException {
        JsonObject all = json(ASSETS.resolve("sounds.json")), lang = json(ASSETS.resolve("lang/en_us.json"));
        int n = 0;
        for (LandMix.Bed bed : LandMix.Bed.values()) event(all, lang, bed.name().toLowerCase(Locale.ROOT), true);
        for (String name : PLACED) event(all, lang, name, false);
        for (String name : all.keySet()) if (name.startsWith("ambient.land.")) n++;
        assertEquals(LandMix.Bed.values().length + PLACED.size(), n, "no event that nothing plays");
        // the crickets stay as soft as they were chosen to be in the caves, where the far chorus alone was the pick
        assertTrue(all.getAsJsonObject("ambient.land.crickets").getAsJsonArray("sounds").get(0).getAsJsonObject().get("volume").getAsFloat() < 0.4F);
    }

    @Test
    void theLandsAreTagged() throws IOException {
        for (String name : List.of("dry", "jungle", "frogs", "old_woods", "deep_swamp", "sea", "quiet_nights")) {
            JsonObject tag = json(TAGS.resolve("worldgen/biome/sounds/" + name + ".json"));
            assertFalse(tag.get("replace").getAsBoolean(), "another mod may add its lands to " + name);
            assertFalse(tag.getAsJsonArray("values").isEmpty(), name);
        }
        JsonArray needles = json(TAGS.resolve("blocks/needle_leaves.json")).getAsJsonArray("values");
        assertEquals("minecraft:spruce_leaves", needles.get(0).getAsString());
        Set<String> dry = new java.util.HashSet<>();
        for (JsonElement e : json(TAGS.resolve("worldgen/biome/sounds/dry.json")).getAsJsonArray("values")) dry.add(e.getAsString());
        assertTrue(dry.contains("minecraft:desert") && !dry.contains("minecraft:savanna"), "a savanna has its grass and its crickets");
    }
}
