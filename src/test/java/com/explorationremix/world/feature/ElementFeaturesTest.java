package com.explorationremix.world.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which biomes grow the element caves' minerals (0.47.0). (The Deep Gardens' Blacklight Caps are the vent field's own since 0.48.2: GardensKindsTest.) */
class ElementFeaturesTest {
    private static final Path BIOMES = Path.of("src/main/resources/data/esoterra_depths/worldgen/biome");

    @Test
    void eachGrowsInItsOwnBiomesAndNoOther() throws IOException {
        // (a feature runs for every chunk with one of its biomes in it or beside it, so the caves' edges have theirs)
        assertEquals(Set.of("kunzite_halls", "lepidolite_grotto", "pitchblende_hollows", "chromite_reefs", "nickel_falls", "cobalt_gardens"), biomesWith("element_caves"));
        assertEquals(Set.of(), biomesWith("blacklight_caps"));
    }

    private static Set<String> biomesWith(String feature) throws IOException {
        List<Path> files;
        try (Stream<Path> s = Files.list(BIOMES)) { files = s.toList(); }
        Set<String> out = new TreeSet<>();
        for (Path p : files)
            for (JsonElement step : JsonParser.parseString(Files.readString(p)).getAsJsonObject().getAsJsonArray("features")) for (JsonElement f : step.getAsJsonArray())
                if (f.getAsString().equals("esoterra_depths:" + feature)) out.add(p.getFileName().toString().replace(".json", ""));
        return out;
    }
}
