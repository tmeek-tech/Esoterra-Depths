package com.explorationremix.world.nether;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.explorationremix.config.ERConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Nether's quartz veins in crimsite (0.33.3; Taran, 2026-12-02: "Can you have nether quartz generate in veins in the
 * nether with crimsite?") in netherrack alone, with no layered stone bands left in the Nether (0.33.9: "Can you actually
 * just remove the layered stone bands? The crimsite and nether quartz veins look good but can you have them only
 * replace netherack?"): {@link NetherQuartzVeins}, its pass and the modifier that takes the bands out.
 */
class NetherQuartzVeinsTest {
    private static final Path DATA = Path.of("src/main/resources/data/explorationremix");
    private static final long SEED = 8675309L;
    /** Amplified Nether's rows (min_y 0, height 256), as in Taran's pack. */
    private static final int FLOOR = 0, DEPTH = 256;

    private static JsonObject json(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    @Test
    void veinsOncePerNetherChunk() throws IOException {
        // its own modifier adds the pass to every Nether biome at underground_ores, with no placement
        JsonObject mod = json(DATA.resolve("forge/biome_modifier/nether_quartz_veins.json"));
        assertEquals("forge:add_features", mod.get("type").getAsString());
        assertEquals("#minecraft:is_nether", mod.get("biomes").getAsString());
        assertEquals("underground_ores", mod.get("step").getAsString());
        JsonArray features = mod.getAsJsonArray("features");
        assertEquals(1, features.size());
        assertEquals("explorationremix:nether/quartz_veins", features.get(0).getAsString());
        assertEquals(0, json(DATA.resolve("worldgen/placed_feature/nether/quartz_veins.json")).getAsJsonArray("placement").size());
        assertEquals("explorationremix:nether_quartz_veins",
                json(DATA.resolve("worldgen/configured_feature/nether/quartz_veins.json")).get("type").getAsString());
        assertEquals("explorationremix:nether_veins", json(DATA.resolve("forge/biome_modifier/nether_veins.json")).get("type").getAsString());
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
    void inNoBiomeFileOfTheMod() throws IOException {
        // only the biome modifier adds it, so every Nether biome holds it in one order (no feature order cycle)
        try (Stream<Path> biomes = Files.list(DATA.resolve("worldgen/biome"))) {
            for (Path b : (Iterable<Path>) biomes::iterator) assertFalse(Files.readString(b).contains("nether/quartz_veins"), b.toString());
        }
    }

    @Test
    void aVeinCutsNetherrackAlone() throws IOException {
        // the basalt deltas' basalt and blackstone, nylium, soul sand and soul soil stay whole
        JsonObject tag = json(DATA.resolve("tags/blocks/nether_vein_host.json"));
        assertFalse(tag.get("replace").getAsBoolean());
        JsonArray values = tag.getAsJsonArray("values");
        assertEquals(1, values.size());
        assertEquals("minecraft:netherrack", values.get(0).getAsString());
    }

    @Test
    void createsBandsAndTheScatteredQuartzMakeRoom() {
        // the modifier's own test: "bands" takes Create's Nether bands out, "quartz" vanilla's scattered quartz
        assertTrue(NetherVeinsModifier.removed(new ResourceLocation("create", "striated_ores_nether"), true, false));
        assertFalse(NetherVeinsModifier.removed(new ResourceLocation("create", "striated_ores_nether"), false, true));
        assertTrue(NetherVeinsModifier.removed(new ResourceLocation("minecraft", "ore_quartz_nether"), false, true));
        assertTrue(NetherVeinsModifier.removed(new ResourceLocation("minecraft", "ore_quartz_deltas"), false, true));
        assertFalse(NetherVeinsModifier.removed(new ResourceLocation("minecraft", "ore_quartz_nether"), true, false));
        // the rest of the Nether's ores and Create's overworld bands stay
        for (String[] keep : new String[][]{{"minecraft", "ore_gold_nether"}, {"minecraft", "ore_debris_small"}, {"create", "striated_ores_overworld"}})
            assertFalse(NetherVeinsModifier.removed(new ResourceLocation(keep[0], keep[1]), true, true), keep[1]);
    }

    private static Object defaultOf(UnmodifiableConfig spec, String path) {
        return ((ForgeConfigSpec.ValueSpec) spec.get(path)).getDefault();
    }

    @Test
    void noBandsAndVeinsAloneByDefault() {
        // Create's bands stay out unless asked for, under a key of their own: 0.33.3's "bands" (the mod's lenses, on by
        // default) is gone, so Forge drops it from a player's file and an old "bands = true" brings nothing back
        UnmodifiableConfig spec = ERConfig.SPEC.getSpec();
        assertEquals(false, defaultOf(spec, "nether.createBands"));
        assertEquals(true, defaultOf(spec, "nether.quartzVeins"));
        assertEquals(false, defaultOf(spec, "nether.quartzScatter"));
        assertNull(spec.get("nether.bands"));
    }

    @Test
    void veinsKeepOffTheFloorAndRoof() {
        NetherQuartzVeins v = new NetherQuartzVeins(SEED, FLOOR, DEPTH);
        assertEquals(FLOOR + NetherQuartzVeins.MARGIN, v.lowest());
        assertEquals(FLOOR + DEPTH - 1 - NetherQuartzVeins.MARGIN, v.highest());
        int[] n = new int[1];
        for (int cx = 0; cx < 4; cx++)
            for (int cz = 0; cz < 4; cz++)
                v.chunk(cx, cz, (x, y, z, part) -> {
                    assertTrue(y >= v.lowest() && y <= v.highest(), "row " + y);
                    n[0]++;
                });
        assertTrue(n[0] > 0);
    }

    @Test
    void aVeinIsAboutAPercentOfTheRowsAndATenthToAThirdQuartz() {
        // vanilla's copper and iron veins fill about half a percent of the rows they run in, these (half as thick again,
        // RIBBON) about twice that; quartz is a tenth of a vein at a stretch's edge up to three tenths deep in it (the
        // card: as vanilla's veins), and no quartz blocks (the card: none)
        NetherQuartzVeins v = new NetherQuartzVeins(SEED, FLOOR, DEPTH);
        long[] n = new long[NetherQuartzVeins.Part.values().length];
        for (int cx = -8; cx < 8; cx++)
            for (int cz = -8; cz < 8; cz++)
                v.chunk(cx, cz, (x, y, z, part) -> {
                    assertTrue((x >> 4) >= -8 && (x >> 4) < 8 && (z >> 4) >= -8 && (z >> 4) < 8, "outside its chunks");
                    n[part.ordinal()]++;
                });
        long vein = n[0] + n[1] + n[2];
        double share = vein / (256.0 * 256.0 * (v.highest() - v.lowest() + 1));
        assertTrue(share > 0.006 && share < 0.025, "vein share " + share);
        double ore = n[NetherQuartzVeins.Part.ORE.ordinal()] / (double) vein;
        assertTrue(ore > 0.08 && ore < 0.3, "quartz share " + ore);
        assertEquals(0, n[NetherQuartzVeins.Part.BLOCK.ordinal()]);
        assertEquals(0.12, NetherQuartzVeins.RIBBON, 1e-12);
        assertEquals(0.0F, NetherQuartzVeins.BLOCK_CHANCE);
    }

    @Test
    void aChunkLaysOnlyItsOwnBlocksAndTheSameEveryTime() {
        NetherQuartzVeins v = new NetherQuartzVeins(SEED, FLOOR, DEPTH);
        List<long[]> first = new ArrayList<>(), again = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) {
            List<long[]> into = pass == 0 ? first : again;
            for (int cx = 2; cx < 6; cx++)
                for (int cz = -3; cz < 1; cz++) {
                    int ox = cx, oz = cz;
                    v.chunk(cx, cz, (x, y, z, part) -> {
                        assertEquals(ox, x >> 4);
                        assertEquals(oz, z >> 4);
                        into.add(new long[]{x, y, z, part.ordinal()});
                    });
                }
        }
        assertEquals(first.size(), again.size());
        for (int i = 0; i < first.size(); i++) assertTrue(Arrays.equals(first.get(i), again.get(i)));
    }
}
