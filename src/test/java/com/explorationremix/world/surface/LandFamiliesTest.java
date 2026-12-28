package com.explorationremix.world.surface;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** Taran, 27 Dec 2026: "Can you please make savannas and swamps look more cohesive?" (0.46.2) What the parts of each have in common. */
class LandFamiliesTest {
    private static final String MOD = "esoterra_depths:";
    private static final List<String> SAVANNAS = List.of("minecraft:savanna", "minecraft:savanna_plateau", "minecraft:windswept_savanna",
            "esoterra_depths:baobab_woodland", "esoterra_depths:savanna_wetland", "esoterra_depths:high_steppe", "esoterra_depths:thorn_scrub");
    private static final List<String> SWAMPS = List.of("minecraft:swamp", "minecraft:mangrove_swamp", "esoterra_depths:cypress_swamp",
            "esoterra_depths:reed_marsh", "esoterra_depths:mistfens");

    @Test
    void theSavannasAreOneRangeOfDryGreensWithOneWater() throws IOException {
        var looks = looks(SAVANNAS);
        looks.put("river", looks(List.of("esoterra_depths:savanna_river")).values().iterator().next());
        // no two of them farther apart than the eye lets pass between two shades of one meadow
        for (String colour : new String[]{"grass_color", "foliage_color"}) near(looks, colour, 26);
        for (String colour : new String[]{"water_color", "water_fog_color"}) near(looks, colour, 0);
    }

    @Test
    void everySavannaHasTheSameRocksScrubAndTallGrass() throws IOException {
        for (String land : SAVANNAS) {
            Set<String> has = features(land);
            assertTrue(has.containsAll(Set.of("termite_mounds", "acacia_scrub")), land + ": " + has);
            assertTrue(has.contains("tall_grass_drifts"), land + ": " + has);
        }
        for (String land : new String[]{"minecraft:savanna", "minecraft:savanna_plateau", "esoterra_depths:savanna_wetland"})
            assertTrue(features(land).contains("stray_baobabs"), land);
    }

    /** Its orange sheets lay on the plain savanna alone and stopped dead at the border of every other part. */
    @Test
    void noSavannaHasTheClay() throws IOException {
        JsonObject strip = data("forge/biome_modifier/dry_grass_strip");
        assertEquals(new TreeSet<>(SAVANNAS), strings(strip.getAsJsonArray("biomes")));
        assertTrue(strings(strip.getAsJsonArray("features")).contains("immersive_weathering:earthen_clay"));
    }

    @Test
    void theSwampsHaveOneWaterAndOneSky() throws IOException {
        var looks = looks(SWAMPS);
        near(looks, "water_color", 38);
        // from the cypresses' dusk to the mangroves' daylight; their fog likewise
        near(looks, "sky_color", 90);
        near(looks, "fog_color", 92);
        near(looks, "foliage_color", 46);
        near(looks, "grass_color", 50);
        // dark, and more blue than green or green than blue by hardly anything: never cyan
        for (var e : looks.entrySet()) {
            int c = e.getValue().get("water_color").getAsInt(), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            assertTrue(g < 100 && b < 105 && Math.max(g, b) - r < 50, e.getKey() + " has water " + Integer.toHexString(c));
        }
    }

    @Test
    void theTreesOfOneSwampStandInTheNext() throws IOException {
        assertTrue(features("minecraft:swamp").containsAll(Set.of("stray_cypresses", "stray_willows", "swamp_oaks")));
        assertTrue(features("esoterra_depths:reed_marsh").containsAll(Set.of("stray_crooked_cypresses", "stray_willows")));
        assertTrue(features("esoterra_depths:mistfens").containsAll(Set.of("stray_crooked_cypresses", "fen_willows")));
        // the oaks wear the cypresses' moss, none of them vanilla's vines
        for (String tree : new String[]{"swamp_oak", "old_swamp_oak", "fen_willow", "cypress"}) {
            String made = data("worldgen/configured_feature/tree/" + tree).toString();
            assertTrue(made.contains("hanging_moss") && made.contains("moss_cover") && !made.contains("leave_vine"), tree);
        }
    }

    private static void near(Map<String, JsonObject> looks, String colour, double most) {
        for (var a : looks.entrySet()) for (var b : looks.entrySet()) {
            double apart = apart(a.getValue().get(colour).getAsInt(), b.getValue().get(colour).getAsInt());
            assertTrue(apart <= most, colour + " of " + a.getKey() + " and " + b.getKey() + " are " + Math.round(apart) + " apart");
        }
    }

    private static double apart(int a, int b) {
        return Math.sqrt(Math.pow((a >> 16 & 255) - (b >> 16 & 255), 2) + Math.pow((a >> 8 & 255) - (b >> 8 & 255), 2) + Math.pow((a & 255) - (b & 255), 2));
    }

    /** What each land's colours are: its own biome's, or what a modifier gives Minecraft's. */
    private static Map<String, JsonObject> looks(List<String> lands) throws IOException {
        Map<String, JsonObject> looks = new LinkedHashMap<>();
        for (String land : lands) {
            String name = land.substring(land.indexOf(':') + 1);
            if (land.startsWith(MOD)) looks.put(name, data("worldgen/biome/" + name).getAsJsonObject("effects"));
            else for (String family : new String[]{"dry", "wet"}) {
                Path file = path("forge/biome_modifier/" + family + "_looks_" + name);
                if (Files.exists(file)) looks.put(name, read(file));
            }
            assertTrue(looks.containsKey(name), land);
        }
        return looks;
    }

    private static Set<String> features(String land) throws IOException {
        Set<String> all = new TreeSet<>();
        for (JsonElement e : data("forge/biome_modifier/temperate_lands").getAsJsonArray("lands")) {
            if (!e.getAsJsonObject().get("biomes").toString().equals("\"" + land + "\"")) continue;
            for (var step : e.getAsJsonObject().getAsJsonObject("features").entrySet())
                for (String f : strings(step.getValue().getAsJsonArray())) all.add(f.substring(f.lastIndexOf('/') + 1));
        }
        assertFalse(all.isEmpty(), land);
        return all;
    }

    private static Set<String> strings(Iterable<JsonElement> list) {
        Set<String> all = new TreeSet<>();
        list.forEach(e -> all.add(e.getAsString()));
        return all;
    }

    private static Path path(String of) { return Path.of("src/main/resources/data/esoterra_depths", of + ".json"); }

    private static JsonObject data(String of) throws IOException { return read(path(of)); }

    private static JsonObject read(Path file) throws IOException { return JsonParser.parseString(Files.readString(file)).getAsJsonObject(); }
}
