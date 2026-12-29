package com.explorationremix.world.terrain;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.explorationremix.world.terrain.GardensField.*;
import static com.explorationremix.world.terrain.GardensPlan.SY;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Blacklight Groves as small biomes of the Deep Gardens' upper two levels, away from vents, and the one look each level
 * has (0.48.3; Taran, 2026-12-28 and 29: "I think the biomes each have way too much. There are a lot of competing styles",
 * "Can you fit blacklight cap biomes into the top layer instead?", "Or maybe the middle layer too if it fits nicely there.
 * Just away from vents."): where the groves lie, that the caps keep to them, that the levels grow richer going down in their
 * own colours, and that every giant stands on the ground under a whole cap.
 */
class GardensGroveTest {
    /** Tiles that are looked at: one with a grove in the Seep Beds, one with a grove in the Chimney Halls, one with a wide garden in the Vent Domes. */
    private static final int BEDS = 0, HALLS = 1, DOMES = 2, TILES = 3;
    private static final String[] NAME = {"beds", "halls", "domes"};
    private static final int MAGENTA = 0, VIOLET = 1, LIME = 2, LIGHTBLUE = 3;

    private static GardensField g;
    private static Terrain t;
    private static final int[][] AT = new int[TILES][];
    private static final Tile[] MADE = new Tile[TILES];
    /** The groves of the first two tiles. */
    private static final GardensGrove[] GROVE = new GardensGrove[2];

    @BeforeAll
    static void makeThem() throws Exception {
        t = GardensFieldTest.terrain();
        g = t.gardens;
        for (GardensGrove o : g.plan.grovesNear(false, -900, -900, 900, 900, 0)) {
            int w = o.band == GardensGrove.BEDS ? BEDS : HALLS, x = Math.floorDiv((int) Math.floor(o.x), TB), z = Math.floorDiv((int) Math.floor(o.z), TB);
            if (GROVE[w] == null || o.open * middle(o) > GROVE[w].open * middle(GROVE[w])) {
                GROVE[w] = o;
                AT[w] = new int[]{x * TB, z * TB};
            }
        }
        // the tile whose vents light the most of the bottom: the first of a few round the origin with a good many live ones
        AT[DOMES] = new int[]{-3 * TB, -4 * TB};
        each(k -> MADE[k] = tile(k, 0));
    }

    /** 1 for a grove in the middle of a tile, less for one that runs over its edge. */
    private static double middle(GardensGrove o) {
        double a = Math.abs(o.x - (Math.floor(o.x / TB) + 0.5) * TB), b = Math.abs(o.z - (Math.floor(o.z / TB) + 0.5) * TB);
        return Math.min(1, (TB / 2.0 - Math.max(a, b)) / 30);
    }

    private interface Job { void run(int k) throws Exception; }

    /** Runs a job for each tile, side by side. */
    private static void each(Job j) throws Exception {
        ExecutorService ex = Executors.newFixedThreadPool(TILES);
        try {
            List<Future<?>> all = new ArrayList<>();
            for (int k = 0; k < TILES; k++) {
                int tile = k;
                all.add(ex.submit(() -> {
                    j.run(tile);
                    return null;
                }));
            }
            for (Future<?> f : all) f.get();
        } finally {
            ex.shutdownNow();
        }
    }

    /** A tile, made over the game's window or over one reaching {@code more} columns farther on its low sides. */
    private static Tile tile(int k, int more) {
        int x = AT[k][0], z = AT[k][1], n = TB + 2 * BM + more;
        return g.makeTile(x, z, x - BM - more, z - BM - more, n, n);
    }

    private static int at(Tile tile, int i, int y, int j) { return tile.blocks[(i * TB + j) * SY + y] & 0xFF; }

    // ------------------------------------------------------------------------------------------------ where they lie

    /**
     * In every world there are groves on the top level and, fewer, in the middle, none at the bottom: small places on open
     * ground, clear of each other, of the hollows, of the ways into the layer and of every vent.
     */
    @Test
    void grovesLieInTheUpperTwoLevelsAwayFromVents() {
        for (long seed : new long[]{1, 12345, 8675309}) {
            GardensField f = new Terrain(TerrainSettings.defaults(), -64, seed).gardens;
            int[] n = new int[3];
            double least = 99, reach = 700;
            List<GardensGrove> all = f.plan.grovesNear(false, -reach, -reach, reach, reach, 0);
            for (GardensGrove o : all) {
                n[o.band]++;
                String who = "seed " + seed + ": " + o;
                assertTrue(o.band == GardensGrove.HALLS || o.band == GardensGrove.BEDS, who);
                assertTrue(2 * o.rz > 30 && 2 * o.rx < 60, who + " has the wrong size");
                assertTrue(o.open >= 0.66, who + " is mostly rock");
                assertTrue(f.plan.gates.near(o.x, o.z, o.R() + 20).isEmpty(), who + " lies on a way into the layer");
                for (GardensGrove p : all) assertTrue(p == o || p.k != o.k || Math.hypot(p.x - o.x, p.z - o.z) > 40, who + " and " + p + " meet");
                for (GardensHollow h : f.hollowsNear(o.x - 60, o.z - 60, o.x + 60, o.z + 60))
                    assertTrue(h.k != o.k || Math.hypot(h.x - o.x, h.z - o.z) > o.R() + h.R(), who + " and a hollow meet");
            }
            // the vents of a few of them: the feet of all that stand on their storey
            int looked = 0;
            for (GardensGrove o : all) {
                if (o.band != GardensGrove.HALLS || looked++ >= 4) continue;
                for (GardensSites.Site s : f.ventsNear(o.x - 60, o.z - 60, o.x + 60, o.z + 60)) {
                    double x = s.x + f.gv.ox, z = s.z + f.gv.oz;
                    if (s.k == o.k) least = Math.min(least, o.out(x, z) - s.Rf);
                }
            }
            double km = 4 * reach * reach / 1e6;
            System.out.printf(Locale.ROOT, "grovesLieInTheUpperTwoLevelsAwayFromVents: seed %d, %.0f a square kilometre in the beds, %.0f in the halls, the nearest vent's foot %.0f blocks off%n",
                    seed, n[2] / km, n[1] / km, least);
            assertTrue(n[2] > 25 * km && n[1] > 10 * km && n[1] < n[2], "seed " + seed + ": groves by level " + Arrays.toString(n));
            assertTrue(least >= 10, "seed " + seed + ": a vent stands " + least + " blocks from a grove");
        }
    }

    /**
     * Every grove is one room, high enough for giants, with no shaft through its roof or its floor: rubble would run into it
     * from there and fill it (as it did in one of four in the Seep Beds before they had rooms of their own).
     */
    @Test
    void everyGroveIsOneOpenRoom() {
        List<GardensGrove> all = new ArrayList<>(g.plan.grovesNear(false, -500, -500, 500, 500, 0));
        assertTrue(all.size() > 30, "few groves: " + all.size());
        double lowest = 99;
        int[] looked = new int[3];
        for (GardensGrove o : all) {
            if (looked[o.band]++ >= 12) continue;
            double tall = 0;
            int n = 0;
            for (int a = -30; a <= 30; a += 5) for (int c = -30; c <= 30; c += 5) {
                int x = (int) Math.floor(o.x) + a, z = (int) Math.floor(o.z) + c;
                double out = o.out(x, z);
                if (out >= 0) continue;
                PCol col = g.passB.col(x, z);
                String where = o + " at " + x + " " + z;
                if (out < -3) assertTrue(col.rooms(o.k), "rock in " + where);
                assertTrue(o.k == GardensPlan.K - 1 || col.ceil[o.k] < col.floor[o.k + 1] - 3, "a shaft up from " + where);
                assertTrue(o.k == 0 || !col.foot(o.k - 1) || col.ceil[o.k - 1] < col.floor[o.k] - 3, "a shaft down from " + where);
                tall += col.ceil[o.k] - col.floor[o.k];
                n++;
            }
            tall /= n;
            assertTrue(tall > 6, o + " is only " + tall + " high");
            lowest = Math.min(lowest, tall);
        }
        System.out.printf(Locale.ROOT, "everyGroveIsOneOpenRoom: of %d in the halls and %d in the beds the lowest is %.1f high in the mean%n", Math.min(12, looked[1]), Math.min(12, looked[2]), lowest);
    }

    /** The biome is the grove's own ground on its own level, and nowhere else. */
    @Test
    void theBiomeIsTheGrovesGround() {
        int bottom = t.shape.bottom(Terrain.GARDENS);
        for (GardensGrove o : GROVE) {
            int in = 0;
            for (int a = -40; a <= 40; a += 4) for (int c = -40; c <= 40; c += 4) {
                int x = (int) Math.floor(o.x) + a, z = (int) Math.floor(o.z) + c;
                PCol col = g.passB.col(x, z);
                int row = (int) Math.floor(col.floor[o.k]) + 2;
                DeepBiome b = t.biomeAt(x, bottom + row, z);
                boolean inside = o.out(x, z) < 0;
                if (inside) in++;
                assertEquals(inside, b == DeepBiome.BLACKLIGHT_GROVES, o + ": " + b + " at " + x + " " + row + " " + z);
                if (o.k > 0) assertTrue(t.biomeAt(x, bottom + (int) Math.floor(col.floor[o.k - 1]) + 1, z) != DeepBiome.BLACKLIGHT_GROVES || col.floor[o.k] - col.floor[o.k - 1] < 8, "the level under " + o);
            }
            assertTrue(in > 50, "few of the places are in " + o);
        }
    }

    // ------------------------------------------------------------------------------------------------ what grows there

    /** The caps grow in the groves alone, and no neon, no glow cap and no vent's worms grow in them. */
    @Test
    void theCapsKeepToTheirGroves() {
        for (int k = 0; k < 2; k++) {
            int small = 0, giant = 0, strays = 0;
            List<String> bad = new ArrayList<>();
            for (int i = 0; i < TB; i++) for (int j = 0; j < TB; j++) for (int y = 2; y < SY - 4; y++) {
                int c = at(MADE[k], i, y, j) & 31, x = AT[k][0] + i, z = AT[k][1] + j;
                GardensGrove here = g.groveAt(x, y, z);
                boolean in = here != null && !here.seep;
                if (c == C_BLCAP) small++;
                if (c == C_BCAP) giant++;
                // a giant at the edge may lean out of it, and its shelves hang over its line
                if (!in && (c == C_BLCAP || c == C_BCAP)) {
                    double out = 99;
                    for (GardensGrove o : g.plan.grovesNear(false, x, z, x, z, 12)) out = Math.min(out, o.out(x, z));
                    if (out > (c == C_BCAP ? 8 : 5)) bad.add("a cap " + out + " blocks out of the groves at " + x + " " + y + " " + z);
                    else strays++;
                }
                if (in && (c == C_CAP || c == C_MAT || c == C_WORM || c == C_CROWN || c == C_LIVE)) bad.add("code " + c + " in a grove at " + x + " " + y + " " + z);
            }
            System.out.printf(Locale.ROOT, "theCapsKeepToTheirGroves: %s, %d small ones, %d blocks of giants' caps, %d blocks over the line%n", GROVE[k], small, giant, strays);
            assertTrue(bad.isEmpty(), bad.size() + ": " + String.join("\n", bad.subList(0, Math.min(12, bad.size()))));
            assertTrue(small > 80 && giant > 200, "a poor grove: " + small + " small caps and " + giant + " blocks of giants");
        }
    }

    /** What lives on 1000 floor blocks of a level, by what it is: neon mats, grass, glow caps' blocks, tube worms, lights and threads; and the neons' colours. */
    private static double[][] level(int k, int band, int[] colours) {
        Tile tile = MADE[k];
        double[] n = new double[6];
        int floors = 0;
        for (int i = 0; i < TB; i++) for (int j = 0; j < TB; j++) for (int y = 2; y < SY - 4; y++) {
            int x = AT[k][0] + i, z = AT[k][1] + j;
            if (tile.bandAt(x, y, z) != band) continue;
            int p = at(tile, i, y, j), c = p & 31, colour = p >> 5 & 3;
            int what = c == C_MAT || c == C_MATE ? 0 : c == C_GRASS || c == C_TALLG ? 1 : c == C_CAP ? 2 : c == C_WORM ? 3 : c == C_THREAD ? colour == SILK ? 5 : 4 : -1;
            if (what >= 0) n[what]++;
            if (what >= 0 && what < 3) colours[colour]++;
            if ((c == C_OIL || holds(c)) && airy(at(tile, i, y + 1, j) & 31) && airy(at(tile, i, y + 2, j) & 31)) floors++;
        }
        for (int e = 0; e < n.length; e++) n[e] *= 1000.0 / Math.max(1, floors);
        return new double[][]{n, {floors}};
    }

    /**
     * Quiet on top, richest at the bottom, each level in its own neon: light blue in the Seep Beds, violet and light blue in
     * the Chimney Halls, magenta and violet in the Vent Domes; lime by the vents that lead down alone.
     */
    @Test
    void eachLevelHasItsOwnLookAndGrowsRicherGoingDown() {
        double[] rich = new double[3];
        for (int band = 0; band < 3; band++) {
            int[] colours = new int[4];
            double[] n = new double[6];
            for (int k = 0; k < TILES; k++) {
                double[] a = level(k, band, colours)[0];
                for (int e = 0; e < n.length; e++) n[e] += a[e] / TILES;
            }
            System.out.printf(Locale.ROOT, "eachLevelHasItsOwnLookAndGrowsRicherGoingDown: %s, a 1000 floor blocks: mats %.0f, grass %.0f, glow caps %.0f, worms %.0f, lights %.0f, threads %.0f; magenta %d, violet %d, lime %d, light blue %d%n",
                    band == 0 ? "domes" : band == 1 ? "halls" : "beds", n[0], n[1], n[2], n[3], n[4], n[5], colours[0], colours[1], colours[2], colours[3]);
            rich[band] = n[0] + n[1] + n[2] + n[3];
            double all = 0;
            for (int c : colours) all += c;
            // a garden near a level's border may keep the colour of the level it reaches from
            if (band == 0) assertTrue(colours[LIGHTBLUE] < 0.02 * all, "light blue in the domes: " + Arrays.toString(colours));
            if (band == 1) assertTrue(colours[MAGENTA] < 0.12 * all, "magenta in the halls: " + Arrays.toString(colours));
            if (band == 2 && all > 0) assertTrue(colours[MAGENTA] + colours[VIOLET] < 0.02 * all + 3, "magenta and violet in the beds: " + Arrays.toString(colours));
            if (band == 2) assertEquals(0, n[2], "glow caps in the beds");
        }
        assertTrue(rich[0] > 3 * rich[1] && rich[1] > 4 * rich[2], "the levels do not grow richer going down: " + Arrays.toString(rich));
    }

    /** Every stem holds a cap up, and stands on the ground or on more of itself; the lowest block of a cap is all its gills. */
    @Test
    void everyGiantStandsUnderItsCap() {
        for (int k = 0; k < TILES; k++) {
            Tile tile = MADE[k];
            List<String> bad = new ArrayList<>();
            int stems = 0;
            for (int i = 2; i < TB - 2; i++) for (int j = 2; j < TB - 2; j++) for (int y = 3; y < SY - 4; y++) {
                if ((at(tile, i, y, j) & 31) != C_STEM) continue;
                int up = at(tile, i, y + 1, j) & 31, down = at(tile, i, y - 1, j) & 31;
                String where = " at " + (AT[k][0] + i) + " " + y + " " + (AT[k][1] + j);
                if (up != C_STEM && up != C_CAP && up != C_BCAP && !beside(tile, i, y + 1, j) && !beside(tile, i, y, j)) bad.add("a stem that ends under nothing (" + up + ")" + where);
                if (up == C_CAP || up == C_BCAP) stems++;
                if (down != C_STEM && !holds(down) && !beside(tile, i, y - 1, j)) bad.add("a stem on nothing (" + down + ")" + where);
                if (down == C_CAP || down == C_BCAP) bad.add("a giant on another's cap" + where);
            }
            System.out.println("everyGiantStandsUnderItsCap: " + stems + " giants in the tile of the " + NAME[k]);
            assertTrue(bad.isEmpty(), NAME[k] + ", " + bad.size() + ": " + String.join("\n", bad.subList(0, Math.min(12, bad.size()))));
            assertTrue(stems >= 5, "few giants in the tile of the " + NAME[k] + ": " + stems);
        }
    }

    /** Whether a stem goes on in one of the four columns beside this one at a row (the bend of a stem, a foot beside it). */
    private static boolean beside(Tile tile, int i, int y, int j) {
        for (int[] e : GardensGiants.FOUR) if ((at(tile, i + e[0], y, j + e[1]) & 31) == C_STEM) return true;
        return false;
    }

    /** The caps, the lights and the threads all hold on to something. */
    @Test
    void whatGrowsHoldsOnToSomething() throws Exception {
        List<String> bad = java.util.Collections.synchronizedList(new ArrayList<>());
        int[][] n = new int[TILES][4];
        each(k -> {
            Tile tile = MADE[k];
            for (int i = 1; i < TB - 1; i++) for (int j = 1; j < TB - 1; j++) for (int y = 2; y < SY - 2; y++) {
                int p = at(tile, i, y, j), c = p & 31, colour = p >> 5 & 3;
                String where = " at " + (AT[k][0] + i) + " " + y + " " + (AT[k][1] + j);
                if (c == C_BLCAP) {
                    boolean wall = (p & PLANT_BIT) != 0, held = !wall && holds(at(tile, i, y - 1, j) & 31);
                    if (wall) for (int[] d : GardensGiants.FOUR) held |= holds(at(tile, i + d[0], y, j + d[1]) & 31);
                    n[k][wall ? 1 : 0]++;
                    if (!held) bad.add("a small cap on nothing" + where);
                    if (colour > 2) bad.add("a small cap of " + (colour + 1) + where);
                } else if (c == C_THREAD) {
                    int over = at(tile, i, y + 1, j);
                    boolean silk = colour == SILK;
                    n[k][silk ? 3 : 2]++;
                    if (!silk && (over & 31) == C_THREAD) bad.add("glowworms under a thread" + where);
                    if (!silk && !holds(over & 31)) bad.add("glowworms under code " + (over & 31) + where);
                } else if (c == C_BCAP && (p >> 5) > 7) bad.add("no such gills" + where);
            }
        });
        System.out.println("whatGrowsHoldsOnToSomething: caps on floors, on walls, glowworms, threads by tile " + Arrays.deepToString(n));
        assertTrue(bad.isEmpty(), bad.size() + ": " + String.join("\n", bad.subList(0, Math.min(20, bad.size()))));
        assertTrue(n[BEDS][0] > 60 && n[HALLS][0] > 60 && n[BEDS][1] + n[HALLS][1] > 20, "few caps in the groves");
        assertTrue(n[BEDS][2] > 50 && n[HALLS][2] > 20, "few lights over the upper levels");
    }

    /** The gills run outward from a cap's middle: the eight ways point the way their column lies, either way round. */
    @Test
    void theGillsRunOutward() {
        double[] angle = {0, 26.565, 45, 63.435, 90, 116.565, 135, 153.435};
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            if (dx == 0 && dz == 0) continue;
            double a = Math.toDegrees(Math.atan2(dz, dx)), off = Math.abs(((a - angle[GardensGiants.gills(dx, dz)]) % 180 + 270) % 180 - 90);
            assertTrue(off < 14, dx + " " + dz + ": gills " + GardensGiants.gills(dx, dz) + " are " + off + " degrees off");
        }
        // and a glow cap's blocks keep both their colour and their way
        Tile tile = MADE[DOMES];
        int[] ways = new int[8], colours = new int[4];
        for (int i = 0; i < TB; i++) for (int j = 0; j < TB; j++) for (int y = 0; y < SY; y++) {
            int p = tile.code(AT[DOMES][0] + i, y, AT[DOMES][1] + j);
            if ((p & 31) != C_CAP) continue;
            ways[p >> GILLS_AT & 7]++;
            colours[p >> 5 & 3]++;
        }
        for (int w : ways) assertTrue(w > 0, "no glow cap's gills run one of the eight ways: " + Arrays.toString(ways));
        assertTrue(colours[MAGENTA] + colours[VIOLET] > 100, "glow caps by colour: " + Arrays.toString(colours));
    }

    /** A tile is the same made over a wider window: the groves, the giants, the huddles and the lights agree at the seams. */
    @Test
    void theirTilesAgreeAtTheirSeams() throws Exception {
        each(k -> {
            Tile wide = tile(k, 56);
            assertArrayEquals(MADE[k].blocks, wide.blocks, "the tile of the " + NAME[k] + " at " + Arrays.toString(AT[k]));
            assertArrayEquals(MADE[k].capAt, wide.capAt, "the glow caps of the " + NAME[k]);
            assertArrayEquals(MADE[k].capGills, wide.capGills, "the glow caps' gills of the " + NAME[k]);
        });
    }
}
