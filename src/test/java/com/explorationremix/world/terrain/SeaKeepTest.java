package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Root Vaults' tunnels (the warrens) keep off the sea ({@link UpperShapes#SEA_NEAR}; Taran, 2026-12-01: "Remove the
 * empty rootvaults underneath oceans"), in a made-up world with a winding shore, an island, a river into the sea and a
 * drowned coast: nothing of the warrens opens under the sea or within {@link UpperShapes#SEA_KEEP} of it; their lines
 * bend round short of it and are never cut, so no tunnel ends blind at a shore; they still run under the river and
 * away from the sea nothing changes; the same answers on every thread.
 */
class SeaKeepTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64;
    private static final int X0 = -1500, X1 = 1500;

    /**
     * Land to the north (small z), the sea to the south past a winding shore with a beach 6 blocks deep; an island in the
     * sea; a river running south into it; a drowned forest coast (ground under the sea level) along part of the shore.
     * Forests in the west, plains in the middle, deserts in the east.
     */
    static final class SeaWorld implements Overhead {
        static double shore(int x) { return 300 + 70 * Math.sin(x / 190.0) + 28 * Math.sin(x / 61.0 + 1.3) + 10 * Math.sin(x / 23.0); }

        static boolean island(int x, int z) { return Math.hypot(x - 600, z - 560) < 70 + 12 * Math.sin(Math.atan2(z - 560, x - 600) * 3); }

        static double riverX(int z) { return -300 + 30 * Math.sin(z / 80.0); }

        @Override
        public Surface at(int x, int z) {
            double sh = shore(x);
            boolean isle = island(x, z);
            if (z > sh && !isle) {
                int y = (int) Math.round(62 - Math.min(45, (z - sh) * 0.35));
                return new Surface(y, RootKind.NONE, true, false, Cover.OTHER, false, true);
            }
            if (z > sh - 6 && !isle) return new Surface(64, RootKind.NONE, true, false, Cover.OTHER, false, true);
            if (Math.abs(x - riverX(z)) < 9 && !isle) return new Surface(58, RootKind.NONE, true, false, Cover.OTHER, false, false);
            boolean forest = x < 150, desert = x >= 750;
            int y;
            if (isle) y = 70;
            else if (x > -950 && x < -750 && z > sh - 40) y = 61; // the drowned coast: forest under the sea level
            else y = (int) Math.round(66 + Math.min(28, (sh - z) * 0.5) + 4 * Math.sin(x / 37.0) * Math.cos(z / 41.0));
            RootKind k = forest ? RootKind.OAK : RootKind.NONE;
            Cover c = forest ? Cover.FOREST : desert ? Cover.DESERT : Cover.PLAINS;
            return new Surface(y, k, false, y >= 67, c, false, false);
        }

        /** True where a block of the sea or its shore (the world's own flag) lies within r across of (x, z). */
        boolean seaWithin(int x, int z, int r) {
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++)
                if (dx * dx + dz * dz <= r * r && at(x + dx, z + dz).sea()) return true;
            return false;
        }
    }

    private static final SeaWorld WORLD = new SeaWorld();

    private static UpperShapes shapes(long seed, boolean keep) {
        return new UpperShapes(seed, PACK_FLOOR, WORLD, null, null, null, false, keep, true, true, true, true, false);
    }

    /** Nothing of the warrens opens under the sea, its shore, or within SEA_KEEP - 1 of them (a block's slack). */
    @Test
    void noWarrensUnderTheSea() {
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed, true), off = shapes(seed, false);
            int r = (int) UpperShapes.SEA_KEEP - 1;
            long columns = 0, opened = 0, before = 0;
            String first = null;
            for (int x = X0; x < X1; x += 3) {
                int top = (int) SeaWorld.shore(x) + 260;
                for (int z = (int) SeaWorld.shore(x) - 20; z < top; z += 3) {
                    if (!WORLD.seaWithin(x, z, r)) continue;
                    columns++;
                    int g = WORLD.at(x, z).y();
                    boolean was = false;
                    for (int y = PACK_FLOOR; y <= g; y++) {
                        if ("warrens".equals(s.openShape(x, y, z))) {
                            opened++;
                            if (first == null) first = x + " " + y + " " + z + ": " + s.describe(x, z);
                        }
                        if (!was && "warrens".equals(off.openShape(x, y, z))) was = true;
                    }
                    if (was) before++;
                }
            }
            System.out.printf("seed %d: %d columns of the sea or within %d of it (every 3rd block); the warrens opened under %d of them before, "
                    + "%d blocks now (first: %s)%n", seed, columns, r, before, opened, first);
            assertTrue(before > columns / 20, "the made-up world's sea had warrens under it to keep off: " + before + " of " + columns);
            assertEquals(0, opened, "warren open space under the sea; first " + first);
        }
    }

    /**
     * The lines bend, they are never cut: wherever a tunnel's middle line runs (and no bulb takes over), the tunnel is
     * open there, so the keep never shuts one across and no tunnel ends blind at the shore. Its middle lines keep
     * SEA_NEAR less a tunnel's half width or more from the sea, and most bend round further out.
     */
    @Test
    void linesBendShortOfTheSea() {
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed, true);
            List<Double> near = new ArrayList<>();
            int shut = 0, lines = 0;
            String first = null;
            for (int x = X0; x < X1; x += 2) {
                for (int z = (int) SeaWorld.shore(x) - 120; z < (int) SeaWorld.shore(x) + 260; z += 2) {
                    UpperShapes.Col c = s.column(x, z);
                    for (int i = 0; i < 2; i++) {
                        if (!c.wOn[i] || c.bulb[i] != null || c.wLine[i] > 0.5 * c.wHw[i]) continue;
                        lines++;
                        if (c.seaD < UpperShapes.SEA_FAR) near.add(c.seaD);
                        if ((s.warrenFootprint(x, z) & (1 << i)) == 0) {
                            shut++;
                            if (first == null) first = x + " " + z + " sheet " + i + ": " + s.describe(x, z);
                        }
                    }
                }
            }
            Collections.sort(near);
            double min = near.isEmpty() ? Double.NaN : near.get(0);
            System.out.printf("seed %d: %d tunnel middle columns (every 2nd block), %d within %.0f of the sea: nearest %.1f, 5%% %.1f, median %.1f; shut %d%n",
                    seed, lines, near.size(), UpperShapes.SEA_FAR, min, pct(near, 0.05), pct(near, 0.5), shut);
            assertEquals(0, shut, "a tunnel's middle shut (cut) by the sea's keep; first " + first);
            assertTrue(near.isEmpty() || min >= UpperShapes.SEA_NEAR - 5, "a tunnel's middle " + min + " from the sea");
        }
    }

    private static double pct(List<Double> v, double p) {
        return v.isEmpty() ? Double.NaN : v.get(Math.min(v.size() - 1, (int) Math.floor(p * v.size())));
    }

    /**
     * Rivers are not the sea: far from the shore the warrens still run under the river, and there, as anywhere well away
     * from the sea, every answer is the same as with the sea not kept off.
     */
    @Test
    void riversAndInlandUnchanged() {
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed, true), off = shapes(seed, false);
            int under = 0, compared = 0;
            for (int z = -900; z < 60; z += 2) {
                int rx = (int) Math.round(SeaWorld.riverX(z));
                for (int x = rx - 8; x <= rx + 8; x += 2) {
                    assertTrue(WORLD.at(x, z).wet() && !WORLD.at(x, z).sea(), "the river at " + x + " " + z);
                    if (s.warrenFootprint(x, z) != 0) under++;
                }
            }
            Random r = new Random(seed);
            for (int n = 0; n < 20000; n++) {
                int x = X0 + r.nextInt(X1 - X0), z = -1200 + r.nextInt(1200), y = PACK_FLOOR + r.nextInt(150);
                if (z > SeaWorld.shore(x) - 140) continue;
                compared++;
                assertEquals(off.carve(x, y, z), s.carve(x, y, z), "carve at " + x + " " + y + " " + z);
                assertEquals(off.areaAt(x, y, z), s.areaAt(x, y, z), "area at " + x + " " + y + " " + z);
                assertEquals(off.formation(x, y, z), s.formation(x, y, z), "formation at " + x + " " + y + " " + z);
                assertEquals(off.fluid(x, y, z), s.fluid(x, y, z), "fluid at " + x + " " + y + " " + z);
            }
            System.out.printf("seed %d: the warrens run under %d river columns (every 2nd block) far from the sea; %d points inland the same%n",
                    seed, under, compared);
            assertTrue(under > 20, "the warrens still cross the river: " + under);
        }
    }

    /** Four threads asking at once, each in its own order, get what one thread gets (the sea's cached cells included). */
    @Test
    void sameOnEveryThread() throws Exception {
        Random r = new Random(3);
        List<int[]> pts = new ArrayList<>();
        for (int i = 0; i < 6000; i++) {
            int x = r.nextInt(2400) - 1200;
            pts.add(new int[]{x, r.nextInt(130) - 15, (int) SeaWorld.shore(x) - 120 + r.nextInt(240)});
        }
        UpperShapes one = shapes(8675309L, true);
        String[] want = new String[pts.size()];
        for (int i = 0; i < pts.size(); i++) want[i] = answer(one, pts.get(i));
        UpperShapes shared = shapes(8675309L, true);
        ExecutorService ex = Executors.newFixedThreadPool(4);
        try {
            List<Future<String[]>> fs = new ArrayList<>();
            for (int t = 0; t < 4; t++) {
                final int seed = t;
                fs.add(ex.submit(() -> {
                    List<Integer> order = new ArrayList<>();
                    for (int i = 0; i < pts.size(); i++) order.add(i);
                    Collections.shuffle(order, new Random(seed));
                    String[] got = new String[pts.size()];
                    for (int i : order) got[i] = answer(shared, pts.get(i));
                    return got;
                }));
            }
            for (Future<String[]> f : fs) {
                String[] got = f.get();
                for (int i = 0; i < want.length; i++) assertEquals(want[i], got[i], "at " + Arrays.toString(pts.get(i)));
            }
        } finally {
            ex.shutdownNow();
        }
    }

    /**
     * With {@code -Dsea.map=<file.png>}: the made-up world's shore from above, a pixel a block, the warrens' tunnels over
     * it as {@code /remix seas map} draws them (white now and before, violet only before, green only now), for seed
     * 8675309 between x {@code -Dsea.x0} and {@code -Dsea.x1} (default -1000 and 1000).
     */
    @Test
    void mapPicture() throws Exception {
        String out = System.getProperty("sea.map");
        org.junit.jupiter.api.Assumptions.assumeTrue(out != null, "no -Dsea.map");
        int x0 = Integer.getInteger("sea.x0", -1000), x1 = Integer.getInteger("sea.x1", 1000), z0 = 0, z1 = 620;
        UpperShapes s = shapes(8675309L, true), off = shapes(8675309L, false);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(x1 - x0, z1 - z0, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int x = x0; x < x1; x++) for (int z = z0; z < z1; z++) {
            Overhead.Surface su = WORLD.at(x, z);
            boolean now = s.warrenFootprint(x, z) != 0, was = off.warrenFootprint(x, z) != 0;
            int rgb = now && was ? 0xEBEBEB : was ? 0xB878E6 : now ? 0x78DC8C : su.sea() ? 0x2E5AA0 : su.wet() ? 0x5A8CC8 : 0x4A5A44;
            img.setRGB(x - x0, z - z0, rgb);
        }
        javax.imageio.ImageIO.write(img, "png", new java.io.File(out));
    }

    private static String answer(UpperShapes s, int[] p) {
        return s.carve(p[0], p[1], p[2]) + " " + s.fluid(p[0], p[1], p[2]) + " " + s.formation(p[0], p[1], p[2]) + " " + s.areaAt(p[0], p[1], p[2])
                + " " + s.seaDist(p[0], p[2]) + " " + s.warrenFootprint(p[0], p[2]);
    }
}
