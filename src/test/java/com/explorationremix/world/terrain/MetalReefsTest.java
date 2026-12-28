package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.ElementDecor.What;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Basalt Galleries' halls of metal (0.47.0): one hall in nine or so a Chromite Reef, one a Nickel Falls and one a Cobalt
 * Garden, only among the Galleries' own halls; each hall's rock its own ore over the halls' basalt and nothing of another's;
 * and what grows on it standing on rock, clear of the lava.
 */
@Tag("unrecorded")
class MetalReefsTest {
    private static final DeepBiome[] REEFS = {DeepBiome.CHROMITE_REEFS, DeepBiome.NICKEL_FALLS, DeepBiome.COBALT_GARDENS};
    private static final Map<DeepBiome, Integer> METAL = Map.of(DeepBiome.CHROMITE_REEFS, GalleriesLandscape.CHROMITE, DeepBiome.NICKEL_FALLS, GalleriesLandscape.NICKEL,
            DeepBiome.COBALT_GARDENS, GalleriesLandscape.COBALT);
    /** What each metal's halls lay over the halls' basalt. */
    private static final Map<DeepBiome, Set<Rock>> ORE = Map.of(
            DeepBiome.CHROMITE_REEFS, EnumSet.of(Rock.CHROMITITE, Rock.ANORTHOSITE, Rock.PLATINUM_REEF),
            DeepBiome.NICKEL_FALLS, EnumSet.of(Rock.PENTLANDITE, Rock.MOLTEN_PENTLANDITE),
            DeepBiome.COBALT_GARDENS, EnumSet.of(Rock.COBALTITE_ORE));
    private static Terrain t;
    /** A hall of each metal as blocks, its decor laid, and where to stand in it. */
    private static final Map<DeepBiome, CaveBox> BOXES = new EnumMap<>(DeepBiome.class);
    private static final Map<DeepBiome, double[]> STANDS = new EnumMap<>(DeepBiome.class);

    @BeforeAll
    static void findThem() {
        t = new Terrain(TerrainSettings.defaults(), -64, 12345L);
        int lo = t.shape.waterY(Terrain.GALLERIES) - 6, hi = t.shape.top(Terrain.GALLERIES);
        for (DeepBiome b : REEFS) {
            List<Network.Place> places = t.galleries.places(b, 0, 0);
            assertFalse(places.isEmpty(), "no " + b + " within 770 blocks");
            double[] at = places.get(0).stands.get(0);
            STANDS.put(b, at);
            BOXES.put(b, new CaveBox(t, Math.floorDiv((int) at[0] - 48, 16) * 16, lo, Math.floorDiv((int) at[2] - 48, 16) * 16, 96, hi - lo + 1, 96).decorate(true));
        }
    }

    @Test
    void oneHallInNineOfEach() {
        GalleriesLandscape land = t.galleries.land;
        GalleriesField.Climate cl = new GalleriesField.Climate(), scratch = new GalleriesField.Climate();
        Map<Long, Integer> halls = new HashMap<>();
        Random r = new Random(4);
        double[] hall = new double[8];
        for (int i = 0; i < 60000; i++) {
            double[] w = {r.nextDouble() * 24000 - 12000, r.nextDouble() * 24000 - 12000};
            land.climateWarped(w[0], w[1], cl);
            if (cl.kind != GalleriesField.G) continue;
            land.hall(w, cl, hall, 0);
            int metal = land.reef(hall, scratch);
            Integer was = halls.put(Double.doubleToRawLongBits(hall[3]), metal);
            assertTrue(was == null || was == metal, "a hall of two metals: " + was + " and " + metal);
            // a hall that reaches into a Caldera, a Causeway or a Basalt Rift is theirs
            if (scratch.wCal + scratch.wCaus + scratch.wCan > 0) assertEquals(GalleriesLandscape.NO_REEF, metal, "metal in a hall of another country");
        }
        int[] n = new int[4];
        halls.values().forEach(m -> n[m]++);
        assertTrue(halls.size() > 2000, "halls sampled: " + halls.size());
        for (int m = 1; m <= 3; m++) {
            double share = n[m] / (double) halls.size();
            assertTrue(share > 0.07 && share < 0.14, "metal " + m + " in " + n[m] + " of " + halls.size() + " halls");
        }
    }

    @Test
    void eachHallIsItsOwnOreOverBasalt() {
        Set<Rock> halls = EnumSet.of(Rock.BASALT, Rock.SMOOTH_BASALT, Rock.MAGMA, Rock.OBSIDIAN, Rock.CRYING_OBSIDIAN, Rock.TUFF, Rock.SCORCHIA, Rock.EMBER_CRUST, Rock.SMOOTH_EMBER_CRUST);
        int blend = t.shape.top(Terrain.GALLERIES) - Palette.JOIN_BLEND, W = t.shape.waterY(Terrain.GALLERIES);
        Map<DeepBiome, Double> least = Map.of(DeepBiome.CHROMITE_REEFS, 0.75, DeepBiome.NICKEL_FALLS, 0.2, DeepBiome.COBALT_GARDENS, 0.04);
        for (DeepBiome b : REEFS) {
            CaveBox box = BOXES.get(b);
            double[] s = STANDS.get(b);
            assertEquals(b, t.biomeAt((int) Math.floor(s[0]), (int) s[1], (int) Math.floor(s[2])), "the biome where you stand");
            Map<Rock, Integer> n = new EnumMap<>(Rock.class);
            int faces = 0, ore = 0;
            for (int x = box.v.x0 + 4; x < box.v.x0 + 92; x++) for (int z = box.v.z0 + 4; z < box.v.z0 + 92; z++) {
                // well inside the hall, where no neighbour's rock is dithered in
                boolean mine = true;
                for (int[] d : new int[][]{{0, 0}, {4, 0}, {-4, 0}, {0, 4}, {0, -4}}) mine &= t.looks.reef(x + d[0], z + d[1]) == METAL.get(b);
                if (!mine) continue;
                for (int y = W + 1; y <= blend; y++) {
                    Rock q = box.rock(x, y, z);
                    if (q == null || !open(box, x, y, z)) continue;
                    if (ORE.get(b).contains(q)) ore++;
                    else assertTrue(halls.contains(q), q + " in " + b + " at " + x + " " + y + " " + z);
                    faces++;
                    n.merge(q, 1, Integer::sum);
                }
            }
            assertTrue(faces > 3000, b + ": faces to look at: " + faces);
            assertTrue(ore >= least.get(b) * faces, b + ": its ore on " + ore + " of " + faces + " faces: " + n);
            for (Rock q : ORE.get(b)) assertTrue(n.getOrDefault(q, 0) > 20, b + " shows hardly any " + q + ": " + n);
        }
    }

    private static boolean open(CaveBox box, int x, int y, int z) {
        for (int[] d : ElementDecor.DIRS) if (box.v.mat(x + d[0], y + d[1], z + d[2]) == NoiseVox.AIR) return true;
        return false;
    }

    @Test
    void itsMineralsGrowOnItsRock() {
        Map<DeepBiome, Map<What, Integer>> least = Map.of(
                DeepBiome.CHROMITE_REEFS, Map.of(What.RUBY, 15, What.RUBY_BUD, 10, What.UVAROVITE, 200),
                DeepBiome.NICKEL_FALLS, Map.of(What.PENTLANDITE, 200, What.MOLTEN_PENTLANDITE, 20, What.NICKEL_BLOOM, 200),
                DeepBiome.COBALT_GARDENS, Map.of(What.COBALT_BLOOM, 300, What.COBALT_CRUST, 200));
        for (DeepBiome b : REEFS) {
            CaveBox box = BOXES.get(b);
            Map<What, Integer> n = box.count();
            for (Map.Entry<What, Integer> e : least.get(b).entrySet())
                assertTrue(n.getOrDefault(e.getKey(), 0) >= e.getValue(), b + " has few " + e.getKey() + ": " + n);
            assertEquals("", box.footless(), b + ": growing on nothing");
            Set<What> allowed = new HashSet<>(least.get(b).keySet());
            box.each((x, y, z, w, d) -> {
                if (t.looks.reef(x, z) != METAL.get(b)) return;   // a neighbour hall in the box
                assertTrue(allowed.contains(w), w + " in " + b);
                assertTrue(box.v.mat(x, y, z) == NoiseVox.AIR && y >= t.shape.waterY(Terrain.GALLERIES), w + " in the rock or the lava at " + x + " " + y + " " + z);
                // garnet and ruby are chromium's: on its seams, not on the white rock between them
                if (b == DeepBiome.CHROMITE_REEFS) {
                    int[] v = ElementDecor.DIRS[d];
                    Rock on = box.rock(x - v[0], y - v[1], z - v[2]);
                    assertTrue(on == null || on == Rock.CHROMITITE || on == Rock.PLATINUM_REEF, w + " on " + on + " at " + x + " " + y + " " + z);
                }
            });
        }
    }
}
