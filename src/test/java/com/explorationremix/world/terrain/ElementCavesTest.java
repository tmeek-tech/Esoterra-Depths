package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.ElementDecor.What;
import com.explorationremix.world.terrain.Net.Chamber;
import com.explorationremix.world.terrain.Net.Kind;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Blue Reaches' element caves (0.47.0; Taran, 2026-12-28: "Can you add the new cave biomes to Depths based around
 * elements? Focus on looks first, then gameplay and realism."): enough Kunzite Halls, Lepidolite Grottoes and Pitchblende
 * Hollows to find, each a biome lined with its own rock and joined to the ways, and everything that grows in them standing on
 * something and out of a walker's way.
 */
class ElementCavesTest {
    private static final Kind[] KINDS = {Kind.KUNZITE, Kind.MICA, Kind.PITCH};
    private static final int CELLS = 16;
    private static Terrain t;
    private static final Map<Kind, List<Chamber>> CAVES = new EnumMap<>(Kind.class);
    /** The first few caves of each kind as blocks, their decor laid. */
    private static final Map<Kind, List<CaveBox>> BOXES = new EnumMap<>(Kind.class);

    @BeforeAll
    static void planThem() {
        t = new Terrain(TerrainSettings.defaults(), -64, 12345L);
        for (Kind k : KINDS) {
            CAVES.put(k, new ArrayList<>());
            BOXES.put(k, new ArrayList<>());
        }
        for (int cx = -2; cx < 2; cx++) for (int cz = -2; cz < 2; cz++)
            for (Chamber c : t.network.network(Terrain.BLUE, cx, cz).ch) if (c.gem() && c.keep) CAVES.get(c.kind).add(c);
        for (Kind k : KINDS) for (Chamber c : CAVES.get(k).subList(0, Math.min(3, CAVES.get(k).size()))) {
            // whole chunks, a chunk to spare on each side
            int r = (int) Math.ceil(c.R()) + 4, x0 = Math.floorDiv((int) c.x - r, 16) * 16, z0 = Math.floorDiv((int) c.z - r, 16) * 16;
            int nx = Math.floorDiv((int) c.x + r, 16) * 16 + 16 - x0, nz = Math.floorDiv((int) c.z + r, 16) * 16 + 16 - z0;
            BOXES.get(k).add(new CaveBox(t, x0, (int) c.f0 - 14, z0, nx, (int) (c.h + 40), nz).decorate(false));
        }
    }

    @Test
    void mostCellsHoldOneOfEach() {
        for (Kind k : KINDS) {
            assertTrue(CAVES.get(k).size() >= 0.6 * CELLS, k + " in " + CAVES.get(k).size() + " of " + CELLS + " cells");
            for (Chamber c : CAVES.get(k)) assertTrue(c.deg > 0, k + " at " + (int) c.x + " " + (int) c.z + " has no way in");
        }
        // lithium's mica lies by its crystals, as in a real vein
        for (Chamber m : CAVES.get(Kind.MICA)) {
            double near = 1e9;
            for (Chamber h : CAVES.get(Kind.KUNZITE)) near = Math.min(near, Math.hypot(m.x - h.x, m.z - h.z) - m.R() - h.R());
            assertTrue(near < 40, "a grotto " + near + " blocks from the nearest Kunzite Hall");
        }
    }

    @Test
    void eachIsABiomeLinedWithItsOwnRock() {
        Map<Kind, DeepBiome> biomes = Map.of(Kind.KUNZITE, DeepBiome.KUNZITE_HALLS, Kind.MICA, DeepBiome.LEPIDOLITE_GROTTO, Kind.PITCH, DeepBiome.PITCHBLENDE_HOLLOWS);
        Map<Kind, Set<Rock>> own = Map.of(
                Kind.KUNZITE, EnumSet.of(Rock.CLEAVELANDITE, Rock.GRAPHIC_GRANITE, Rock.LEPIDOLITE, Rock.CALCITE),
                Kind.MICA, EnumSet.of(Rock.LEPIDOLITE, Rock.CLEAVELANDITE, Rock.GRAPHIC_GRANITE),
                Kind.PITCH, EnumSet.of(Rock.PITCHBLENDE, Rock.GUMMITE, Rock.TUFF, Rock.DEEPSLATE));
        // the stone each is known by, and how much of its walls that is
        Map<Kind, Rock> most = Map.of(Kind.KUNZITE, Rock.CLEAVELANDITE, Kind.MICA, Rock.LEPIDOLITE, Kind.PITCH, Rock.PITCHBLENDE);
        Map<Kind, Double> share = Map.of(Kind.KUNZITE, 0.45, Kind.MICA, 0.55, Kind.PITCH, 0.2);
        for (Kind k : KINDS) for (int i = 0; i < BOXES.get(k).size(); i++) {
            CaveBox b = BOXES.get(k).get(i);
            Chamber c = CAVES.get(k).get(i);
            int faces = 0, known = 0, inside = 0, named = 0;
            for (int x = b.v.x0 + 1; x < b.v.x0 + b.v.nx - 1; x++) for (int z = b.v.z0 + 1; z < b.v.z0 + b.v.nz - 1; z++) for (int y = b.v.y0 + 1; y < b.v.y0 + b.v.ny - 1; y++) {
                if (t.gemOf(x, y, z) != c) continue;
                double d = t.gemDepth(x, y, z);
                if (d < -3 && b.v.mat(x, y, z) == NoiseVox.AIR) {
                    inside++;
                    if (t.biomeAt(x, y, z) == biomes.get(k)) named++;
                }
                Rock r = d > 2 ? null : b.rock(x, y, z);
                if (r == null || b.v.mat(x + 1, y, z) == NoiseVox.ROCK && b.v.mat(x - 1, y, z) == NoiseVox.ROCK && b.v.mat(x, y + 1, z) == NoiseVox.ROCK
                        && b.v.mat(x, y - 1, z) == NoiseVox.ROCK && b.v.mat(x, y, z + 1) == NoiseVox.ROCK && b.v.mat(x, y, z - 1) == NoiseVox.ROCK) continue;
                faces++;
                if (r == most.get(k)) known++;
                assertTrue(own.get(k).contains(r), r + " in the wall of a " + k + " cave at " + x + " " + y + " " + z);
            }
            String where = k + " at " + (int) c.x + " " + (int) c.z + ": ";
            assertTrue(inside > 1000 && named > 0.97 * inside, where + biomes.get(k) + " at " + named + " of " + inside + " blocks inside");
            assertTrue(faces > 800 && known > share.get(k) * faces, where + most.get(k) + " on " + known + " of " + faces + " faces");
        }
    }

    @Test
    void everythingStandsOnSomethingAndOutOfTheWay() {
        Map<Kind, Map<What, Integer>> least = new EnumMap<>(Kind.class);
        least.put(Kind.KUNZITE, Map.of(What.KUNZITE_CRYSTAL, 700, What.HIDDENITE_CRYSTAL, 40, What.SPODUMENE_CRYSTAL, 60, What.KUNZITE, 60, What.LARGE_KUNZITE, 60, What.MEDIUM_KUNZITE, 60, What.SMALL_KUNZITE, 40));
        least.put(Kind.MICA, Map.of(What.MICA_BOOKS, 90, What.POLLUCITE, 200, What.LEPIDOLITE, 20));
        least.put(Kind.PITCH, Map.of(What.NEEDLES, 40, What.PLATES, 40, What.CRUST, 40, What.REACTOR, 100, What.CLAY, 30));
        for (Kind k : KINDS) for (int i = 0; i < BOXES.get(k).size(); i++) {
            CaveBox b = BOXES.get(k).get(i);
            Chamber c = CAVES.get(k).get(i);
            String where = k + " at " + (int) c.x + " " + (int) c.f0 + " " + (int) c.z + ": ";
            Map<What, Integer> n = b.count();
            for (Map.Entry<What, Integer> e : least.get(k).entrySet())
                assertTrue(n.getOrDefault(e.getKey(), 0) >= e.getValue(), where + "few " + e.getKey() + " in " + n);
            assertEquals("", b.footless(), where + "growing on nothing");
            int[] inWay = new int[1];
            StringBuilder some = new StringBuilder();
            b.each((x, y, z, w, d) -> {
                // the ore of the pool's bed lies under it, not on it
                if (CaveBox.GROWS.contains(w) || w == What.REACTOR || w == What.CLAY || !inTheWay(x, y, z)) return;
                if (inWay[0]++ < 4) some.append(' ').append(w).append(" at ").append(x).append(' ').append(y).append(' ').append(z);
            });
            assertEquals(0, inWay[0], where + "in the way:" + some);
        }
    }

    /**
     * About one hall in ninety lies right over a hollow, a storey above it. A column through both is the hall's rock up there
     * and the hollow's down below, and the hall has its great crystals (it had none while a column knew only one of them).
     */
    @Test
    void aHallOverAHollowIsStillAHall() {
        Terrain other = new Terrain(TerrainSettings.defaults(), -64, 9L);
        Chamber hall = null, hollow = null;
        for (Chamber c : other.network.network(Terrain.BLUE, -1, 2).ch) {
            if (c.keep && c.kind == Kind.KUNZITE) hall = c;
            if (c.keep && c.kind == Kind.PITCH) hollow = c;
        }
        assertTrue(hall != null && hollow != null && Math.hypot(hall.x - hollow.x, hall.z - hollow.z) < 0.6 * hollow.R() && hall.f0 > hollow.f0 + 30,
                "the plan has moved: take another cell with a hall over a hollow");
        int x = (int) hall.x, z = (int) hall.z, up = (int) hall.lakeY + 8, down = (int) hollow.lakeY + 8;
        assertSame(hall, other.gemOf(x, up, z));
        assertSame(hollow, other.gemOf(x, down, z));
        assertTrue(other.gemDepth(x, up, z) < -3 && other.gemDepth(x, down, z) < -3, "open in both");
        long great = GreatCrystals.of(other, hall).prisms.stream().filter(p -> p.len() >= 24).count();
        assertTrue(great >= 3, "the hall over the hollow has " + great + " great crystals");
    }

    /** Whether a block lies in the room of a walk or a tunnel. */
    private static boolean inTheWay(int x, int y, int z) {
        Network.LCol lc = t.network.layer(t.network.column(x, z), Terrain.BLUE);
        for (int k = 0; k < lc.nw; k++) if (lc.wd[k] < lc.ww[k] && y > lc.wf[k] - 0.5 && y < lc.wf[k] + lc.wh[k]) return true;
        return false;
    }

    @Test
    void greatCrystalsCrossEveryHall() {
        Set<Integer> kinds = new TreeSet<>();
        for (Chamber c : CAVES.get(Kind.KUNZITE)) {
            GreatCrystals g = GreatCrystals.of(t, c);
            int heroes = 0;
            for (GreatCrystals.Prism p : g.prisms) {
                kinds.add(p.kind());
                if (p.len() >= 24) heroes++;
            }
            assertTrue(heroes >= 3 && g.prisms.size() >= 30, "the hall at " + (int) c.x + " " + (int) c.z + " has " + g.prisms.size() + " crystals, " + heroes + " of them great");
            assertTrue(g == GreatCrystals.of(t, c), "worked out once");
        }
        assertEquals(Set.of(GreatCrystals.KUNZITE, GreatCrystals.HIDDENITE, GreatCrystals.SPODUMENE), kinds, "pink, green and white ones");
    }

    @Test
    void theReactorLiesUnderItsPool() {
        for (CaveBox b : BOXES.get(Kind.PITCH)) {
            int[] n = new int[2];
            b.each((x, y, z, w, d) -> {
                if (w != What.REACTOR) return;
                n[0]++;
                // its top blocks have the pool on them, and there is one more under each
                if (b.v.mat(x, y + 1, z) == NoiseVox.WATER) n[1]++;
                else assertTrue(b.what(x, y + 1, z) == What.REACTOR && b.v.mat(x, y + 2, z) == NoiseVox.WATER, "a reactor block with no water over it at " + x + " " + y + " " + z);
            });
            assertTrue(n[1] >= 50 && n[0] <= 400, n[0] + " blocks of reactor ore, " + n[1] + " under water");
            // the pool is as deep as it was planned: rough rock once filled one hollow's in thirty to a block under the water
            int deepest = 0;
            for (int x = b.v.x0; x < b.v.x0 + b.v.nx; x++) for (int z = b.v.z0; z < b.v.z0 + b.v.nz; z++) {
                int deep = 0;
                for (int y = b.v.y0; y < b.v.y0 + b.v.ny; y++) if (b.v.mat(x, y, z) == NoiseVox.WATER) deep++;
                deepest = Math.max(deepest, deep);
            }
            assertTrue(deepest >= 3, "a pool " + deepest + " deep");
        }
    }
}
