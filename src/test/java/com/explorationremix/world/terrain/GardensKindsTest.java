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
import static com.explorationremix.world.terrain.GardensKinds.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The kinds of garden in the Deep Gardens (0.48.2; Taran: "The Deep Gardens could probably have more variety and maybe biome
 * transitions like in the overworld, but try to keep its identity the same. I like how the Deep Gardens right now start out
 * kind of quiet and get more interesting as you descend."): each keeps its share, they run over into each other, each grows
 * what is its own and more of it further down, and what grows holds on to something and agrees at the tiles' seams.
 */
class GardensKindsTest {
    private static final String[] NAME = {"neon", "blacklight", "starlit", "plumes"};
    /** Things that are counted: glow mats, grass, small caps, giants' caps, glowworms, threads, oil, tube worms, glowing tips. */
    private static final int MATS = 0, GRASS = 1, CAPS = 2, GIANTS = 3, WORMS = 4, THREADS = 5, OIL = 6, TUBES = 7, TIPS = 8, ORES = 9, FLOOR = 10, N = 11;
    private static final String[] THING = {"mats", "grass", "caps", "giants", "glowworms", "threads", "oil", "tube worms", "tips", "ores"};

    private static Terrain t;
    private static GardensField g;
    /** For each kind the tile near the origin that holds the most of it. */
    private static final int[][] TILE = new int[COUNT][];
    /** Those tiles as the game makes them. */
    private static final Tile[] MADE = new Tile[COUNT];

    @BeforeAll
    static void makeThem() throws Exception {
        t = GardensFieldTest.terrain();
        g = t.gardens;
        double[] most = new double[COUNT], w = new double[COUNT];
        for (int a = -6; a < 6; a++) for (int c = -6; c < 6; c++) {
            double[] sum = new double[COUNT];
            for (int i = 8; i < TB; i += 16) for (int j = 8; j < TB; j += 16) {
                g.plan.kinds.weights(a * TB + i, c * TB + j, w);
                for (int k = 0; k < COUNT; k++) sum[k] += w[k] / 64;
            }
            for (int k = 0; k < COUNT; k++) if (sum[k] > most[k]) {
                most[k] = sum[k];
                TILE[k] = new int[]{a * TB, c * TB};
            }
        }
        System.out.println("GardensKindsTest: shares of the tiles " + Arrays.toString(most) + " at " + Arrays.deepToString(TILE));
        for (double m : most) assertTrue(m > 0.7, "no tile that is mostly of one kind: " + Arrays.toString(most));
        each(k -> MADE[k] = tile(k, 0));
    }

    private interface Job { void run(int k) throws Exception; }

    /** Runs a job for each kind, four at a time. */
    private static void each(Job j) throws Exception {
        ExecutorService ex = Executors.newFixedThreadPool(COUNT);
        try {
            List<Future<?>> all = new ArrayList<>();
            for (int k = 0; k < COUNT; k++) {
                int kind = k;
                all.add(ex.submit(() -> {
                    j.run(kind);
                    return null;
                }));
            }
            for (Future<?> f : all) f.get();
        } finally {
            ex.shutdownNow();
        }
    }

    /** A kind's tile, made over the game's window or over one reaching {@code more} columns farther on its low sides. */
    private static Tile tile(int kind, int more) {
        int x = TILE[kind][0], z = TILE[kind][1], n = TB + 2 * BM + more;
        return g.makeTile(x, z, x - BM - more, z - BM - more, n, n);
    }

    private static int at(Tile tile, int i, int y, int j) { return tile.blocks[(i * TB + j) * GardensPlan.SY + y] & 0xFF; }

    // ------------------------------------------------------------------------------------------------ the lands

    /** Over 9 square kilometres each kind has about the share it is dealt, the neon gardens the most, for any seed. */
    @Test
    void eachKindKeepsItsShare() {
        for (long seed : new long[]{1, 12345, 8675309}) {
            GardensKinds kinds = new Terrain(TerrainSettings.defaults(), -64, seed).gardens.plan.kinds;
            double[] n = new double[COUNT];
            int all = 0;
            for (int x = -1500; x < 1500; x += 10) for (int z = -1500; z < 1500; z += 10) {
                n[kinds.at(x, z)]++;
                all++;
            }
            double last = 0;
            for (int k = 0; k < COUNT; k++) {
                n[k] /= all;
                assertEquals(UPTO[k] - last, n[k], 0.05, "seed " + seed + ", " + NAME[k] + " of " + Arrays.toString(n));
                last = UPTO[k];
            }
        }
    }

    /**
     * The kinds run over into each other: their weights add up to 1 everywhere, they never step (the most a weight changes
     * from a column to the next is a small part), and between two lands lies a belt of columns that belong to both, about a
     * third of the ground in all.
     */
    @Test
    void theyRunOverIntoEachOther() {
        double[] w = new double[COUNT], v = new double[COUNT];
        double step = 0;
        int mixed = 0, all = 0;
        for (int z = -900; z < 900; z += 37) for (int x = -900; x < 900; x++) {
            g.plan.kinds.weights(x, z, w);
            double sum = 0, most = 0;
            for (int k = 0; k < COUNT; k++) {
                sum += w[k];
                most = Math.max(most, w[k]);
                if (x > -900) step = Math.max(step, Math.abs(w[k] - v[k]));
            }
            assertEquals(1, sum, 1e-9);
            all++;
            if (most < 0.9) mixed++;
            System.arraycopy(w, 0, v, 0, COUNT);
        }
        double share = mixed / (double) all;
        System.out.printf(Locale.ROOT, "theyRunOverIntoEachOther: %.1f%% of the columns belong to two kinds or more, the greatest step %.3f%n", 100 * share, step);
        assertTrue(step < 0.25, "the greatest step from a column to the next: " + step);
        assertTrue(share > 0.12 && share < 0.45, "the share of columns that belong to two kinds: " + share);
    }

    /** The weights a tile works with do not depend on its window, and are the columns' own but for a little blending. */
    @Test
    void aWindowHoldsTheColumnsOwnWeights() {
        float[][] a = g.plan.kinds.window(-131, 57, 90, 70), b = g.plan.kinds.window(-147, 40, 130, 101);
        double[] w = new double[COUNT];
        double off = 0;
        for (int i = 0; i < 90; i++) for (int j = 0; j < 70; j++) {
            g.plan.kinds.weights(-131 + i, 57 + j, w);
            for (int k = 0; k < COUNT; k++) {
                assertEquals(a[k][i * 70 + j], b[k][(i + 16) * 101 + j + 17], 0f, "windows differ at " + i + " " + j);
                off = Math.max(off, Math.abs(a[k][i * 70 + j] - w[k]));
            }
        }
        assertTrue(off < 0.2, "a window's weights stray from the columns' by " + off);
    }

    // ------------------------------------------------------------------------------------------------ what grows there

    /** What grows on or over 1000 floor blocks of a kind's tile, by band. */
    private static double[][] count(int kind) {
        double[][] n = new double[3][N];
        Tile tile = MADE[kind];
        for (int i = 0; i < TB; i++) for (int j = 0; j < TB; j++) {
            int x = TILE[kind][0] + i, z = TILE[kind][1] + j;
            if (g.kindOf(x, z) != kind) continue;
            for (int y = 2; y < GardensPlan.SY - 4; y++) {
                int p = at(tile, i, y, j), c = p & 31, colour = p >> 5 & 3;
                double[] to = n[tile.bandAt(x, y, z)];
                switch (c) {
                    case C_MAT, C_MATE -> to[MATS]++;
                    case C_GRASS, C_TALLG -> to[GRASS]++;
                    case C_BLCAP -> to[CAPS]++;
                    case C_BCAP -> to[GIANTS]++;
                    case C_THREAD -> to[colour == SILK ? THREADS : WORMS]++;
                    case C_OIL -> to[OIL]++;
                    case C_WORM -> to[TUBES]++;
                    case C_TIP -> to[TIPS]++;
                    case C_ORE -> to[ORES]++;
                    default -> {}
                }
                if ((c == C_OIL || holds(c)) && airy(at(tile, i, y + 1, j) & 31) && airy(at(tile, i, y + 2, j) & 31)) to[FLOOR]++;
            }
        }
        for (double[] b : n) for (int k = 0; k < FLOOR; k++) b[k] *= 1000 / Math.max(1, b[FLOOR]);
        return n;
    }

    /**
     * Each kind of garden grows what is its own, thickest in the Vent Domes at the bottom and only hinted at in the Seep
     * Beds on top; the neon gardens stay what the Deep Gardens were.
     */
    @Test
    void eachGrowsItsOwnAndMoreOfItFurtherDown() throws Exception {
        double[][][] n = new double[COUNT][][];
        each(k -> n[k] = count(k));
        StringBuilder s = new StringBuilder(String.format("%-24s", "per 1000 floors"));
        for (String thing : THING) s.append(String.format("%11s", thing));
        for (int k = 0; k < COUNT; k++) for (int b = 0; b < 3; b++) {
            s.append(String.format("%n%-24s", NAME[k] + (b == 0 ? " domes" : b == 1 ? " halls" : " beds") + " (" + (int) n[k][b][FLOOR] + ")"));
            for (int i = 0; i < THING.length; i++) s.append(String.format(Locale.ROOT, "%11.1f", n[k][b][i]));
        }
        System.out.println(s);
        for (int b = 0; b < 2; b++) {
            String band = b == 0 ? " in the Vent Domes" : " in the Chimney Halls";
            // each one's own, against the neon gardens
            assertTrue(n[BLACKLIGHT][b][CAPS] > 4 * n[NEON][b][CAPS] && n[BLACKLIGHT][b][CAPS] > 25, "blacklight caps" + band);
            assertTrue(n[BLACKLIGHT][b][GIANTS] > 25 && n[BLACKLIGHT][b][GIANTS] > 5 * n[NEON][b][GIANTS], "giant blacklight caps" + band);
            assertTrue(n[BLACKLIGHT][b][MATS] < 0.8 * n[NEON][b][MATS], "the groves are dusky" + band);
            assertTrue(n[STARLIT][b][WORMS] > 2 * n[NEON][b][WORMS], "glowworms" + band);
            assertTrue(n[STARLIT][b][THREADS] > 1.5 * n[NEON][b][THREADS], "threads" + band);
            assertTrue(n[PLUMES][b][TIPS] > 1.5 * n[NEON][b][TIPS] && n[PLUMES][b][TUBES] > 8, "small chimneys and their worms" + band);
            // and every kind has a few glowworms among its threads
            for (int k = 0; k < COUNT; k++) assertTrue(n[k][b][WORMS] > 0 && n[k][b][THREADS] > 0, NAME[k] + ": glowworms and threads" + band);
        }
        // the grass stays the neon gardens' most common plant: fewer threads over it
        assertTrue(n[NEON][0][THREADS] + n[NEON][0][WORMS] < 0.5 * n[NEON][0][GRASS], "threads over the neon's meadows");
        // quiet on top, richest at the bottom
        assertTrue(n[BLACKLIGHT][0][CAPS] > n[BLACKLIGHT][2][CAPS], "caps from the top down");
        for (int k = 0; k < COUNT; k++) {
            assertEquals(0, n[k][2][GIANTS], NAME[k] + ": giant caps in the Seep Beds");
            assertTrue(n[k][2][TIPS] < 0.2 * n[k][0][TIPS] + 1, NAME[k] + ": tips in the Seep Beds");
            double[] rich = new double[3];
            for (int b = 0; b < 3; b++) rich[b] = n[k][b][MATS] + n[k][b][GRASS] + n[k][b][CAPS] + n[k][b][GIANTS] + n[k][b][TUBES] + n[k][b][TIPS];
            assertTrue(rich[0] > rich[1] && rich[1] > 1.5 * rich[2], NAME[k] + " does not grow richer going down: " + Arrays.toString(rich));
        }
    }

    /** The caps, the glowworms and the small chimneys' worms all hold on to something. */
    @Test
    void whatGrowsHoldsOnToSomething() throws Exception {
        List<String> bad = java.util.Collections.synchronizedList(new ArrayList<>());
        int[][] n = new int[COUNT][4];
        each(k -> {
            Tile tile = MADE[k];
            int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int i = 1; i < TB - 1; i++) for (int j = 1; j < TB - 1; j++) for (int y = 2; y < GardensPlan.SY - 2; y++) {
                int p = at(tile, i, y, j), c = p & 31, colour = p >> 5 & 3;
                String where = " at " + (TILE[k][0] + i) + " " + y + " " + (TILE[k][1] + j);
                if (c == C_BLCAP) {
                    boolean wall = (p & PLANT_BIT) != 0, held = !wall && holds(at(tile, i, y - 1, j) & 31);
                    if (wall) for (int[] d : side) held |= holds(at(tile, i + d[0], y, j + d[1]) & 31);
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
        System.out.println("whatGrowsHoldsOnToSomething: caps on floors, on walls, glowworms, threads by kind " + Arrays.deepToString(n));
        assertTrue(bad.isEmpty(), bad.size() + ": " + String.join("\n", bad.subList(0, Math.min(20, bad.size()))));
        assertTrue(n[BLACKLIGHT][0] > 200 && n[BLACKLIGHT][1] > 100, "few caps in the groves");
    }

    /** The gills run outward from a cap's middle: the eight ways point the way their column lies, either way round. */
    @Test
    void theGillsRunOutward() {
        double[] angle = {0, 26.565, 45, 63.435, 90, 116.565, 135, 153.435};
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            if (dx == 0 && dz == 0) continue;
            double a = Math.toDegrees(Math.atan2(dz, dx)), off = Math.abs(((a - angle[GardensGroves.gills(dx, dz)]) % 180 + 270) % 180 - 90);
            assertTrue(off < 14, dx + " " + dz + ": gills " + GardensGroves.gills(dx, dz) + " are " + off + " degrees off");
        }
    }

    /** A tile of each kind is the same made over a wider window: the kinds, the giants, the huddles, the chimneys and the glowworms agree at the seams. */
    @Test
    void theirTilesAgreeAtTheirSeams() throws Exception {
        each(k -> assertArrayEquals(MADE[k].blocks, tile(k, 56).blocks, NAME[k] + "'s tile at " + Arrays.toString(TILE[k])));
    }
}
