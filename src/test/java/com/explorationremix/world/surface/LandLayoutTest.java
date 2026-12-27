package com.explorationremix.world.surface;

import com.explorationremix.world.surface.LandLayout.Air;
import com.explorationremix.world.surface.LandLayout.Chart;
import com.explorationremix.world.surface.LandLayout.Climb;
import com.explorationremix.world.surface.LandLayout.Drying;
import com.explorationremix.world.surface.LandLayout.Measure;
import com.explorationremix.world.surface.LandLayout.Place;
import com.explorationremix.world.surface.LandLayout.Ragged;
import com.explorationremix.world.surface.LandLayout.Rule;
import com.explorationremix.world.surface.LandLayout.Side;
import com.explorationremix.world.surface.LandLayout.Span;
import com.explorationremix.world.terrain.Perlin;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Which land lies where ({@link LandLayout}, 0.46.0), read from the chart the mod ships and laid over made-up climates: every
 * place gets a land under any air, hot land never lies beside snow nor desert beside jungle however the climate runs, the way
 * up a mountain is the way north, a hot climate dries out, and the same seed lays the same land every time. That no two lands
 * of the chart that clash can meet at all is checked where it is written (tools/surface_layout.py).
 */
class LandLayoutTest {
    private static final Map<String, FakeBiome> LANDS = new HashMap<>();
    private static LandLayout layout;

    private static FakeBiome land(String id) { return LANDS.computeIfAbsent(id.substring(id.indexOf(':') + 1), FakeBiome::new); }

    private static Span span(JsonObject o, String key) {
        if (!o.has(key)) return Span.ANY;
        JsonArray a = o.getAsJsonArray(key);
        return new Span(a.get(0).getAsDouble(), a.get(1).getAsDouble());
    }

    /** The shipped chart, by hand: a biome's codec needs the game's registries. */
    @BeforeAll
    static void readTheChart() throws IOException {
        JsonObject o;
        try (Reader r = new InputStreamReader(LandLayoutTest.class.getResourceAsStream(
                "/data/esoterra_depths/esoterra_depths/land_layout/overworld.json"), StandardCharsets.UTF_8)) {
            o = JsonParser.parseReader(r).getAsJsonObject();
        }
        List<Holder<Biome>> covers = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("covers")) covers.add(land(e.getAsString()));
        List<Rule> rules = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("rules")) {
            JsonObject r = e.getAsJsonObject();
            Set<Place> places = EnumSet.noneOf(Place.class);
            for (JsonElement p : r.getAsJsonArray("places")) places.add(Place.valueOf(p.getAsString().toUpperCase(Locale.ROOT)));
            rules.add(new Rule(places, span(r, "warm"), span(r, "cold"), span(r, "wet"), span(r, "rain"),
                    r.has("side") ? Side.valueOf(r.get("side").getAsString().toUpperCase(Locale.ROOT)) : Side.ANY, land(r.get("land").getAsString())));
        }
        JsonObject c = o.getAsJsonObject("climb"), d = o.getAsJsonObject("drying"), g = o.getAsJsonObject("ragged");
        layout = new LandLayout(HolderSet.direct(covers),
                new Climb(c.get("from").getAsDouble(), c.get("per_block").getAsDouble(), c.get("ease_from").getAsDouble(), c.get("ease").getAsDouble()),
                new Drying(d.get("from").getAsDouble(), d.get("to").getAsDouble(), d.get("most").getAsDouble(), d.get("fade").getAsDouble()),
                new Ragged(g.get("size").getAsDouble(), g.get("warm").getAsDouble(), g.get("wet").getAsDouble()), rules);
    }

    private static final Set<String> SNOW = Set.of("snowy_plains", "ice_spikes", "snowy_taiga", "grove", "snowy_slopes", "jagged_peaks", "frozen_peaks",
            "snow_cliffs", "snowy_beach", "frozen_river"),
            HOT = Set.of("desert", "rocky_desert", "sun_cliffs", "sand_river", "badlands", "eroded_badlands", "wooded_badlands", "red_cliffs", "red_river",
                    "thorn_scrub", "savanna", "savanna_plateau", "windswept_savanna", "jungle", "bamboo_jungle", "sparse_jungle", "mangrove_swamp", "fern_cliffs"),
            ARID = Set.of("desert", "rocky_desert", "badlands", "eroded_badlands", "red_cliffs", "red_river", "thorn_scrub"),
            JUNGLE = Set.of("jungle", "bamboo_jungle", "mangrove_swamp", "fern_cliffs", "jungle_river");

    private static String name(Holder<Biome> b) { return ((FakeBiome) b).name; }

    @Test
    void placesAreReadAsTheGamesTableHasThem() {
        assertEquals(Place.MUSHROOMS, Place.of(-1.1, 0, 0));
        assertEquals(Place.DEEP_SEA, Place.of(-0.6, 0, 0.3));
        assertEquals(Place.SEA, Place.of(-0.3, -0.9, 0.6));
        // a valley's river, its marsh far out on worn land, and the badlands' gorges on steep ground inland
        assertEquals(Place.RIVER, Place.of(0, 0, 0.01));
        assertEquals(Place.RIVER_FLATS, Place.of(0.1, 0.7, 0));
        assertEquals(Place.MESA, Place.of(0.2, -0.9, -0.02));
        // the coast: cliffs on steep ground, a beach on worn ground, on the rivers' side alone where the land is low
        assertEquals(Place.CLIFFS, Place.of(-0.15, -0.5, 0.1));
        assertEquals(Place.BEACH, Place.of(-0.15, 0.2, 0.1));
        assertEquals(Place.BEACH, Place.of(-0.15, 0.2, -0.3));
        assertEquals(Place.LOWLAND, Place.of(-0.15, 0.2, 0.3));
        assertEquals(Place.WINDY, Place.of(-0.15, 0.5, 0.3));
        // inland, from the foot of a mountain up to its peak, and down again past the crest
        assertEquals(Place.FOOT, Place.of(0.1, -0.9, 0.1));
        assertEquals(Place.SLOPE, Place.of(0.1, -0.9, 0.3));
        assertEquals(Place.PEAK, Place.of(0.1, -0.9, 0.65));
        assertEquals(Place.SLOPE, Place.of(0.1, -0.9, 0.95));
        assertEquals(Place.PLATEAU, Place.of(0.5, -0.3, 0.6));
        assertEquals(Place.CRAGS, Place.of(0.1, 0.5, 0.6));
        assertEquals(Place.FLATS, Place.of(0.1, 0.7, 0.1));
        assertEquals(Place.LOWLAND, Place.of(0.1, 0.7, 0.6));
        assertTrue(LandLayout.low(-0.3) && !LandLayout.low(0) && !LandLayout.low(0.3));
    }

    @Test
    void theWayUpIsTheWayNorthAndHotMountainsStayClear() {
        Chart chart = new Chart(layout, 5);
        Climb c = layout.climb();
        assertEquals(0.1, c.cold(0.1, 0));
        assertEquals(0.1, c.cold(0.1, c.from()), 1e-12);
        double last = 9;
        for (int h = 0; h <= 240; h += 8) {
            double cold = c.cold(0.0, h);
            assertTrue(cold <= last);
            last = cold;
            // the warmer the foot, the less of its warmth a mountain loses on the way up, and never so much that two places change over
            for (double w = -0.8; w < 0.8; w += 0.02) assertTrue(c.cold(w + 0.02, h) > c.cold(w, h), "at " + w + ", " + h + " up");
            for (double w = 0.3; w < 0.9; w += 0.05) assertFalse(SNOW.contains(name(chart.land(Place.PEAK, false, new Air(w, c.cold(w, h), -0.5, 0)))), "snow on a hot peak");
        }
        // a mild mountain goes from woods through firs to snow
        Set<String> up = new HashSet<>();
        for (int h = 0; h <= 230; h++) up.add(name(chart.land(Place.SLOPE, true, new Air(0, c.cold(0, h), 0.2, 0.2))));
        assertTrue(up.containsAll(Set.of("birch_forest", "taiga", "grove", "snowy_slopes")), "up a mild mountain: " + up);
    }

    @Test
    void aHotClimateDriesOut() {
        Drying d = layout.drying();
        for (double r = -0.8; r <= 0.8; r += 0.1) {
            assertEquals(r, d.wet(d.from(), r), 1e-12);
            assertTrue(d.wet(d.to(), r) < -0.4, "a wet land by the desert at " + r);
            double last = 9;
            for (double w = 0; w < 0.8; w += 0.01) {
                double wet = d.wet(w, r);
                assertTrue(wet <= last + 1e-12);
                last = wet;
            }
        }
    }

    @Test
    void measuresEaseFromOneValueToAnother() {
        Air a = new Air(0.5, 0.3, -0.2, 0.1);
        assertEquals(0.5, Measure.WARM.of(a));
        assertEquals(0.3, Measure.COLD.of(a));
        assertEquals(-0.2, Measure.WET.of(a));
        assertEquals(0.1, Measure.RAIN.of(a));
        assertEquals(0, Measure.WARM.way(a, 0.6, 0.8));
        assertEquals(1, Measure.WARM.way(a, 0.1, 0.4));
        assertEquals(0.5, Measure.WARM.way(a, 0.4, 0.6), 1e-9);
        assertEquals(0.5, Measure.WARM.way(a, 0.6, 0.4), 1e-9);
        assertEquals(1, Measure.WARM.way(a, 0.9, 0.7), "the way may lead down");
    }

    @Test
    void everyPlaceHasALandUnderAnyAir() {
        Chart chart = new Chart(layout, 1);
        Set<String> seen = new HashSet<>();
        for (Place p : Place.values()) {
            for (double warm = -1.2; warm <= 1.2; warm += 0.03) {
                for (double rain = -1.2; rain <= 1.2; rain += 0.05) {
                    double wet = layout.drying().wet(warm, rain);
                    for (int h = 0; h <= 250; h += 25) {
                        Air air = new Air(warm, layout.climb().cold(warm, h), wet, rain);
                        for (boolean low : new boolean[]{false, true}) {
                            Holder<Biome> b = chart.land(p, low, air);
                            assertNotNull(b, "no land for " + p + " under " + air);
                            seen.add(name(b));
                        }
                    }
                }
            }
        }
        Set<String> named = new HashSet<>();
        for (Rule r : layout.rules()) named.add(name(r.land()));
        assertEquals(named, seen, "a land of the chart that lies nowhere");
        for (Holder<Biome> b : layout.covers()) assertTrue(named.contains(name(b)), b + " is taken from the world and placed nowhere");
    }

    /** A made-up world: a climate and a relief that run into each other as they please, faster than the pack's do. */
    private record World(Perlin warmth, Perlin rain, Perlin relief, Perlin weird, Perlin worn, Perlin inland, Chart chart) {
        static World of(long seed) {
            return new World(new Perlin(seed), new Perlin(seed + 1), new Perlin(seed + 2), new Perlin(seed + 3), new Perlin(seed + 4), new Perlin(seed + 5), new Chart(layout, seed));
        }

        /** How high its ground lies: hills and mountains on the land of every climate. */
        double level(int x, int z) { return Math.max(0, 95 * relief.fbm2(x / 520.0, z / 520.0, 2) + 45); }

        Place place(int x, int z) {
            // the pack's mountains stand where its ground is little worn and far from the rivers
            double level = level(x, z), w = level > 90 ? 0.65 : level > 60 ? 0.45 : level > 6 ? 0.3 : 0.02;
            return Place.of(0.4 + 0.9 * inland.fbm2(x / 2600.0, z / 2600.0, 2), level > 60 ? -0.6 : 0.3 + 0.7 * worn.fbm2(x / 900.0, z / 900.0, 2), w);
        }

        String at(int x, int z) {
            Air air = chart.air(x, z, 1.5 * warmth.fbm2(x / 2200.0, z / 2200.0, 2), 1.5 * rain.fbm2(x / 1500.0, z / 1500.0, 2), level(x, z));
            return name(chart.land(place(x, z), LandLayout.low(weird.fbm2(x / 700.0, z / 700.0, 2)), air));
        }
    }

    @Test
    void snowKeepsAwayFromHotLandAndDesertFromJungle() {
        int hot = 0, snow = 0, arid = 0, jungle = 0;
        for (long seed = 1; seed <= 3; seed++) {
            World w = World.of(8675309L * seed);
            int n = 520, step = 12;
            String[][] map = new String[n][n];
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) map[i][j] = w.at(i * step, j * step);
            for (int i = 0; i + 1 < n; i++) {
                for (int j = 0; j + 1 < n; j++) {
                    String a = map[i][j];
                    if (HOT.contains(a)) hot++;
                    if (SNOW.contains(a)) snow++;
                    if (ARID.contains(a)) arid++;
                    if (JUNGLE.contains(a)) jungle++;
                    for (String b : new String[]{map[i + 1][j], map[i][j + 1]}) {
                        assertFalse(HOT.contains(a) && SNOW.contains(b) || SNOW.contains(a) && HOT.contains(b), a + " by " + b + " at " + i * step + " " + j * step);
                        assertFalse(ARID.contains(a) && JUNGLE.contains(b) || JUNGLE.contains(a) && ARID.contains(b), a + " by " + b + " at " + i * step + " " + j * step);
                    }
                }
            }
        }
        System.out.printf("made-up worlds: %d columns hot, %d under snow, %d arid, %d jungle%n", hot, snow, arid, jungle);
        assertTrue(hot > 20000 && snow > 20000 && arid > 5000 && jungle > 5000, "too little of each to tell");
    }

    @Test
    void theSameSeedLaysTheSameLandAndLinesRunRagged() {
        World a = World.of(77), b = World.of(77);
        for (int x = -3000; x < 3000; x += 61) assertEquals(a.at(x, 7 * x), b.at(x, 7 * x));
        // a line across an even climate strays, but no farther than told
        Chart chart = new Chart(layout, 9);
        double least = 9, most = -9;
        for (int x = 0; x < 4000; x += 5) {
            double warm = chart.air(x, 11, 0.2, 0, 0).warm();
            least = Math.min(least, warm);
            most = Math.max(most, warm);
        }
        assertTrue(most - least > 0.9 * layout.ragged().warm(), "a line as straight as a rule: " + least + " to " + most);
        assertTrue(most < 0.2 + layout.ragged().warm() && least > 0.2 - layout.ragged().warm());
    }
}
