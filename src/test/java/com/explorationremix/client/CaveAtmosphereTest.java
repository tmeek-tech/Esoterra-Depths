package com.explorationremix.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The colours of the caves' air and light change softly from place to place (0.48.3; Taran: "way too noticeable"). */
class CaveAtmosphereTest {
    private static final List<String> GARDENS = List.of("seep_beds", "chimney_halls", "vent_domes", "blacklight_groves");

    private static ResourceKey<Biome> key(String id) { return ResourceKey.create(Registries.BIOME, new ResourceLocation("esoterra_depths", id)); }

    /** From the top of the Deep Gardens to the bottom, and through a Blacklight Grove, neither the light nor the fog changes. */
    @Test
    void theDeepGardensHaveOneLightAndOneFog() throws Exception {
        Set<Integer> fogs = new HashSet<>();
        for (String id : GARDENS) {
            assertArrayEquals(CaveAtmosphere.LIGHT_TINT.get(key(GARDENS.get(0))), CaveAtmosphere.LIGHT_TINT.get(key(id)), id);
            assertEquals(CaveAtmosphere.FOG_REACH.get(key(GARDENS.get(0))), CaveAtmosphere.FOG_REACH.get(key(id)), id);
            JsonObject b = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/esoterra_depths/worldgen/biome/" + id + ".json"))).getAsJsonObject();
            fogs.add(b.getAsJsonObject("effects").get("fog_color").getAsInt());
        }
        assertEquals(1, fogs.size(), "fog colours " + fogs);
    }

    /** The colours take their time, and the same time at any framerate. */
    @Test
    void theColoursFollowSlowlyAtAnyFramerate() {
        for (int fps : new int[]{12, 30, 60, 240}) {
            float v = 0, soon = 0;
            for (int f = 0; f < fps * CaveAtmosphere.COLOUR_TIME; f++) {
                v += (1 - v) * CaveAtmosphere.share(1.0 / fps, CaveAtmosphere.COLOUR_TIME);
                if (f == fps / 4) soon = v;
            }
            assertEquals(1 - Math.exp(-1), v, 0.02, "two thirds of the way in " + CaveAtmosphere.COLOUR_TIME + " s at " + fps + " a second");
            assertTrue(soon < 0.15, "within a quarter of a second they come " + soon + " of the way at " + fps + " a second");
        }
    }

    /** Walking straight from one place into another, the colours come over in several steps, each a part of the whole, over some thirty blocks. */
    @Test
    void theNextPlacesColoursComeInFromAfar() {
        float all = 0;
        for (float c : CaveAtmosphere.COUNTS) all += c;
        assertEquals(1, all, 1e-4);
        double before = 0, most = 0;
        int first = 99, last = -99;
        for (int x = -40; x <= 40; x++) {
            double share = 0;
            for (int i = 0; i < CaveAtmosphere.ROUND.length; i++) if ((x + CaveAtmosphere.ROUND[i][0] >> 2) * 4 >= 0) share += CaveAtmosphere.COUNTS[i];
            most = Math.max(most, share - before);
            if (share > 0.01) first = Math.min(first, x);
            if (share < 0.99) last = Math.max(last, x);
            before = share;
        }
        assertEquals(1, before, 1e-4, "well inside it is all the new place's");
        assertTrue(last - first > 24, "the change takes only " + (last - first) + " blocks");
        assertTrue(most < 0.45, "one step changes " + most + " of the colour");
    }
}
