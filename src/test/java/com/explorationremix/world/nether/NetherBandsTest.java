package com.explorationremix.world.nether;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.explorationremix.config.ERConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No layered stone bands in the Nether (0.33.9; Taran, 2026-12-02: "Can you actually just remove the layered stone
 * bands?"), and no quartz veins of the mod's own: they moved to Progression Remix in 0.36.2 (Taran, 2026-12-03: "Can you
 * move the nether quartz veins to the Progression Remix mod and add crimsite nether quartz?"), which draws them and takes
 * vanilla's scattered quartz out, so this mod leaves the scattered quartz alone.
 */
class NetherBandsTest {
    private static final Path DATA = Path.of("src/main/resources/data/explorationremix");

    private static JsonObject json(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    @Test
    void createsBandsOutOfTheNether() throws IOException {
        // the modifier, under its own name since 0.36.2, takes Create's Nether bands out
        assertEquals("explorationremix:nether_bands", json(DATA.resolve("forge/biome_modifier/nether_bands.json")).get("type").getAsString());
        assertTrue(NetherBandsModifier.removed(new ResourceLocation("create", "striated_ores_nether")));
        // and nothing else: vanilla's scattered quartz is Progression Remix's to take out, the rest of the Nether's ores
        // and Create's overworld bands stay
        for (String[] keep : new String[][]{{"minecraft", "ore_quartz_nether"}, {"minecraft", "ore_quartz_deltas"},
                {"minecraft", "ore_gold_nether"}, {"minecraft", "ore_debris_small"}, {"create", "striated_ores_overworld"}})
            assertFalse(NetherBandsModifier.removed(new ResourceLocation(keep[0], keep[1])), keep[1]);
    }

    @Test
    void noStoneBandsLeft() {
        // 0.33.3's big lenses of bands and the modifier file that added them with the veins are gone
        assertFalse(Files.exists(DATA.resolve("worldgen/configured_feature/nether/stone_bands.json")));
        assertFalse(Files.exists(DATA.resolve("worldgen/placed_feature/nether/stone_bands.json")));
        assertFalse(Files.exists(DATA.resolve("forge/biome_modifier/nether_rock.json")));
        assertFalse(Files.exists(Path.of("src/main/java/com/explorationremix/world/nether/NetherBands.java")));
    }

    @Test
    void theQuartzVeinsAreProgressionRemixs() throws IOException {
        // no vein feature, modifier, rock tag or old modifier file of this mod's, so the veins are never drawn twice
        assertFalse(Files.exists(DATA.resolve("worldgen/configured_feature/nether/quartz_veins.json")));
        assertFalse(Files.exists(DATA.resolve("worldgen/placed_feature/nether/quartz_veins.json")));
        assertFalse(Files.exists(DATA.resolve("forge/biome_modifier/nether_quartz_veins.json")));
        assertFalse(Files.exists(DATA.resolve("forge/biome_modifier/nether_veins.json")));
        assertFalse(Files.exists(DATA.resolve("tags/blocks/nether_vein_host.json")));
        assertFalse(Files.exists(Path.of("src/main/java/com/explorationremix/world/nether/NetherQuartzVeins.java")));
        assertFalse(Files.exists(Path.of("src/main/java/com/explorationremix/world/nether/NetherQuartzVeinsFeature.java")));
        try (Stream<Path> modifiers = Files.list(DATA.resolve("forge/biome_modifier"))) {
            for (Path m : (Iterable<Path>) modifiers::iterator) {
                String text = Files.readString(m);
                assertFalse(text.contains("ore_quartz") || text.contains("nether_quartz"), m + " should leave the Nether's quartz to Progression Remix");
            }
        }
    }

    private static Object defaultOf(UnmodifiableConfig spec, String path) {
        return ((ForgeConfigSpec.ValueSpec) spec.get(path)).getDefault();
    }

    @Test
    void noBandsByDefaultAndNoQuartzKeys() {
        // Create's bands stay out unless asked for, under a key of their own: 0.33.3's "bands" (the mod's lenses, on by
        // default) is gone, so Forge drops it from a player's file and an old "bands = true" brings nothing back; the
        // veins' keys went with them to Progression Remix, which has none
        UnmodifiableConfig spec = ERConfig.SPEC.getSpec();
        assertEquals(false, defaultOf(spec, "nether.createBands"));
        assertNull(spec.get("nether.bands"));
        assertNull(spec.get("nether.quartzVeins"));
        assertNull(spec.get("nether.quartzScatter"));
    }
}
