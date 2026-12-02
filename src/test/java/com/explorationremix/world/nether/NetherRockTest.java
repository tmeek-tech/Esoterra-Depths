package com.explorationremix.world.nether;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Nether's stone bands and quartz veins (0.33.3; Taran, 2026-12-02: "Can you have nether quartz generate in veins in
 * the nether with crimsite? Also scale up and tweak Create's banded veins to make them look good." and "I meant
 * Create's layered stone bands in the nether."): {@link NetherBands}, {@link NetherQuartzVeins} and their passes.
 */
class NetherRockTest {
    private static final Path DATA = Path.of("src/main/resources/data/explorationremix");
    private static final long SEED = 8675309L;
    /** Amplified Nether's rows (min_y 0, height 256), as in Taran's pack. */
    private static final int FLOOR = 0, DEPTH = 256;

    private static JsonObject json(Path p) throws IOException {
        return JsonParser.parseString(Files.readString(p)).getAsJsonObject();
    }

    @Test
    void bandsThenVeinsOncePerChunk() throws IOException {
        // one modifier adds both, bands first so a vein cuts through them, at underground_ores, with no placement
        JsonObject mod = json(DATA.resolve("forge/biome_modifier/nether_rock.json"));
        assertEquals("forge:add_features", mod.get("type").getAsString());
        assertEquals("#minecraft:is_nether", mod.get("biomes").getAsString());
        assertEquals("underground_ores", mod.get("step").getAsString());
        JsonArray features = mod.getAsJsonArray("features");
        assertEquals(2, features.size());
        assertEquals("explorationremix:nether/stone_bands", features.get(0).getAsString());
        assertEquals("explorationremix:nether/quartz_veins", features.get(1).getAsString());
        String[][] passes = {{"stone_bands", "explorationremix:nether_bands"}, {"quartz_veins", "explorationremix:nether_quartz_veins"}};
        for (String[] p : passes) {
            assertEquals(0, json(DATA.resolve("worldgen/placed_feature/nether/" + p[0] + ".json")).getAsJsonArray("placement").size(), p[0]);
            assertEquals(p[1], json(DATA.resolve("worldgen/configured_feature/nether/" + p[0] + ".json")).get("type").getAsString(), p[0]);
        }
        assertEquals("explorationremix:nether_veins", json(DATA.resolve("forge/biome_modifier/nether_veins.json")).get("type").getAsString());
    }

    @Test
    void inNoBiomeFileOfTheMod() throws IOException {
        // only the biome modifier adds them, so every Nether biome holds them in one order (no feature order cycle)
        try (Stream<Path> biomes = Files.list(DATA.resolve("worldgen/biome"))) {
            for (Path b : (Iterable<Path>) biomes::iterator) {
                String s = Files.readString(b);
                assertFalse(s.contains("nether/stone_bands") || s.contains("nether/quartz_veins"), b.toString());
            }
        }
    }

    @Test
    void aVeinCutsTheBandsRockButNeverTheirSoils() throws IOException {
        JsonArray values = json(DATA.resolve("tags/blocks/nether_vein_host.json")).getAsJsonArray("values");
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < values.size(); i++)
            ids.add(values.get(i).isJsonObject() ? values.get(i).getAsJsonObject().get("id").getAsString() : values.get(i).getAsString());
        assertTrue(ids.containsAll(List.of("#minecraft:base_stone_nether", "minecraft:smooth_basalt", "create:scoria", "create:scorchia")), ids.toString());
        for (String no : List.of("minecraft:soul_soil", "minecraft:soul_sand", "minecraft:magma_block", "minecraft:netherrack"))
            assertFalse(ids.contains(no), no);
    }

    private static ResourceLocation placed(String ns, String path) { return new ResourceLocation(ns, path); }

    @Test
    void createsBandsAndTheScatteredQuartzMakeRoom() {
        assertTrue(NetherVeinsModifier.removed(placed("create", "striated_ores_nether"), true, false));
        assertFalse(NetherVeinsModifier.removed(placed("create", "striated_ores_nether"), false, true));
        assertTrue(NetherVeinsModifier.removed(placed("minecraft", "ore_quartz_nether"), false, true));
        assertTrue(NetherVeinsModifier.removed(placed("minecraft", "ore_quartz_deltas"), false, true));
        assertFalse(NetherVeinsModifier.removed(placed("minecraft", "ore_quartz_nether"), true, false));
        // the rest of the Nether's ores and Create's overworld bands stay
        for (String[] keep : new String[][]{{"minecraft", "ore_gold_nether"}, {"minecraft", "ore_debris_small"}, {"create", "striated_ores_overworld"}})
            assertFalse(NetherVeinsModifier.removed(placed(keep[0], keep[1]), true, true), keep[1]);
    }

    @Test
    void onByDefaultWithoutTheScatter() {
        // the world config's nether section: bands and veins on, vanilla's scattered quartz off unless asked for
        com.electronwill.nightconfig.core.UnmodifiableConfig spec = com.explorationremix.config.ERConfig.SPEC.getSpec();
        assertEquals(true, ((net.minecraftforge.common.ForgeConfigSpec.ValueSpec) spec.get("nether.bands")).getDefault());
        assertEquals(true, ((net.minecraftforge.common.ForgeConfigSpec.ValueSpec) spec.get("nether.quartzVeins")).getDefault());
        assertEquals(false, ((net.minecraftforge.common.ForgeConfigSpec.ValueSpec) spec.get("nether.quartzScatter")).getDefault());
    }

    @Test
    void lensesAreBigAndKeepOffTheBedrock() {
        NetherBands b = new NetherBands(SEED, FLOOR, DEPTH);
        int n = 0;
        for (int cx = -3; cx <= 3; cx++)
            for (int cz = -3; cz <= 3; cz++)
                for (NetherBands.Formation f : b.cell(cx, cz)) {
                    n++;
                    assertTrue(2 * Math.max(f.ru, f.rv) >= 2 * NetherBands.RADIUS_MIN && 2 * Math.max(f.ru, f.rv) <= 2 * NetherBands.RADIUS_MAX, "across " + f.ru + " " + f.rv);
                    assertTrue(Math.min(f.ru, f.rv) >= NetherBands.RADIUS_MIN * NetherBands.OVAL_MIN - 1e-9, "oval " + f.ru + " " + f.rv);
                    assertTrue(f.half >= NetherBands.HALF_MIN && f.half <= NetherBands.HALF_MAX, "thick " + f.half);
                    assertTrue(f.bands() >= 6, "bands " + f.bands());
                    assertTrue(f.y >= FLOOR + NetherBands.MARGIN && f.y <= FLOOR + DEPTH - NetherBands.MARGIN, "middle " + f.y);
                }
        // two to a cell, now and then one where the second would meet the first
        assertTrue(n >= 49 * NetherBands.PER_CELL * 0.8, "lenses " + n);
    }

    @Test
    void aLensNeverReachesItsBox() {
        // the box bounds every block a lens lays: its six walls hold none, so no lens is cut flat by it
        NetherBands b = new NetherBands(SEED, FLOOR, DEPTH);
        for (int c = 0; c < 3; c++)
            for (NetherBands.Formation f : b.cell(c, -c)) {
                List<NetherBands.Formation> one = List.of(f);
                for (int x = f.minX; x <= f.maxX; x++)
                    for (int z = f.minZ; z <= f.maxZ; z++) {
                        assertNull(b.at(one, x, f.minY, z));
                        assertNull(b.at(one, x, f.maxY, z));
                    }
                for (int y = f.minY; y <= f.maxY; y++) {
                    for (int x = f.minX; x <= f.maxX; x++) {
                        assertNull(b.at(one, x, y, f.minZ));
                        assertNull(b.at(one, x, y, f.maxZ));
                    }
                    for (int z = f.minZ; z <= f.maxZ; z++) {
                        assertNull(b.at(one, f.minX, y, z));
                        assertNull(b.at(one, f.maxX, y, z));
                    }
                }
            }
    }

    @Test
    void aChunkSeesEveryLensThatReachesIt() {
        // NetherBandsFeature lays a chunk from near(chunk): every lens whose box touches the chunk must be in it
        NetherBands b = new NetherBands(SEED, FLOOR, DEPTH);
        List<NetherBands.Formation> all = new ArrayList<>();
        for (int cx = -3; cx <= 3; cx++)
            for (int cz = -3; cz <= 3; cz++) all.addAll(b.cell(cx, cz));
        for (int chx = -16; chx < 16; chx += 3)
            for (int chz = -16; chz < 16; chz += 3) {
                int x0 = chx << 4, z0 = chz << 4;
                List<NetherBands.Formation> near = b.near(chx, chz);
                for (NetherBands.Formation f : all) {
                    if (!f.touches(x0, z0, x0 + 15, z0 + 15)) continue;
                    assertTrue(near.stream().anyMatch(g -> g.x == f.x && g.y == f.y && g.z == f.z), "chunk " + chx + " " + chz);
                }
            }
    }

    @Test
    void lensesAreMostlyTheirOwnStone() {
        // scoria lenses mostly scoria, scorchia lenses mostly scorchia (as Create rolls them: its own rock every third band
        // or so, the thickest, so now and then a lens runs long without it), magma a thin seam of scorchia lenses only
        NetherBands b = new NetherBands(SEED, FLOOR, DEPTH);
        Map<NetherBands.Kind, Map<NetherBands.Rock, Integer>> byKind = new EnumMap<>(NetherBands.Kind.class);
        int lenses = 0;
        for (int cx = 0; cx < 2; cx++)
            for (int cz = 0; cz < 2; cz++)
                for (NetherBands.Formation f : b.cell(cx, cz)) {
                    Map<NetherBands.Rock, Integer> n = byKind.computeIfAbsent(f.kind, k -> new EnumMap<>(NetherBands.Rock.class));
                    List<NetherBands.Formation> one = List.of(f);
                    int total = 0;
                    for (int x = f.minX; x <= f.maxX; x += 2)
                        for (int y = f.minY; y <= f.maxY; y += 2)
                            for (int z = f.minZ; z <= f.maxZ; z += 2) {
                                NetherBands.Rock r = b.at(one, x, y, z);
                                if (r == null) continue;
                                n.merge(r, 1, Integer::sum);
                                total++;
                            }
                    lenses++;
                    // big: every second block of every second row and column, so about an eighth of the rock laid
                    assertTrue(total * 8 > 50_000, "rock " + total * 8);
                }
        assertTrue(lenses >= 6, "lenses " + lenses);
        assertEquals(2, byKind.size(), byKind.toString());
        for (Map.Entry<NetherBands.Kind, Map<NetherBands.Rock, Integer>> k : byKind.entrySet()) {
            Map<NetherBands.Rock, Integer> n = k.getValue();
            NetherBands.Rock own = k.getKey() == NetherBands.Kind.SCORIA ? NetherBands.Rock.SCORIA : NetherBands.Rock.SCORCHIA;
            int total = n.values().stream().mapToInt(Integer::intValue).sum();
            for (Map.Entry<NetherBands.Rock, Integer> e : n.entrySet())
                assertTrue(e.getValue() <= n.get(own), k.getKey() + ": " + n);
            assertTrue(n.get(own) > total * 0.35, k.getKey() + ": " + n);
            int magma = n.getOrDefault(NetherBands.Rock.MAGMA, 0);
            if (k.getKey() == NetherBands.Kind.SCORIA) assertEquals(0, magma, n.toString());
            else assertTrue(magma > 0 && magma <= total * 0.08, n.toString());
        }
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
    void aVeinIsAFewBlocksInAThousandAndATenthToAThirdQuartz() {
        // vanilla's copper and iron veins fill about half a percent of the rows they run in, these half as thick again about
        // twice that (RIBBON); quartz is a tenth of a vein
        // at a stretch's edge up to three tenths deep in it, and no quartz blocks unless a card asks for them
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
        for (int i = 0; i < first.size(); i++) assertTrue(java.util.Arrays.equals(first.get(i), again.get(i)));
    }
}
