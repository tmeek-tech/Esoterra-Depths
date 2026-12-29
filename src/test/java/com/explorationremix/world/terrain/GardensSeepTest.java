package com.explorationremix.world.terrain;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static com.explorationremix.world.terrain.GardensField.*;
import static com.explorationremix.world.terrain.GardensPlan.SY;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Starlit Seeps as small biomes of the Deep Gardens' lower two levels (0.48.4; Taran, 2026-12-29: "Can you please re-add
 * starlit seeps"; before: "No vents should be in the seeps", and of the first ones "I don't think that those type of biome
 * transitions work as well for the Deep Gardens"): where they lie, that each has one broad pool under a sky of glowworms, and
 * that none of the neon runs over into them.
 */
class GardensSeepTest {
    private static GardensField g;
    private static Terrain t;
    /** Two seeps in the middle of a tile, one a level: the bottom's and the middle's; and their tiles. */
    private static final GardensGrove[] SEEP = new GardensGrove[2];
    private static final int[][] AT = new int[2][];
    private static final Tile[] MADE = new Tile[2];

    @BeforeAll
    static void makeThem() {
        t = GardensFieldTest.terrain();
        g = t.gardens;
        for (GardensGrove o : g.plan.grovesNear(true, -1200, -1200, 1200, 1200, 0))
            if (SEEP[o.band] == null || middle(o) > middle(SEEP[o.band])) SEEP[o.band] = o;
        for (int k = 0; k < 2; k++) {
            AT[k] = new int[]{Math.floorDiv((int) Math.floor(SEEP[k].x), TB) * TB, Math.floorDiv((int) Math.floor(SEEP[k].z), TB) * TB};
            MADE[k] = tile(k, 0);
        }
    }

    private static double middle(GardensGrove o) {
        double a = Math.abs(o.x - (Math.floor(o.x / TB) + 0.5) * TB), b = Math.abs(o.z - (Math.floor(o.z / TB) + 0.5) * TB);
        return -Math.max(a, b);
    }

    private static Tile tile(int k, int more) {
        int x = AT[k][0], z = AT[k][1], n = TB + 2 * BM + more;
        return g.makeTile(x, z, x - BM - more, z - BM - more, n, n);
    }

    private static int at(Tile tile, int i, int y, int j) { return tile.blocks[(i * TB + j) * SY + y] & 0xFF; }

    /** In every world there are some on the lower two levels and none on top, clear of each other, the groves, the hollows, the ways into the layer and every vent. */
    @Test
    void seepsLieInTheLowerTwoLevelsAwayFromVents() {
        for (long seed : new long[]{1, 12345, 8675309}) {
            GardensField f = new Terrain(TerrainSettings.defaults(), -64, seed).gardens;
            int[] n = new int[3];
            double least = 99, reach = 700;
            List<GardensGrove> all = f.plan.grovesNear(true, -reach, -reach, reach, reach, 0);
            for (GardensGrove o : all) {
                n[o.band]++;
                String who = "seed " + seed + ": " + o;
                assertTrue(o.seep && o.band != GardensGrove.BEDS, who);
                assertTrue(2 * o.rz > 38 && 2 * o.rx < 70, who + " has the wrong size");
                assertTrue(f.plan.gates.near(o.x, o.z, o.R() + 20).isEmpty(), who + " lies on a way into the layer");
                for (GardensGrove p : f.plan.grovesNear(o.x, o.z, o.x, o.z, 60))
                    assertTrue(p == o || p.seep && p.k != o.k || Math.hypot(p.x - o.x, p.z - o.z) > (p.seep ? 0.8 : 1) * (p.R() + o.R()), who + " and " + p + " meet");
                for (GardensHollow h : f.hollowsNear(o.x - 60, o.z - 60, o.x + 60, o.z + 60))
                    assertTrue(h.k != o.k || Math.hypot(h.x - o.x, h.z - o.z) > o.R() + h.R(), who + " and a hollow meet");
            }
            int[] looked = new int[2];
            for (GardensGrove o : all) {
                if (looked[o.band]++ >= 3) continue;
                for (GardensSites.Site s : f.ventsNear(o.x - 60, o.z - 60, o.x + 60, o.z + 60))
                    if (s.k == o.k) least = Math.min(least, o.out(s.x + f.gv.ox, s.z + f.gv.oz) - s.Rf);
            }
            double km = 4 * reach * reach / 1e6;
            System.out.printf(Locale.ROOT, "seepsLieInTheLowerTwoLevelsAwayFromVents: seed %d, %.0f a square kilometre in the domes, %.0f in the halls, the nearest vent's foot %.0f blocks off%n",
                    seed, n[0] / km, n[1] / km, least);
            assertTrue(n[0] > 4 * km && n[1] > 3 * km, "seed " + seed + ": seeps by level " + Arrays.toString(n));
            assertTrue(least >= 10, "seed " + seed + ": a vent stands " + least + " blocks from a seep");
        }
    }

    /** The biome is the seep's own ground on its own level. */
    @Test
    void theBiomeIsTheSeepsGround() {
        int bottom = t.shape.bottom(Terrain.GARDENS);
        for (GardensGrove o : SEEP) {
            int in = 0;
            for (int a = -44; a <= 44; a += 4) for (int c = -44; c <= 44; c += 4) {
                int x = (int) Math.floor(o.x) + a, z = (int) Math.floor(o.z) + c, row = (int) Math.floor(g.passB.col(x, z).floor[o.k]) + 2;
                DeepBiome b = t.biomeAt(x, bottom + row, z);
                boolean inside = o.out(x, z) < 0;
                if (inside) in++;
                assertEquals(inside, b == DeepBiome.STARLIT_SEEPS, o + ": " + b + " at " + x + " " + row + " " + z);
            }
            assertTrue(in > 60, "few of the places are in " + o);
        }
    }

    /**
     * A third of a seep's ground at least is oil, all of it at one level, under a ceiling full of lights, with ground to walk
     * on beside it; nothing glows on its floor but the reeds.
     */
    @Test
    void eachIsOnePoolUnderAStarrySky() {
        for (int k = 0; k < 2; k++) {
            GardensGrove o = SEEP[k];
            Tile tile = MADE[k];
            int ground = 0, oil = 0, reeds = 0, lights = 0, threads = 0, caps = 0;
            int[] rows = new int[SY];
            List<String> bad = new ArrayList<>();
            for (int i = 0; i < TB; i++) for (int j = 0; j < TB; j++) {
                int x = AT[k][0] + i, z = AT[k][1] + j;
                if (o.out(x, z) >= 0) continue;
                ground++;
                for (int y = 2; y < SY - 4; y++) {
                    if (g.groveAt(x, y, z) != o) continue;
                    int p = at(tile, i, y, j), c = p & 31;
                    if (c == C_OIL) {
                        oil++;
                        rows[y]++;
                    }
                    if (c == C_REED) reeds++;
                    if (c == C_THREAD) if ((p >> 5 & 3) == SILK) threads++; else lights++;
                    if (c == C_BLCAP || c == C_BCAP) caps++;
                    if (c == C_CAP || c == C_MAT || c == C_WORM || c == C_CROWN || c == C_LIVE || c == C_GRASS || c == C_TALLG) bad.add("code " + c + " at " + x + " " + y + " " + z);
                }
            }
            int main = Arrays.stream(rows).max().orElse(0);
            System.out.printf(Locale.ROOT, "eachIsOnePoolUnderAStarrySky: %s: %d columns, %d of oil (%d at one level), %d reeds, %d glowworms, %d of thread%n", o, ground, oil, main, reeds, lights, threads);
            assertTrue(bad.isEmpty(), bad.size() + ": " + String.join("\n", bad.subList(0, Math.min(12, bad.size()))));
            assertEquals(0, caps, "Blacklight Caps in " + o);
            assertTrue(main > 0.3 * ground && main < 0.85 * ground, main + " of " + ground + " columns are its pool");
            assertTrue(main > 0.9 * oil, "pools at other levels: " + (oil - main));
            assertTrue(lights > 0.12 * ground && threads > 0.12 * ground, "a dark sky: " + lights + " and " + threads + " over " + ground);
            assertTrue(reeds > 20, "bare shores: " + reeds);
        }
    }

    /** A tile made over a wider window is the same block for block, so nothing changes where two tiles meet in a seep. */
    @Test
    void theWindowDoesNotMatter() {
        for (int k = 0; k < 2; k++) assertArrayEquals(MADE[k].blocks, tile(k, 24).blocks, "the tile of " + SEEP[k]);
    }
}
