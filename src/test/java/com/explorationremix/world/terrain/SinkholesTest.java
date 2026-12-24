package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of the sinkholes (0.31.3; Taran, 1 Dec: "Fix caves overlapping with sinkholes", "Fix floating stone over
 * sinkholes") in the made-up world of {@link EntrancesTest}, with the pack's caves of {@link UpperMergeTest}, built as
 * the deep world builds it:
 * <ul>
 *     <li>every pit opens as one mouth, and round its centre it is open from its lake to the sky;</li>
 *     <li>no rock floats in or round a pit: every piece of rock the pit decides, in a box round it, holds to the box's
 *     sides or bottom;</li>
 *     <li>nothing else opens into a pit's shaft or its lake: other caves, ours and the pack's, meet it only at the undercut
 *     round its foot;</li>
 *     <li>no rock lies on a lake's water;</li>
 *     <li>pits still differ in size, overhang, undercut and flutes.</li>
 * </ul>
 * The first two hold with every rim as soft as it gets too (0.45.8, the slumped rims).
 */
class SinkholesTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64, HALF = 1024;
    /** Pits per seed for the block-by-block checks (spread over the square), and the box round each. */
    private static final int BOX_PITS = 6, BOX = 36;
    private static final EntrancesTest.World WORLD = new EntrancesTest.World();
    private static final Overhead SOFT = new WaysInTest.Soft(1);
    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private static UpperShapes merged(long seed) { return merged(seed, WORLD); }

    private static UpperShapes merged(long seed, Overhead world) { return new UpperShapes(seed, PACK_FLOOR, world, null, UpperMergeTest::pack); }

    /** Open in the world as the deep world builds it: ours, or the pack's where nothing of ours seals the rock. */
    private static boolean open(UpperShapes s, int x, int y, int z) {
        return s.carve(x, y, z) < 0 || UpperMergeTest.pack(x, y, z) < 0 && !(s.formation(x, y, z) != 0 || s.rim(x, y, z) || s.pitSeal(x, y, z));
    }

    /** The pits whose centres lie in the square, as {@link UpperShapes#pitsNear} gives them. */
    private static List<int[]> pits(UpperShapes s) {
        List<int[]> out = new ArrayList<>();
        for (int[] p : s.pitsNear(0, 0, (int) Math.ceil(HALF * Math.sqrt(2))))
            if (Math.abs(p[3]) <= HALF && Math.abs(p[4]) <= HALF) out.add(p);
        return out;
    }

    /** Some of the pits, spread through the list (which runs out from the middle). */
    private static List<int[]> some(List<int[]> all) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < BOX_PITS && i < all.size(); i++) out.add(all.get(i * all.size() / BOX_PITS));
        return out;
    }

    private static boolean own(UpperShapes.Col c, int[] p) { return c.sOn && c.sCx == p[0] && c.sCz == p[1]; }

    /**
     * Whether the pit decides a block ({@link UpperShapes#pitDecides}): its own open space within 2 blocks, or the rock it
     * keeps from other caves. Elsewhere in its box, where the warrens' tunnels dip toward the pit, a hall's ceiling, a
     * tunnel and the pack's caves can still meet round a lone lump of rock (the known leftover of 0.32.5, in about one box
     * in twenty over both seeds' 226 pits, as many in 0.37.9 as in 0.36.6), which is not the pit's.
     */
    private static boolean inReach(UpperShapes s, int[] p, int x, int y, int z) {
        UpperShapes.Col c = s.column(x, z);
        return c.sNear && c.sCx == p[0] && c.sCz == p[1] && s.pitDecides(x, y, z);
    }

    /**
     * Every pit opens as one mouth: just under the ground its open space is one piece, 4-connected, holding its centre,
     * and down its centre it is open from just over its lake to the sky (until 0.31.3 a pit could open as two or three
     * lobes that met further down, with big masses of rock hanging between them over the shaft).
     */
    @Test
    void oneMouthEach() { oneMouthEach(WORLD, false); }

    @Test
    void oneMouthEachWithSoftRims() { oneMouthEach(SOFT, true); }

    /** With {@code slopes}, a dip in a slope's turf a block or two deep may lie apart from the mouth, but no hole. */
    private static void oneMouthEach(Overhead world, boolean slopes) {
        for (long seed : SEEDS) {
            UpperShapes s = new UpperShapes(seed, PACK_FLOOR, world);
            List<int[]> pits = pits(s);
            int hollows = 0;
            for (int[] p : pits) {
                String at = "pit of peak " + p[0] + " " + p[1] + " (centre " + p[3] + " " + p[4] + ")";
                if (p[7] == 1) hollows++;
                // down the centre
                UpperShapes.Col m = s.column(p[3], p[4]);
                assertTrue(own(m, p), at + ": its centre is not in it; " + s.describe(p[3], p[4]));
                int top = WORLD.at(p[3], p[4]).y();
                for (int y = p[2] + 2; y < top; y++) assertTrue(s.sinkOpen(p[3], y, p[4]), at + ": rock over its centre at y " + y);
                // the mouth
                int n = 2 * 48 + 1;
                boolean[] mouth = new boolean[n * n];
                int cells = 0;
                for (int i = 0; i < n; i++)
                    for (int k = 0; k < n; k++) {
                        int x = p[3] - 48 + i, z = p[4] - 48 + k;
                        if (!own(s.column(x, z), p)) continue;
                        if (s.sinkOpen(x, WORLD.at(x, z).y() - 1, z)) {
                            mouth[i * n + k] = true;
                            cells++;
                        }
                    }
                boolean[] seen = new boolean[n * n];
                ArrayDeque<Integer> q = new ArrayDeque<>();
                int start = 48 * n + 48, reached = 0;
                assertTrue(mouth[start], at + ": its centre is shut just under the ground");
                q.add(start);
                seen[start] = true;
                while (!q.isEmpty()) {
                    int v = q.poll(), i = v / n, k = v % n;
                    reached++;
                    int[][] nb = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    for (int[] d : nb) {
                        int ii = i + d[0], kk = k + d[1];
                        if (ii < 0 || kk < 0 || ii >= n || kk >= n) continue;
                        int w = ii * n + kk;
                        if (mouth[w] && !seen[w]) {
                            seen[w] = true;
                            q.add(w);
                        }
                    }
                }
                if (slopes) for (int v = 0; v < mouth.length; v++) {
                    int x = p[3] - 48 + v / n, z = p[4] - 48 + v % n;
                    if (mouth[v] && !seen[v] && !s.sinkOpen(x, WORLD.at(x, z).y() - 3, z)) cells--;
                }
                assertEquals(cells, reached, at + ": its mouth opens in more than one piece");
            }
            System.out.printf("seed %d: %d pits in %d x %d (%d desert hollows), each one mouth, open down its centre%n", seed, pits.size(), 2 * HALF,
                    2 * HALF, hollows);
            assertTrue(pits.size() >= 12, "only " + pits.size() + " pits");
            assertTrue(hollows > 0 && hollows < pits.size(), hollows + " hollows of " + pits.size() + " pits");
        }
    }

    /**
     * No rock floats in or round a pit, the pack's caves merged in: in a box round each of some pits, from under its lake
     * to over the ground, every piece of rock the pit decides ({@link #inReach}) holds to the box's sides or bottom
     * (0.30.5 left a strip of rock on a lake where its top level could not hold, and single blocks at the rim and on shelf
     * tips).
     */
    @Test
    void noRockFloats() { noRockFloats(WORLD); }

    @Test
    void noRockFloatsWithSoftRims() { noRockFloats(SOFT); }

    private static void noRockFloats(Overhead world) {
        for (long seed : SEEDS) {
            UpperShapes s = merged(seed, world);
            int boxes = 0, beyond = 0;
            for (int[] p : some(pits(s))) {
                int x0 = p[3] - BOX, z0 = p[4] - BOX, n = 2 * BOX + 1, y0 = p[2] - 8, ground = Integer.MIN_VALUE;
                for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) ground = Math.max(ground, WORLD.at(x0 + i, z0 + k).y());
                int h = ground + 6 - y0 + 1;
                boolean[] solid = new boolean[n * n * h];
                for (int i = 0; i < n; i++)
                    for (int k = 0; k < n; k++)
                        for (int j = 0; j < h; j++) solid[(j * n + k) * n + i] = !open(s, x0 + i, y0 + j, z0 + k);
                boolean[] held = new boolean[solid.length];
                ArrayDeque<Integer> q = new ArrayDeque<>();
                for (int v = 0; v < solid.length; v++) {
                    int i = v % n, k = (v / n) % n, j = v / n / n;
                    if (solid[v] && (i == 0 || k == 0 || i == n - 1 || k == n - 1 || j == 0)) {
                        held[v] = true;
                        q.add(v);
                    }
                }
                while (!q.isEmpty()) {
                    int v = q.poll(), i = v % n, k = (v / n) % n, j = v / n / n;
                    for (int[] d : SIDES) {
                        int ii = i + d[0], jj = j + d[1], kk = k + d[2];
                        if (ii < 0 || kk < 0 || jj < 0 || ii >= n || kk >= n || jj >= h) continue;
                        int w = (jj * n + kk) * n + ii;
                        if (solid[w] && !held[w]) {
                            held[w] = true;
                            q.add(w);
                        }
                    }
                }
                int loose = 0;
                String first = null;
                for (int v = 0; v < solid.length; v++) {
                    if (!solid[v] || held[v]) continue;
                    int x = x0 + v % n, z = z0 + (v / n) % n, y = y0 + v / n / n;
                    if (!inReach(s, p, x, y, z)) {
                        beyond++;
                        continue;
                    }
                    if (loose++ == 0) first = x + " " + y + " " + z + ": " + s.describe(x, z);
                }
                assertEquals(0, loose, "loose rock round the pit of peak " + p[0] + " " + p[1] + "; first at " + first);
                boxes++;
            }
            System.out.printf("seed %d: no loose rock the pit decides round %d pits (%d loose blocks elsewhere in their boxes)%n", seed,
                    boxes, beyond);
            assertTrue(boxes >= BOX_PITS, "only " + boxes + " pits looked at");
        }
    }

    /**
     * Nothing else opens into a pit's shaft or its lake, the pack's caves merged in: every open block beside the pit's
     * own open space is the pit's, except in the band of the undercut round its foot (where the warrens' tunnels, which
     * come down to it, and the pack's caves may open onto it) and near the ground (where the pack's caves are never sealed,
     * and the open air lies).
     */
    @Test
    void nothingCrossesAShaft() {
        for (long seed : SEEDS) {
            UpperShapes s = merged(seed);
            int shaft = 0, lake = 0, under = 0;
            String first = null;
            for (int[] p : some(pits(s))) {
                for (int x = p[3] - BOX; x <= p[3] + BOX; x++)
                    for (int z = p[4] - BOX; z <= p[4] + BOX; z++) {
                        UpperShapes.Col c = s.column(x, z);
                        if (!own(c, p)) continue;
                        int top = (int) Math.floor(c.low) - 4;
                        for (int y = p[2] - 1; y <= top; y++) {
                            if (!s.sinkOpen(x, y, z)) continue;
                            for (int[] d : SIDES) {
                                int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                                if (ny > top || s.sinkOpen(nx, ny, nz) || !open(s, nx, ny, nz)) continue;
                                // the pit's own spring, pouring into it from its wall
                                if (s.fluid(nx, ny, nz) == UpperShapes.SPRING) continue;
                                UpperShapes.Col n = s.column(nx, nz);
                                // the same pit's lake, where the shapes' still water is (open, but not the pit's open space)
                                if (s.fluid(nx, ny, nz) == UpperShapes.WATER && own(n, p) && ny >= p[2] - 1 && ny <= p[2]) continue;
                                if (ny <= p[2]) lake++;
                                else if (ny >= p[2] + 10) shaft++;
                                else {
                                    under++;
                                    continue;
                                }
                                if (first == null) first = nx + " " + ny + " " + nz + " beside the pit of peak " + p[0] + " " + p[1] + ": " + s.describe(nx, nz);
                            }
                        }
                    }
            }
            System.out.printf("seed %d: open blocks of other caves beside a pit: %d by its shaft, %d by its lake, %d by its undercut (first: %s)%n", seed,
                    shaft, lake, under, first);
            assertEquals(0, shaft + lake, "other caves open into a pit's shaft or lake; first " + first);
        }
    }

    /**
     * No rock lies on a lake's water: over every block of a pit's lake lies its water or open space (0.30.5 filled a
     * lake's top level with rock where it could not hold, over a level of it that could).
     */
    @Test
    void noRockOnTheLakes() {
        for (long seed : SEEDS) {
            UpperShapes s = merged(seed);
            int water = 0, covered = 0, lakes = 0;
            String first = null;
            for (int[] p : pits(s)) {
                boolean any = false;
                for (int x = p[3] - 48; x <= p[3] + 48; x++)
                    for (int z = p[4] - 48; z <= p[4] + 48; z++) {
                        if (!own(s.column(x, z), p)) continue;
                        for (int y = p[2] - 1; y <= p[2]; y++) {
                            if (s.fluid(x, y, z) != UpperShapes.WATER) continue;
                            water++;
                            any = true;
                            if (s.fluid(x, y + 1, z) == UpperShapes.WATER || s.carve(x, y + 1, z) < 0) continue;
                            if (covered++ == 0) first = x + " " + (y + 1) + " " + z + ": " + s.describe(x, z);
                        }
                    }
                if (any) lakes++;
            }
            System.out.printf("seed %d: %d lake blocks in %d lakes, %d under rock (first: %s)%n", seed, water, lakes, covered, first);
            assertTrue(lakes >= 10, "only " + lakes + " lakes");
            assertEquals(0, covered, "rock on a lake; first " + first);
        }
    }

    /**
     * Pits still differ (Taran's no cookie-cutter rule): over both seeds some are small and some wide, some overhang
     * their lake little and some a lot, some are barely undercut and some deeply, some have smooth walls and some fluted.
     */
    @Test
    void pitsDiffer() {
        List<int[]> all = new ArrayList<>();
        for (long seed : SEEDS) all.addAll(pits(new UpperShapes(seed, PACK_FLOOR, WORLD)));
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = new int[4];
        int[] idx = {5, 8, 6, 9};
        for (int[] p : all)
            for (int k = 0; k < 4; k++) {
                lo[k] = Math.min(lo[k], p[idx[k]]);
                hi[k] = Math.max(hi[k], p[idx[k]]);
            }
        System.out.printf("%d pits: radius at depth %.1f to %.1f, overhang %.1f to %.1f, undercut %.1f to %.1f, flutes %.1f to %.1f%n", all.size(),
                lo[0] / 10.0, hi[0] / 10.0, lo[1] / 10.0, hi[1] / 10.0, lo[2] / 10.0, hi[2] / 10.0, lo[3] / 10.0, hi[3] / 10.0);
        assertTrue(lo[0] <= 60 && hi[0] >= 110, "radii " + lo[0] / 10.0 + " to " + hi[0] / 10.0);
        assertTrue(lo[1] <= 10 && hi[1] >= 25, "overhangs " + lo[1] / 10.0 + " to " + hi[1] / 10.0);
        assertTrue(lo[2] <= 25 && hi[2] >= 45, "undercuts " + lo[2] / 10.0 + " to " + hi[2] / 10.0);
        assertTrue(lo[3] <= 4 && hi[3] >= 8, "flutes " + lo[3] / 10.0 + " to " + hi[3] / 10.0);
    }
}
