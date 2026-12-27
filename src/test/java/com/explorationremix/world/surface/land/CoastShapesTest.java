package com.explorationremix.world.surface.land;

import com.explorationremix.world.surface.SubBiomes;
import com.explorationremix.world.terrain.Hashing;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The coasts' shapes (biome overhaul, Phase 6, 0.45.0) on a painted shore: chunks side by side read the same coast between
 * them, a cliff's face is moved no farther than told, the grey stacks stand well spread in the water off their cliff with one
 * arch at most, the white ones in one row straight out from it, a stack is one piece from the seabed up, and dunes, banks and
 * shallows rise and fall without a wall.
 */
class CoastShapesTest {
    private enum Kind { CLIFF, WATER }

    // (told apart by identity alone: a biome itself needs the game's registries)
    private static final Holder<Biome> CLIFF = Holder.direct(null), WATER = Holder.direct(null);

    /** A cliff 38 blocks high along a winding shore, the sea to its east 20 deep. */
    private static final class Shore implements PackLand {
        double edge(double z) { return 26 * Math.sin(z / 47.0) + 9 * Math.sin(z / 17.0); }

        double height(double x, double z) {
            double in = edge(z) - x;
            return in > 5 ? 38 : in < -5 ? -20 : -20 + 58 * (in + 5) / 10;
        }

        @Override public int seaLevel() { return 63; }
        @Override public int ground(int x, int z) { return (int) Math.floor(height(x, z)); }
        @Override public Holder<Biome> biome(int x, int z) { return height(x, z) > -10 ? CLIFF : WATER; }
        @Override public float temperature(int x, int z) { return 0; }
        @Override public double density(int x, int y, int z) { return 0.05 * (height(x, z) - (y - 63)); }
        @Override public List<SubBiomes.Site> sites(Holder<Biome> landscape, int x, int z, double reach) { return List.of(); }
        @Override public SubBiomes.Site site(Holder<Biome> landscape, int x, int z) { return null; }
    }

    private static final Shore SHORE = new Shore();

    private static CoastChunk<Kind> chunk(int x0, int z0) {
        return CoastChunk.of(SHORE, x0, z0, Kind.values().length, b -> b == CLIFF ? Kind.CLIFF : null);
    }

    @Test
    void drawsFromOneHashTellNothingOfEachOther() {
        double[][] u = new double[4][4000];
        for (int n = 0; n < 4000; n++) {
            long h = Hashing.mix(8675309L, n, 3, 5);
            u[0][n] = Hashing.unit(h);
            for (int k = 1; k < 4; k++) u[k][n] = Hashing.unit(h, k);
        }
        for (int a = 0; a < 4; a++) {
            for (int b = a + 1; b < 4; b++) {
                double sum = 0;
                for (int n = 0; n < 4000; n++) sum += (u[a][n] - 0.5) * (u[b][n] - 0.5);
                assertTrue(Math.abs(sum / 4000 * 12) < 0.07, "draws " + a + " and " + b + " go together: " + sum / 4000 * 12);
            }
        }
    }

    @Test
    void chunksSideBySideReadTheSameCoast() {
        for (int z0 = -96; z0 < 96; z0 += 16) {
            CoastChunk<Kind> a = chunk(-16, z0), b = chunk(0, z0);
            assertNotNull(a);
            assertNotNull(b);
            for (int z = z0; z < z0 + 16; z++) {
                for (int x = -1; x <= 0; x++) {
                    assertEquals(a.inland(x, z), b.inland(x, z), 1e-9);
                    assertEquals(a.high(x, z), b.high(x, z), 1e-9);
                    assertEquals(a.crest(x, z), b.crest(x, z), 1e-9);
                    assertEquals(a.cove(x, z), b.cove(x, z), 1e-9);
                    assertEquals(a.near(Kind.CLIFF, x, z), b.near(Kind.CLIFF, x, z), 1e-9);
                }
            }
        }
    }

    @Test
    void aCoastKnowsItsWaterItsHeightAndWhichWayItLooks() {
        int faces = 0, plain = 0;
        for (int z0 = -96; z0 < 96; z0 += 16) {
            for (int x0 = -64; x0 < 64; x0 += 16) {
                CoastChunk<Kind> c = chunk(x0, z0);
                if (c == null) continue;
                for (int x = x0; x < x0 + 16; x += 3) {
                    for (int z = z0; z < z0 + 16; z += 3) {
                        double in = SHORE.edge(z) - x;
                        if (in > 14) assertTrue(c.inland(x, z) > 0 && c.high(x, z) > 0.5, "land taken for water at " + x + " " + z);
                        if (in < -14) assertTrue(c.inland(x, z) < 0 && c.high(x, z) < 0.5, "water taken for land at " + x + " " + z);
                        assertTrue(Math.abs(c.inland(x, z)) <= CoastChunk.REACH);
                        double[] f = c.faces(x, z);
                        if (Math.abs(in) > 3 || f[2] == 0) continue;
                        faces++;
                        if (f[0] > 0.2) plain++;
                    }
                }
            }
        }
        assertTrue(faces > 80 && plain > 0.9 * faces, plain + " of " + faces + " columns on the edge look out to sea");
    }

    @Test
    void aCliffsFaceIsMovedNoFartherThanToldAndHasLedges() {
        CliffShape shape = new CliffShape(8675309L);
        int out = 0, in = 0, n = 0;
        for (int x = 0; x < 300; x += 3) {
            for (int y = 3; y < 40; y++) {
                double s = shape.shift(x, y, 2.0 * x, 45);
                assertTrue(Math.abs(s) <= CliffShape.MOST);
                n++;
                if (s > 0.8) out++;
                if (s < -0.8) in++;
            }
        }
        assertTrue(out > n / 6 && in > n / 6, out + " of " + n + " stand out, " + in + " lie back");
        for (int x = 0; x < 400; x += 7) {
            for (double off = 0; off < 30; off += 1.5) {
                assertTrue(shape.heap(x, 40, off, 0.5) < 4.5, "broken rock heaped higher than a boulder");
                assertTrue(shape.slide(x, 40, off, 40) < 26, "chalk heaped higher than half its cliff");
            }
        }
    }

    private static final SeaStacks.Ground GROUND = SHORE::ground;

    @Test
    void greyStacksStandInTheWaterWellApartWithOneArch() {
        int large = 0, arches = 0, sites = 0;
        for (long seed = 1; seed <= 24; seed++) {
            SeaStacks s = new SeaStacks(seed, 0, 0, 140, false, GROUND, new CliffShape(seed));
            sites++;
            int pierced = 0;
            for (SeaStacks.Stack k : s.stacks) {
                assertTrue(GROUND.at((int) k.x(), (int) k.z()) < -4, "seed " + seed + ": a stack on dry land");
                assertTrue(k.top() >= 1 && k.top() <= 48, "seed " + seed + ": a stack " + k.top() + " high");
                if (k.arch()) pierced++;
                if (k.top() > 10) large++;
                for (SeaStacks.Stack o : s.stacks) {
                    if (o != k) assertTrue(Math.hypot(o.x() - k.x(), o.z() - k.z()) >= o.r() * o.stretch() + k.r() * k.stretch() + 1.9, "seed " + seed + ": two stacks in one");
                }
            }
            assertTrue(pierced <= 1, "seed " + seed + ": " + pierced + " arches");
            arches += pierced;
            // not on one line, as draws that go together would have them
            double left = 0, right = 0;
            for (SeaStacks.Stack k : s.stacks) if (k.z() < 0) left++; else right++;
            assertTrue(left > 2 && right > 2, "seed " + seed + ": all the stacks at one end");
        }
        assertTrue(large >= 5 * sites, large + " large stacks over " + sites + " sites");
        assertTrue(arches > sites * 0.8, arches + " arches over " + sites + " sites");
    }

    @Test
    void whiteStacksRunOutFromTheCliffInOneRow() {
        for (long seed = 1; seed <= 24; seed++) {
            List<SeaStacks.Stack> row = new SeaStacks(seed, 0, 0, 150, true, GROUND, new CliffShape(seed)).stacks;
            assertEquals(4, row.size(), "seed " + seed);
            assertTrue(row.get(0).arch());
            double before = -1e9;
            for (int k = 0; k < 4; k++) {
                SeaStacks.Stack s = row.get(k);
                assertEquals(k == 0, s.arch());
                double out = s.x() - SHORE.edge(s.z());
                assertTrue(out > before, "seed " + seed + ": the row turns back to land");
                before = out;
                if (k > 0) assertTrue(GROUND.at((int) s.x(), (int) s.z()) < -4, "seed " + seed + ": a blade on dry land");
                if (k > 1) assertTrue(s.top() < row.get(k - 1).top(), "seed " + seed + ": the blades grow outward");
            }
        }
    }

    @Test
    void aStackIsOnePieceFromTheSeabedUp() {
        for (long seed = 1; seed <= 6; seed++) {
            for (boolean chalk : new boolean[]{false, true}) {
                SeaStacks s = new SeaStacks(seed, 0, 0, 140, chalk, GROUND, new CliffShape(seed));
                for (SeaStacks.Stack k : s.stacks) {
                    if (k.top() < 10) continue;
                    int r = (int) Math.ceil(k.reach()) + 3, low = -18, high = (int) k.top() + 4, w = 2 * r + 1, h = high - low + 1;
                    boolean[] is = new boolean[w * w * h], seen = new boolean[is.length];
                    int all = 0;
                    for (int y = 0; y < h; y++) for (int i = 0; i < w; i++) for (int j = 0; j < w; j++) {
                        if (is[(y * w + i) * w + j] = s.holds(k, (int) k.x() + i - r, low + y, (int) k.z() + j - r)) all++;
                    }
                    ArrayDeque<Integer> todo = new ArrayDeque<>();
                    for (int c = 0; c < w * w; c++) if (is[c]) { seen[c] = true; todo.add(c); }
                    int joined = todo.size();
                    while (!todo.isEmpty()) {
                        int c = todo.poll(), j = c % w, i = c / w % w, y = c / w / w;
                        for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                            int a = i + d[0], b = j + d[1], q = y + d[2];
                            if (a < 0 || b < 0 || q < 0 || a >= w || b >= w || q >= h) continue;
                            int at = (q * w + a) * w + b;
                            if (is[at] && !seen[at]) { seen[at] = true; joined++; todo.add(at); }
                        }
                    }
                    assertTrue(all > 200 && joined > 0.985 * all, "seed " + seed + (chalk ? " white" : " grey") + ": " + (all - joined) + " of " + all + " blocks hang loose");
                }
            }
        }
    }

    @Test
    void sandAndShingleRiseWithoutAWall() {
        ShoreSand s = new ShoreSand(8675309L);
        double dune = 0, bank = 0;
        for (int z = 0; z < 600; z += 2) {
            for (int in = -2; in < 40; in++) {
                double d = s.dunes(in, z, in), g = s.shingle(in, z, in), b = s.berm(in, z, in);
                for (double v : new double[]{d, g, b}) assertTrue(v >= 0 && v <= ShoreSand.MOST + 0.5, "a rise of " + v);
                if (in < 0) assertTrue(d < 0.6 && b < 0.3, "a dune in the water");
                assertTrue(Math.abs(d - s.dunes(in + 1, z, in + 1)) < 2.6, "a step in the dunes, " + in + " in at " + z);
                assertTrue(Math.abs(g - s.shingle(in + 1, z, in + 1)) < 2.6, "a step in the banks, " + in + " in at " + z);
                dune = Math.max(dune, d);
                bank = Math.max(bank, g);
            }
            for (int out = 0; out < 20; out++) {
                double sand = s.shelf(z, 7, out, false);
                assertTrue(sand > 0.5 && sand < 1.6 + 0.45 * (out + 3) + 1.4, "shallows " + sand + " deep " + out + " blocks out");
                assertTrue(s.shelf(z, 7, out + 6, false) > sand - 1.2, "the bed rises again");
            }
        }
        assertTrue(dune > 5, "no dune over 5 blocks: " + dune);
        assertTrue(bank > 4, "no bank over 4 blocks: " + bank);
    }

    @Test
    void plantsKeepOffTheWetSandAndGatherOnTheDunes() {
        CoastPlants p = new CoastPlants(8675309L);
        int crest = 0, gap = 0, n = 0;
        List<CoastPlants.Plant> wet = new ArrayList<>();
        for (int x = 0; x < 300; x++) {
            for (int z = 0; z < 60; z++) {
                double u = Hashing.unit(Hashing.mix(1, x, z, 2));
                if (p.pick(CoastGroundFeature.Land.DUNES, CoastPlants.Soil.SAND, x, z, 3, 1, 0, u) != CoastPlants.Plant.NONE) wet.add(CoastPlants.Plant.BEACH_GRASS);
                n++;
                if (p.pick(CoastGroundFeature.Land.DUNES, CoastPlants.Soil.SAND, x, z, 20, 5, 0, u) != CoastPlants.Plant.NONE) crest++;
                if (p.pick(CoastGroundFeature.Land.DUNES, CoastPlants.Soil.SAND, x, z, 20, 1, 0, u) != CoastPlants.Plant.NONE) gap++;
            }
        }
        assertEquals(List.of(), wet);
        assertTrue(crest > 0.35 * n && gap < 0.12 * n, "grass on " + crest + " of " + n + " crests and in " + gap + " gaps");
    }
    /** 0.46.0: each cliff carries what grows on the land behind it, and nothing of the green lands' cushions of thrift. */
    @Test
    void theOtherLandsCliffsGrowWhatTheirLandGrows() {
        CoastPlants p = new CoastPlants(8675309L);
        Map<CoastGroundFeature.Land, Set<CoastPlants.Plant>> seen = new EnumMap<>(CoastGroundFeature.Land.class);
        int ferns = 0, n = 0;
        for (CoastGroundFeature.Land land : CoastGroundFeature.Land.values()) {
            Set<CoastPlants.Plant> all = EnumSet.noneOf(CoastPlants.Plant.class);
            for (int x = 0; x < 240; x++) {
                for (int z = 0; z < 60; z++) {
                    double u = Hashing.unit(Hashing.mix(1, x, z, 2));
                    for (CoastPlants.Soil soil : CoastPlants.Soil.values()) all.add(p.pick(land, soil, x, z, 20, 12, 0.7, u));
                    if (List.of(CoastGroundFeature.Land.ROCKY).contains(land)) for (CoastPlants.Soil soil : CoastPlants.Soil.values()) {
                        assertEquals(CoastPlants.Plant.NONE, p.pick(land, soil, x, z, 1, 1, 0.5, u), land + ": a plant in the surf");
                    }
                    if (land == CoastGroundFeature.Land.FERN_CLIFFS) {
                        n++;
                        if (p.pick(land, CoastPlants.Soil.TURF, x, z, 20, 12, 0.7, u) != CoastPlants.Plant.NONE) ferns++;
                    }
                }
            }
            seen.put(land, all);
        }
        assertTrue(seen.get(CoastGroundFeature.Land.SHORE).contains(CoastPlants.Plant.THRIFT));
        assertEquals(EnumSet.of(CoastPlants.Plant.NONE, CoastPlants.Plant.GRASS), seen.get(CoastGroundFeature.Land.SNOW_CLIFFS));
        assertEquals(EnumSet.of(CoastPlants.Plant.NONE, CoastPlants.Plant.DEAD_BUSH), seen.get(CoastGroundFeature.Land.RED_CLIFFS));
        assertEquals(EnumSet.of(CoastPlants.Plant.NONE, CoastPlants.Plant.GRASS, CoastPlants.Plant.TALL_GRASS, CoastPlants.Plant.DEAD_BUSH, CoastPlants.Plant.BEACH_GRASS),
                seen.get(CoastGroundFeature.Land.SUN_CLIFFS));
        assertEquals(EnumSet.of(CoastPlants.Plant.NONE, CoastPlants.Plant.GRASS, CoastPlants.Plant.FERN, CoastPlants.Plant.LARGE_FERN), seen.get(CoastGroundFeature.Land.FERN_CLIFFS));
        assertTrue(ferns > 0.3 * n && ferns < 0.8 * n, "ferns over " + ferns + " of " + n + " columns");
    }

    /** 0.46.0: the share of the ground that a blend covers is the share it is told, all the way from none to all. */
    @Test
    void aFieldLiesUnderItsQuantileAsOftenAsToldTo() {
        for (int salt : new int[]{60, 73}) {
            com.explorationremix.world.terrain.Perlin field = LandBlocks.noise(8675309L, salt);
            for (double share = 0.1; share < 0.95; share += 0.2) {
                int under = 0, n = 0;
                double at = LandBlocks.under(share);
                for (int x = 0; x < 4000; x += 9) {
                    for (int z = 0; z < 4000; z += 11) {
                        n++;
                        if (field.fbm2(x / 17.0 + 37, z / 17.0, 2) < at) under++;
                    }
                }
                assertEquals(share, under / (double) n, 0.035, "under the value for " + share);
            }
        }
        for (double a = 0, last = -9; a <= 1; a += 0.01) {
            assertTrue(LandBlocks.under(a) >= last);
            last = LandBlocks.under(a);
        }
    }
}
