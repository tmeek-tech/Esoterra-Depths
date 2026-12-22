package com.explorationremix.world.feature;

import com.explorationremix.world.feature.GlowGardens.Growth;
import com.explorationremix.world.feature.GlowGardens.Rock;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static com.explorationremix.world.feature.GlowGardens.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The Blue Reaches' glow gardens (0.43.2; Taran, 2026-12-22: "Place patches of the glowing plants in places where they
 * complement the terrain", "Have sapphire only generate near water or in its geodes", "Fix the floating plants and blue
 * lichen"), planned over a made-up cavern that repeats every 64 blocks: a floor with a pond in it, a pillar, a terrace
 * with a sheer edge, a cliff of narrow steps, an overhang and a bridge. Every growth has its footing, sapphire keeps to
 * the water, the gardens keep to the ponds, walls and lips, and nothing hangs from the bridge. And the data: no feature
 * but the geodes' places sapphire, and the features that strewed the rift with plants are gone.
 */
class GlowGardensTest {
    private static final Path DATA = Path.of("src/main/resources/data/esoterra_depths/worldgen");
    private static final int ROWS = 48, FLOOR = 10, ROOF = 40, CELL = 64;

    // ------------------------------------------------------------------------------------------ the made-up cavern
    private static byte kind(int x, int y, int z) {
        int a = Math.floorMod(x, CELL), c = Math.floorMod(z, CELL);
        if (y < 3 || y > ROOF + 4) return SOLID;
        double pond = Math.hypot(a - 14, c - 14);
        if (pond < 6 && y < FLOOR && y >= FLOOR - 2) return WATER;
        // the pillar, and the terrace whose edge drops sheer to the floor
        if (a >= 44 && a < 56 && c >= 6 && c < 18) return ROCK;
        if (c >= 40 && c < 56 && a < 30) return y < FLOOR + 9 ? ROCK : y > ROOF ? ROCK : OPEN;
        // a cliff of steps a block wide and three tall, up against a wall of its own
        if (a >= 40 && a < 52 && c >= 36 && c < 60) {
            int step = Math.min(8, a - 40);
            return y < FLOOR + 3 * step ? ROCK : y > ROOF ? ROCK : OPEN;
        }
        // an overhang over the pond's side, and the bridge, high over the open floor
        if (y >= 26 && y < 30 && a < 26 && c >= 6 && c < 22) return ROCK;
        if (bridge(x, y, z)) return ROCK;
        // a slab at the pillar's foot
        if (y == FLOOR && a == 43 && c >= 6 && c < 18) return SLAB;
        return y < FLOOR || y > ROOF ? ROCK : OPEN;
    }

    private static boolean bridge(int x, int y, int z) {
        int a = Math.floorMod(x, CELL), c = Math.floorMod(z, CELL);
        return y >= 24 && y < 27 && c >= 26 && c < 31 && a >= 30;
    }

    /** The rift's biome ends at x = 0 in one world in the test; everywhere else it goes on. */
    private record Grown(Growth what, int x, int y, int z, int with) {}

    private static List<Grown> grow(long seed, int cx, int cz, GlowGardens.Rift rift) {
        Rock r = new Rock(cx * 16, 0, cz * 16, ROWS);
        for (int x = cx * 16 - REACH; x < cx * 16 + 16 + REACH; x++) for (int z = cz * 16 - REACH; z < cz * 16 + 16 + REACH; z++)
            for (int y = 0; y < ROWS; y++) r.set(x, y, z, kind(x, y, z));
        List<Grown> out = new ArrayList<>();
        GlowGardens.plan(r, seed, rift, (what, x, y, z, with) -> out.add(new Grown(what, x, y, z, with)));
        return out;
    }

    private static final GlowGardens.Rift ALL = new GlowGardens.Rift() {
        @Override
        public boolean at(int x, int y, int z) { return true; }

        @Override
        public boolean bridge(int x, int y, int z) { return GlowGardensTest.bridge(x, y, z); }
    };

    private static final int CELLS = 6;
    private static final List<Grown> GROWN = new ArrayList<>();

    @BeforeAll
    static void growTheCavern() {
        for (int cx = 0; cx < 4 * CELLS; cx++) for (int cz = 0; cz < 4 * CELLS; cz++) GROWN.addAll(grow(8675309L, cx, cz, ALL));
    }

    private static boolean plant(Growth g) { return g == Growth.MUSHROOM || g == Growth.GLOWBELL || g == Growth.PAGODA; }

    private static boolean crystal(Growth g) { return g.ordinal() >= Growth.SMALL_BUD.ordinal(); }

    @Test
    void everythingHasItsFooting() {
        Set<Long> taken = new HashSet<>();
        int[] count = new int[Growth.values().length];
        for (Grown g : GROWN) {
            count[g.what.ordinal()]++;
            int tall = g.what == Growth.VINE ? g.with : g.what == Growth.PAGODA ? 2 : 1, up = g.what == Growth.VINE ? -1 : 1;
            for (int k = 0; k < tall; k++) {
                int y = g.y + k * up;
                byte here = kind(g.x, y, g.z);
                assertTrue(here == OPEN || crystal(g.what) && here == WATER, g + " grows where there is no room");
                assertTrue(taken.add(((long) g.x << 40) ^ ((long) y << 32) ^ g.z), g + " grows on something else");
            }
            if (plant(g.what)) {
                byte under = kind(g.x, g.y - 1, g.z);
                assertTrue(under == ROCK || under == SLAB, g + " stands on nothing");
            } else if (g.what == Growth.VINE) {
                assertEquals(ROCK, kind(g.x, g.y + 1, g.z), g + " hangs from nothing");
                assertNotEquals(OPEN, kind(g.x, FLOOR - 1, g.z));
                assertTrue(g.y - g.with + 1 > FLOOR, g + " reaches the floor");
            } else if (g.what == Growth.LICHEN) {
                assertNotEquals(0, g.with, g + " covers no face");
                for (int d = 0; d < 6; d++)
                    if ((g.with & 1 << d) != 0) assertEquals(ROCK, kind(g.x + DX[d], g.y + DY[d], g.z + DZ[d]), g + " covers a face with no rock");
            } else {
                int d = g.with ^ 1;   // it points away from its rock
                assertEquals(ROCK, kind(g.x + DX[d], g.y + DY[d], g.z + DZ[d]), g + " grows out of nothing");
            }
        }
        for (Growth g : Growth.values()) assertTrue(count[g.ordinal()] > 20, "hardly any " + g + ": " + count[g.ordinal()]);
    }

    /** Taran: "Have sapphire only generate near water": the pond's water, a bank's few blocks from it, and nowhere else. */
    @Test
    void sapphireKeepsToTheWater() {
        for (Grown g : GROWN) {
            if (!crystal(g.what)) continue;
            int near = 99;
            for (int dx = -3; dx <= 3; dx++) for (int dy = -3; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++)
                if (kind(g.x + dx, g.y + dy, g.z + dz) == WATER) near = Math.min(near, Math.abs(dx) + Math.abs(dy) + Math.abs(dz));
            assertTrue(near <= CRYSTAL_REACH, g + " lies " + near + " blocks from the water");
        }
    }

    /** The gardens lie by the water, at the walls' feet and on the lips; the open floor is mostly bare, the cliff's steps all but. */
    @Test
    void gardensFollowTheTerrain() {
        // the spots of each kind of place in one cell of the cavern, and the plants on them
        int[] spots = new int[5], plants = new int[5];
        for (int x = 0; x < CELL; x++) for (int z = 0; z < CELL; z++) for (int y = FLOOR; y < ROOF; y++)
            if (kind(x, y, z) == OPEN && (kind(x, y - 1, z) == ROCK || kind(x, y - 1, z) == SLAB)) spots[place(x, y, z)] += CELLS * CELLS;
        for (Grown g : GROWN) if (plant(g.what)) plants[place(g.x, g.y, g.z)]++;
        double[] share = new double[5];
        for (int i = 0; i < 5; i++) share[i] = plants[i] / (double) spots[i];
        String all = String.format("bank %.3f, wall %.3f, lip %.3f, open %.3f, cliff %.3f", share[BANK], share[WALL], share[LIPS], share[BARE], share[STEPS]);
        for (int i : new int[]{BANK, WALL, LIPS}) {
            assertTrue(share[i] > 0.05, "few plants there: " + all);
            assertTrue(share[i] > 2 * share[BARE], "hardly more plants there than on the open floor: " + all);
        }
        assertTrue(share[STEPS] < 0.25 * share[LIPS], "plants all over the cliff: " + all);
    }

    private static final int BANK = 0, WALL = 1, LIPS = 2, BARE = 3, STEPS = 4;

    /** The kind of place a floor spot is: on the cliff's steps, within three blocks of water, by a wall, on a lip, or open floor. */
    private static int place(int x, int y, int z) {
        int a = Math.floorMod(x, CELL), c = Math.floorMod(z, CELL);
        if (a > 40 && a < 48 && c >= 36 && c < 60) return STEPS;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (kind(x + dx, y - 1, z + dz) == WATER) return BANK;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (kind(x + dx, y + 1, z + dz) == ROCK) return WALL;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (kind(x + dx, y - 3, z + dz) == OPEN) return LIPS;
        return BARE;
    }

    /** Taran's rule of 0.33.5 and 0.33.7: no long vines under the bridges. */
    @Test
    void noVineHangsFromABridge() {
        int elsewhere = 0;
        for (Grown g : GROWN) {
            if (g.what != Growth.VINE) continue;
            assertFalse(bridge(g.x, g.y + 1, g.z), g + " hangs from the bridge");
            elsewhere++;
        }
        assertTrue(elsewhere > 50, "only " + elsewhere + " vines");
    }

    /** A chunk grows only its own blocks, the same ones each time, and only the rift's. */
    @Test
    void aChunkKeepsToItself() {
        GlowGardens.Rift half = (x, y, z) -> x < 40;
        for (int cx = 0; cx < 4; cx++) for (int cz = 0; cz < 4; cz++) {
            List<Grown> once = grow(4L, cx, cz, half);
            assertEquals(once, grow(4L, cx, cz, half));
            for (Grown g : once) {
                assertTrue(g.x >> 4 == cx && g.z >> 4 == cz, g + " is another chunk's");
                assertTrue(g.x < 40, g + " is outside the rift");
            }
        }
    }

    /** The data: sapphire comes from the geodes' own features (and these gardens), and nothing else strews the rift's plants. */
    @Test
    void onlyTheGeodesAndTheGardensGrowSapphire() throws IOException {
        try (Stream<Path> files = Files.walk(DATA.resolve("configured_feature"))) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".json"))::iterator) {
                if (p.getParent().endsWith("asurine_geodes")) continue;
                String text = Files.readString(p);
                for (String size : new String[]{"small_sapphire_bud", "medium_sapphire_bud", "large_sapphire_bud", "sapphire_cluster"})
                    assertFalse(text.contains(size), p + " places sapphire away from the water and the geodes");
            }
        }
        List<String> rift = new ArrayList<>();
        JsonArray steps = JsonParser.parseString(Files.readString(DATA.resolve("biome/deep_blue_rift.json"))).getAsJsonObject().getAsJsonArray("features");
        for (JsonElement step : steps) for (JsonElement f : step.getAsJsonArray()) rift.add(f.getAsString());
        int gardens = rift.indexOf("esoterra_depths:deep_blue_rift/glow_gardens");
        assertTrue(gardens > rift.indexOf("esoterra_depths:open_way") && rift.contains("esoterra_depths:open_way"), "planted before the ways are dug: " + rift);
        assertTrue(gardens < rift.indexOf("esoterra_depths:fireflies"), "planted after the fireflies look for glowbells: " + rift);
        for (String id : rift) {
            if (!id.startsWith("esoterra_depths:deep_blue_rift/")) continue;
            String text = Files.readString(DATA.resolve("configured_feature/" + id.substring("esoterra_depths:".length()) + ".json"));
            for (String plant : new String[]{"blue_glow_mushroom", "glowbell", "pagoda_fungus"})
                assertFalse(text.contains(plant), id + " strews " + plant);
        }
    }
}
