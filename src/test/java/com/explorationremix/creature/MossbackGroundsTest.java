package com.explorationremix.creature;

import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.RootKind;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.TerrainSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Mossbacks' hunting grounds (0.38.4, Taran: "give them each a hunting ground so they stay spread out", "make them
 * more concentrated lower down and have almost none in the rootvaults"): a ground lies in its own cell round its own
 * nearest den, clear of the den's patch and within reach of home; a den keeps its nearest, and each kept ground's
 * Mossback is set down in exactly one chunk; about seven Mossbacks a den, spread out, most of them low down and none up
 * in the root warrens; and the plan is the same however often and however it is asked.
 */
class MossbackGroundsTest {
    static final long SEED = 8675309L;
    static final int FLOOR = -64;
    private static Terrain shared;

    static synchronized Terrain terrain() {
        if (shared == null) shared = new Terrain(TerrainSettings.defaults(), FLOOR, SEED);
        return shared;
    }

    /** Rolling ground from about 60 to about 120 over the old floor at -64. */
    static final Overhead GROUND = new Overhead() {
        @Override
        public Surface at(int x, int z) {
            return new Surface(90 + (int) Math.round(30 * Math.sin(x / 211.0) * Math.cos(z / 173.0)), RootKind.NONE, false, true);
        }
    };

    static MossbackGrounds grounds() {
        Terrain t = terrain();
        return new MossbackGrounds(t.plans, t.seed, t.shape.packFloor);
    }

    /** Every den gate in the cells from -r to r either way. */
    static List<Plans.Gate> gates(int r) {
        List<Plans.Gate> out = new ArrayList<>();
        for (int cx = -r; cx <= r; cx++)
            for (int cz = -r; cz <= r; cz++) out.addAll(terrain().plans.denGates(cx, cz));
        return out;
    }

    @Test
    void idsRoundTripForNegativeCellsAndAreNeverZero() {
        for (int i : new int[]{-33_000_000, -70_000, -1, 0, 5, 33_000_000})
            for (int j : new int[]{-33_000_000, -1, 0, 7, 2_000_000}) {
                long id = MossbackGrounds.id(i, j);
                assertNotEquals(0L, id, "0 stands for no ground");
                assertEquals(i, MossbackGrounds.idI(id));
                assertEquals(j, MossbackGrounds.idJ(id));
            }
    }

    @Test
    void eachGroundLiesInItsCellRoundItsOwnNearestDen() {
        Terrain t = terrain();
        MossbackGrounds g = grounds();
        int found = 0, none = 0;
        for (int i = -20; i <= 20; i++)
            for (int j = -20; j <= 20; j++) {
                MossbackGrounds.Ground a = g.at(i, j);
                if (a == null) {
                    none++;
                    assertNull(g.byId(MossbackGrounds.id(i, j)), "no ground there to find by its id");
                    continue;
                }
                found++;
                assertEquals(a, g.at(i, j), "the same ground asked again");
                assertEquals(MossbackGrounds.id(i, j), a.id());
                double s = MossbackGrounds.SPACING, jit = MossbackGrounds.JITTER * s;
                assertTrue(a.x() >= Math.floor((i + 0.5) * s - jit) && a.x() <= (i + 0.5) * s + jit, "its middle in its cell, across x");
                assertTrue(a.z() >= Math.floor((j + 0.5) * s - jit) && a.z() <= (j + 0.5) * s + jit, "its middle in its cell, across z");
                Plans.Gate den = a.gate(), nearest = t.plans.nearestDenGate(a.x() + 0.5, a.z() + 0.5);
                assertTrue(Math.hypot(a.x() - den.ux, a.z() - den.uz) <= Math.hypot(a.x() - nearest.ux, a.z() - nearest.uz) + 1.5,
                        "its den is the den gate nearest it");
                assertEquals(Terrain.denKey(den), a.gateKey());
                double d = Math.hypot(a.x() - den.ux, a.z() - den.uz);
                assertTrue(d >= MossbackGrounds.DEN_CLEAR - 2, "clear of its den's patch: " + d);
                assertTrue(d <= MossbackGrounds.DEN_REACH + 2, "within reach of home: " + d);
                assertTrue(a.depth() >= 0 && a.depth() <= 1);
            }
        System.out.printf(Locale.ROOT, "grounds in 41 x 41 cells: %d, cells without one (by a den, or too far from any): %d%n", found, none);
        assertTrue(found > 1000, "most cells hold a ground");
    }

    @Test
    void aDenKeepsItsNearestGroundsAndEachIsSetDownInOneChunk() {
        MossbackGrounds g = grounds(), again = grounds();
        Set<Long> seen = new HashSet<>();
        for (Plans.Gate den : gates(1)) {
            List<MossbackGrounds.Ground> l = g.ofGate(den);
            assertEquals(l, again.ofGate(den), "the same grounds from a fresh plan");
            assertTrue(l.size() <= MossbackGrounds.MAX_PER_DEN);
            double last = -1;
            for (MossbackGrounds.Ground a : l) {
                assertTrue(seen.add(a.id()), "a ground is one den's only");
                assertEquals(Terrain.denKey(den), a.gateKey());
                double d = Math.hypot(a.x() - den.ux, a.z() - den.uz);
                assertTrue(d >= last, "nearest first");
                last = d;
                assertEquals(a, g.byId(a.id()), "found again by its id");
                // set down in the chunk holding its middle, and in none round it
                int cx = a.x() >> 4, cz = a.z() >> 4;
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean in = g.bornIn(cx + dx, cz + dz).stream().anyMatch(b -> b.id() == a.id());
                        assertEquals(dx == 0 && dz == 0, in, "set down in its own chunk only");
                    }
            }
        }
        assertNull(g.byId(0), "0 is no ground");
    }

    @Test
    void aboutSevenADenSpreadOutAndMostlyLowDown() {
        MossbackGrounds g = grounds();
        List<Plans.Gate> dens = gates(3);
        List<MossbackGrounds.Ground> all = new ArrayList<>();
        int[] sizes = new int[MossbackGrounds.MAX_PER_DEN + 1];
        for (Plans.Gate den : dens) {
            List<MossbackGrounds.Ground> l = g.ofGate(den);
            sizes[l.size()]++;
            all.addAll(l);
        }
        double perDen = 1.0 + (double) all.size() / dens.size();
        StringBuilder hist = new StringBuilder();
        for (int k = 0; k < sizes.length; k++) if (sizes[k] > 0) hist.append(' ').append(k).append(':').append(sizes[k]);
        System.out.printf(Locale.ROOT, "%d dens, %d grounds: %.2f Mossbacks a den (guard and roamers); roamers a den:%s%n",
                dens.size(), all.size(), perDen, hist);
        // the card's first pick: half again as many as before 0.38.4 (families of 4 to 6, 5 on average), about 7 a den
        assertTrue(perDen >= 6.0 && perDen <= 8.5, "about seven a den: " + perDen);

        // spread: no two grounds' middles nearer than a cell less both their jitters
        double apart = MossbackGrounds.SPACING * (1 - 2 * MossbackGrounds.JITTER) - 1.5;
        double nearest = Double.MAX_VALUE;
        for (int a = 0; a < all.size(); a++)
            for (int b = a + 1; b < all.size(); b++) {
                MossbackGrounds.Ground p = all.get(a), q = all.get(b);
                nearest = Math.min(nearest, Math.hypot(p.x() - q.x(), p.z() - q.z()));
            }
        System.out.printf(Locale.ROOT, "nearest two grounds' middles: %.1f blocks apart%n", nearest);
        assertTrue(nearest >= apart, "spread out: " + nearest);

        // depth: from 4 over the old floor up to 48 under the ground, most low down, none up in the root warrens
        int low = 0, mid = 0;
        for (MossbackGrounds.Ground a : all) {
            int groundY = GROUND.at(a.x(), a.z()).y();
            int lo = FLOOR + MossbackGrounds.FLOOR_UP, hi = Math.max(lo + MossbackGrounds.MIN_SPAN, groundY - MossbackGrounds.UNDER_GROUND);
            int h = g.height(a, GROUND);
            assertEquals(a.height(FLOOR, groundY), h);
            assertTrue(h >= lo && h <= hi, "between the old floor and the root warrens: " + h + " in " + lo + ".." + hi);
            assertTrue(h <= groundY - 45, "under the Root Vaults (5 to 45 under the ground)");
            double share = (h - lo) / (double) (hi - lo);
            if (share < 1.0 / 3) low++;
            else if (share < 2.0 / 3) mid++;
        }
        double lowShare = low / (double) all.size(), midShare = mid / (double) all.size();
        System.out.printf(Locale.ROOT, "bottom third %.2f, middle third %.2f, top third %.2f%n", lowShare, midShare, 1 - lowShare - midShare);
        assertTrue(lowShare > 0.5 && lowShare < 0.66, "about 58 in 100 in the bottom third: " + lowShare);
        assertTrue(midShare > lowShare / 3 && 1 - lowShare - midShare < midShare, "fewer the higher up");
    }
}
