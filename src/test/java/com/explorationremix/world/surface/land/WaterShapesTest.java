package com.explorationremix.world.surface.land;

import com.explorationremix.world.surface.land.SeaFloor.Sea;
import com.explorationremix.world.surface.land.WaterGroundFeature.Stream;
import com.explorationremix.world.surface.land.WaterPlants.Plant;
import com.explorationremix.world.terrain.Hashing;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The waters' shapes (biome overhaul, Phase 6, 0.45.1): an atoll is a ring of reef, awash, with islets on it and passes
 * through it, a shallow lagoon inside and deep water outside; reefs stay under the surface; a river's bars and reed shelves
 * slope away into the stream; and everything that grows in the water stands in drifts.
 */
class WaterShapesTest {
    @Test
    void anAtollIsABrokenRingOfIsletsRoundALagoon() {
        int islets = 0, ways = 0;
        for (long seed = 1; seed <= 16; seed++) {
            AtollShape a = new AtollShape(seed, 0, 0, 370);
            int awash = 0, dry = 0, open = 0, n = 0;
            for (double at = 0; at < 6.28; at += 0.0349) {
                double dx = Math.cos(at), dz = Math.sin(at), most = -99;
                for (double r = 30; r < 160; r++) if (Math.abs(a.across(r * dx, r * dz)) <= 11) most = Math.max(most, a.top(r * dx, r * dz));
                n++;
                if (most > -3.6) awash++;
                if (most >= 1) dry++;
                if (most < -4) open++;
                assertTrue(most < 7, "seed " + seed + ": an islet " + most + " high");
                double r = a.radius + 75;
                assertTrue(a.top(r * dx, r * dz) < -30, "seed " + seed + ": no deep water outside it");
            }
            assertTrue(awash > 0.7 * n, "seed " + seed + ": the reef comes up along " + awash + " of " + n);
            assertTrue(open >= 2 && open < 0.25 * n, "seed " + seed + ": passes along " + open + " of " + n);
            islets += dry;
            ways += n;
            double floor = 0;
            for (int x = -20; x <= 20; x++) {
                for (int z = -20; z <= 20; z++) {
                    double t = a.top(x, z);
                    assertTrue(t < -1.9 && t > -9, "seed " + seed + ": the lagoon's floor at " + t);
                    floor += t / (41 * 41);
                }
            }
            assertTrue(floor < -3.8, "seed " + seed + ": a lagoon " + floor + " deep");
        }
        assertTrue(islets > 0.35 * ways && islets < 0.8 * ways, "islets along " + islets + " of " + ways);
    }

    @Test
    void reefsStayUnderTheSurfaceAndWarmSeasHaveTheMost() {
        SeaFloor f = new SeaFloor(8675309L);
        double[] share = new double[Sea.values().length];
        int n = 0, bare = 0, reefs = 0;
        for (int x = 0; x < 3000; x += 7) {
            for (int z = 0; z < 1400; z += 7) {
                n++;
                for (Sea s : Sea.values()) {
                    double r = f.reef(x, z, s), up = f.rise(x, z, r);
                    assertTrue(r >= 0 && r <= 1 && up >= 0 && up <= SeaFloor.HIGHEST);
                    if (r > 0.35) share[s.ordinal()]++;
                    if (s == Sea.MILD && r > 0.8) {
                        reefs++;
                        if (up < 1) bare++;
                    }
                }
            }
        }
        for (Sea s : Sea.values()) {
            double part = share[s.ordinal()] / n;
            assertTrue(part > 0.03 && part < 0.5, s + " has reefs over " + part);
            assertTrue(share[Sea.WARM.ordinal()] >= share[s.ordinal()] && share[Sea.FROZEN.ordinal()] <= share[s.ordinal()], s + " has reefs over " + part);
        }
        assertTrue(bare > 0.05 * reefs && bare < 0.4 * reefs, "gullies over " + bare + " of " + reefs);
    }

    @Test
    void coralStandsInStandsOfOneColour() {
        SeaFloor f = new SeaFloor(8675309L);
        int[] kinds = new int[5];
        int alive = 0, same = 0, n = 0;
        for (int x = 0; x < 700; x++) {
            for (int z = 0; z < 200; z++) {
                int c = f.colony(x, z, Sea.WARM), e = f.colony(x + 1, z, Sea.WARM);
                n++;
                if (c < 0) continue;
                alive++;
                kinds[c]++;
                if (e == c || e < 0) same++;
            }
        }
        assertTrue(alive > 0.45 * n && alive < 0.85 * n, alive + " of " + n + " alive");
        assertTrue(same > 0.86 * alive, "only " + same + " of " + alive + " stand by their own kind");
        for (int k : kinds) assertTrue(k > 0.07 * alive, "a kind of coral with " + k + " of " + alive);
    }

    @Test
    void barsAndReedShelvesSlopeAwayIntoTheStream() {
        RiverShape r = new RiverShape(8675309L);
        int bars = 0, broad = 0, n = 0;
        for (int x = 0; x < 6000; x += 5) {
            double z = 300 * Math.sin(x / 900.0), bar = r.bar(x, z);
            n++;
            if (bar > 0.5) bars++;
            if (r.shelf(x, z) > 8) broad++;
            assertTrue(r.shelf(x, z) <= 20);
            for (int out = 0; out < 30; out++) {
                double top = r.barTop(x, z, out, 1), silt = r.silt(x, z, out);
                assertTrue(top < 1, "a bar " + top + " over the water");
                assertTrue(silt <= -2, "silt out of the water: " + silt);
                if (out > 26) assertTrue(top < -5 && silt < -5, "no slope: a bar at " + top + ", silt at " + silt + ", " + out + " out");
            }
        }
        assertTrue(bars > 0.15 * n && bars < 0.5 * n, "bars along " + bars + " of " + n);
        assertTrue(broad > 0.25 * n && broad < 0.8 * n, "broad reeds along " + broad + " of " + n);
    }

    @Test
    void whatGrowsInTheWaterKeepsToItsPlace() {
        WaterPlants p = new WaterPlants(8675309L);
        Set<Plant> warm = EnumSet.noneOf(Plant.class), mild = EnumSet.noneOf(Plant.class);
        int kelp = 0, empty = 0, cells = 0;
        for (int i = 0; i < 1600; i += 16) {
            for (int j = 0; j < 480; j += 16) {
                int here = 0;
                for (int x = i; x < i + 16; x++) {
                    for (int z = j; z < j + 16; z++) {
                        double u = Hashing.unit(Hashing.mix(7, x, z, 1));
                        assertEquals(Plant.NONE, p.sea(Sea.MILD, x, z, 1, 0, false, true, u));
                        assertEquals(Plant.NONE, p.islet(x, z, 1, u));
                        warm.add(p.sea(Sea.WARM, x, z, 15, 0, false, true, u));
                        Plant m = p.sea(Sea.MILD, x, z, 15, 0, false, true, u);
                        mild.add(m);
                        if (m == Plant.KELP) here++;
                    }
                }
                cells++;
                kelp += here;
                if (here == 0) empty++;
            }
        }
        assertEquals(EnumSet.of(Plant.NONE, Plant.SEAGRASS, Plant.TALL_SEAGRASS), warm);
        assertEquals(EnumSet.of(Plant.NONE, Plant.SEAGRASS, Plant.TALL_SEAGRASS, Plant.KELP), mild);
        // forests, with open bed between them
        assertTrue(empty > 0.3 * cells && kelp > 6 * cells, "kelp: " + kelp + " over " + cells + " chunks, " + empty + " without");
        for (int deep = 6; deep < 60; deep++) for (double u = 0; u <= 1; u += 0.25) assertTrue(WaterPlants.kelp(deep, u) >= 2 && WaterPlants.kelp(deep, u) <= deep - 2);
    }
    /** 0.46.0: a hot land's river has its own banks: reeds in small stands by a savanna's, sand and palms' grass by a desert's, none by the badlands'. */
    @Test
    void everyHotLandsRiverHasItsOwnBanks() {
        WaterPlants p = new WaterPlants(8675309L);
        Map<Stream, Set<Plant>> seen = new EnumMap<>(Stream.class);
        int reeds = 0, n = 0;
        for (Stream kind : Stream.values()) {
            Set<Plant> all = EnumSet.noneOf(Plant.class);
            for (int x = 0; x < 600; x++) {
                for (int z = 0; z < 40; z++) {
                    double u = Hashing.unit(Hashing.mix(3, x, z, 2));
                    all.add(p.bank(kind, x, z, true, true, 1, u));
                    all.add(p.bank(kind, x, z, true, false, 8, u));
                    all.add(p.bank(kind, x, z, false, false, -2, u));
                    assertEquals(Plant.NONE, p.bank(kind, x, z, false, false, -14, u), kind + ": a bank's plants far from its river");
                    if (kind != Stream.SAVANNA) continue;
                    n++;
                    if (p.bank(kind, x, z, true, true, 1, u) == Plant.CATTAILS) reeds++;
                }
            }
            seen.put(kind, all);
        }
        for (Stream none : new Stream[]{Stream.RIVER, Stream.ICY, Stream.REEDS, Stream.RED}) assertEquals(EnumSet.of(Plant.NONE), seen.get(none), none + "");
        assertEquals(EnumSet.of(Plant.NONE, Plant.CATTAILS, Plant.SEDGE, Plant.TALL_SEDGE), seen.get(Stream.SAVANNA));
        assertEquals(EnumSet.of(Plant.NONE, Plant.CATTAILS, Plant.BEACH_GRASS, Plant.TALL_BEACH_GRASS), seen.get(Stream.SAND));
        assertEquals(EnumSet.of(Plant.NONE, Plant.LILY), seen.get(Stream.JUNGLE));
        assertTrue(reeds > 0.05 * n && reeds < 0.35 * n, "a savanna's river like a reed bank: cattails over " + reeds + " of " + n);
    }
}
