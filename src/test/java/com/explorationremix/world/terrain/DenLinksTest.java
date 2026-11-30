package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Mossback dens' links to the Upper Caves' rifts (0.27.0, {@link UpperShapes.DenLink}) and band 1's band stone round
 * the den rifts ({@link Palette#bandStoneAt}), against the made-up world of {@link EntrancesTest}: nearly every den gets a
 * link; each walks from the den's ledge to a rift open at full width in one-block steps with room to stand; it keeps clear
 * of the other dens' works and its own den's ramp and way down; no water stands or runs in it; and band 1 is band stone
 * from edge to wandering edge, about 16 rows thick.
 */
class DenLinksTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64;
    private static final EntrancesTest.World WORLD = new EntrancesTest.World();

    /** Whether our carve leaves rock at a block over the pack's old floor (the den gates' works and the noise shapes). */
    private static boolean built(Terrain t, UpperShapes s, int x, int y, int z) {
        if (y < t.shape.packFloor) return t.rockAt(x, y, z);
        return Math.min(t.upperCarve(x, y, z), s.carve(x, y, z)) >= 0;
    }

    /** The lowest open block under {@code from} in a column, scanning down to the first rock. */
    private static int feet(Terrain t, UpperShapes s, int x, int z, int from) {
        int y = from;
        while (!built(t, s, x, y - 1, z)) y--;
        return y;
    }

    /**
     * Nearly every den near spawn gets a link; along it, block by block from the den's ledge to the rift it meets, there
     * is room to stand (three open blocks over the floor) and the floor never steps more than a block (a diagonal move
     * taken as two straight ones); it ends on a rift whose crack is open at full width; no block of it holds water; and
     * no spring opens within {@link UpperShapes#SPRING_LINK_KEEP} of where it meets the rift.
     */
    @Test
    void everyDenWalksToARift() {
        int dens = 0, linked = 0;
        double longest = 0, total = 0;
        List<String> bad = new java.util.ArrayList<>();
        for (long seed : SEEDS) {
            Terrain t = new Terrain(TerrainSettings.defaults(), PACK_FLOOR, seed);
            UpperShapes s = new UpperShapes(seed, PACK_FLOOR, WORLD, t.upperDens());
            for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++)
                for (Plans.Gate g : t.plans.denGates(cx, cz)) {
                    dens++;
                    UpperShapes.Den d = den(t, g);
                    UpperShapes.DenLink l = s.denLink(d);
                    String tg = "den " + g.den + " of cell " + cx + "," + cz + " seed " + seed;
                    if (l == null) {
                        System.out.println(tg + " at " + (int) g.ux + " " + (int) g.uz + ": no link");
                        continue;
                    }
                    linked++;
                    longest = Math.max(longest, l.len);
                    total += l.len;
                    String w = walk(t, s, l, tg);
                    if (w != null) bad.add(w);
                    // it meets a rift open at full width
                    UpperShapes.Col m = s.column((int) Math.floor(l.meetX), (int) Math.floor(l.meetZ));
                    if (!(m.rWeb && m.rScale >= 0.7))
                        bad.add(tg + ": the link ends off a full rift at " + l.meetX + " " + l.meetZ + ": " + s.describe((int) l.meetX, (int) l.meetZ));
                    // no spring near where it meets the rift, whose water would run along the rift's floor and down it
                    int r = (int) UpperShapes.SPRING_LINK_KEEP, mx = (int) Math.floor(l.meetX), mz = (int) Math.floor(l.meetZ);
                    for (int x = mx - r; x <= mx + r; x++) for (int z = mz - r; z <= mz + r; z++) {
                        if (Math.hypot(x + 0.5 - l.meetX, z + 0.5 - l.meetZ) >= UpperShapes.SPRING_LINK_KEEP) continue;
                        if (s.spring(s.column(x, z)) != Integer.MIN_VALUE) bad.add(tg + ": a spring at " + x + " " + z + ", " + (int) Math.hypot(x - l.meetX, z - l.meetZ) + " from where the link meets the rift");
                    }
                }
        }
        System.out.printf("%d of %d dens linked to a rift, %.0f blocks long on average, the longest %.0f%n", linked, dens, total / Math.max(1, linked), longest);
        bad.forEach(System.out::println);
        assertTrue(bad.isEmpty(), bad.size() + " links fail, the first: " + (bad.isEmpty() ? "" : bad.get(0)));
        assertTrue(dens >= SEEDS.length * 9 * 3, "only " + dens + " dens checked");
        assertTrue(linked >= dens * 0.8, "only " + linked + " of " + dens + " dens linked to a rift");
    }

    /** Walks a link from its den to its rift: null where it walks, else what stops it. */
    private static String walk(Terrain t, UpperShapes s, UpperShapes.DenLink l, String tg) {
        int prevX = Integer.MIN_VALUE, prevZ = 0, prevFeet = 0;
        int n = (int) Math.ceil(l.len * 2);
        for (int i = 0; i <= n; i++) {
            double at = l.len * i / n;
            double[] p = pointAt(l, at);
            int x = (int) Math.floor(p[0]), z = (int) Math.floor(p[1]);
            if (x == prevX && z == prevZ) continue;
            int feet = feet(t, s, x, z, l.floorAt(at) + 3);
            String where = " at " + x + " " + feet + " " + z + " (" + (int) at + " of " + (int) l.len + " along): " + s.describe(x, z);
            for (int y = feet; y <= feet + 2; y++) if (built(t, s, x, y, z)) return tg + ": no room to stand" + where;
            for (int y = feet - 1; y <= feet + 3; y++) {
                int f = s.fluid(x, y, z);
                if (f == UpperShapes.WATER || f == UpperShapes.SPRING) return tg + ": water in the link" + where;
            }
            if (prevX != Integer.MIN_VALUE) {
                int step = Math.abs(feet - prevFeet);
                if (x != prevX && z != prevZ) {
                    int a = feet(t, s, x, prevZ, Math.max(feet, prevFeet) + 3), b = feet(t, s, prevX, z, Math.max(feet, prevFeet) + 3);
                    step = Math.min(Math.max(Math.abs(a - prevFeet), Math.abs(feet - a)), Math.max(Math.abs(b - prevFeet), Math.abs(feet - b)));
                }
                if (step > 1) return tg + ": the floor steps " + step + " from " + prevX + " " + prevFeet + " " + prevZ + " (" + s.describe(prevX, prevZ) + ")" + where;
            }
            prevX = x;
            prevZ = z;
            prevFeet = feet;
        }
        return null;
    }

    /** The point of a link's middle line at arc length s. */
    private static double[] pointAt(UpperShapes.DenLink l, double s) {
        for (int i = 0; i + 1 < l.ps.length; i++) {
            if (s > l.ps[i + 1] && i + 2 < l.ps.length) continue;
            double u = (s - l.ps[i]) / Math.max(1e-9, l.ps[i + 1] - l.ps[i]);
            u = u < 0 ? 0 : (u > 1 ? 1 : u);
            return new double[]{l.px[i] + u * (l.px[i + 1] - l.px[i]), l.pz[i] + u * (l.pz[i + 1] - l.pz[i])};
        }
        return new double[]{l.px[0], l.pz[0]};
    }

    private static UpperShapes.Den den(Terrain t, Plans.Gate g) {
        for (UpperShapes.Den d : t.densNear(g.ux, g.uz, 0.5)) if (d.key() == Terrain.denKey(g)) return d;
        throw new AssertionError("no den at " + g.ux + " " + g.uz);
    }

    /**
     * Past its den's ledge a link keeps {@link UpperShapes#LINK_KEEP} across from every other den's works, from its own
     * den's ramp and from its own den's rift where that runs on down to the Blue Reaches.
     */
    @Test
    void linksKeepClearOfTheOtherDens() {
        for (long seed : SEEDS) {
            Terrain t = new Terrain(TerrainSettings.defaults(), PACK_FLOOR, seed);
            UpperShapes s = new UpperShapes(seed, PACK_FLOOR, WORLD, t.upperDens());
            for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++)
                for (Plans.Gate g : t.plans.denGates(cx, cz)) {
                    UpperShapes.DenLink l = s.denLink(den(t, g));
                    if (l == null) continue;
                    for (int i = 0; i < l.px.length; i++) {
                        if (l.ps[i] < g.landR + 4) continue;
                        int x = (int) Math.floor(l.px[i]), z = (int) Math.floor(l.pz[i]);
                        double c = t.denClearanceFor(Terrain.denKey(g), x, z);
                        assertTrue(c >= UpperShapes.LINK_KEEP, "den " + g.den + " of cell " + cx + "," + cz + " seed " + seed + ": its link passes "
                                + c + " from a den gate's works at " + x + " " + z);
                    }
                }
        }
    }

    /** The links are the same planned on any thread in any order, and the columns' answers with them. */
    @Test
    void sameOnEveryThread() throws Exception {
        long seed = SEEDS[0];
        Terrain t1 = new Terrain(TerrainSettings.defaults(), PACK_FLOOR, seed), t2 = new Terrain(TerrainSettings.defaults(), PACK_FLOOR, seed);
        UpperShapes one = new UpperShapes(seed, PACK_FLOOR, WORLD, t1.upperDens()), shared = new UpperShapes(seed, PACK_FLOOR, WORLD, t2.upperDens());
        java.util.Random r = new java.util.Random(3);
        List<int[]> pts = new java.util.ArrayList<>();
        for (int i = 0; i < 4000; i++) pts.add(new int[]{r.nextInt(1200) - 600, PACK_FLOOR + r.nextInt(60), r.nextInt(1200) - 600});
        String[] want = new String[pts.size()];
        for (int i = 0; i < pts.size(); i++) want[i] = one.carve(pts.get(i)[0], pts.get(i)[1], pts.get(i)[2]) + " " + one.piece(pts.get(i)[0], pts.get(i)[1], pts.get(i)[2]);
        java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            List<java.util.concurrent.Future<String[]>> fs = new java.util.ArrayList<>();
            for (int k = 0; k < 4; k++) {
                final int order = k;
                fs.add(ex.submit(() -> {
                    List<Integer> idx = new java.util.ArrayList<>();
                    for (int i = 0; i < pts.size(); i++) idx.add(i);
                    java.util.Collections.shuffle(idx, new java.util.Random(order));
                    String[] got = new String[pts.size()];
                    for (int i : idx) got[i] = shared.carve(pts.get(i)[0], pts.get(i)[1], pts.get(i)[2]) + " " + shared.piece(pts.get(i)[0], pts.get(i)[1], pts.get(i)[2]);
                    return got;
                }));
            }
            for (java.util.concurrent.Future<String[]> f : fs) {
                String[] got = f.get();
                for (int i = 0; i < want.length; i++) assertEquals(want[i], got[i], "at " + pts.get(i)[0] + " " + pts.get(i)[1] + " " + pts.get(i)[2]);
            }
        } finally {
            ex.shutdownNow();
        }
    }

    /**
     * Band 1 is band stone from edge to edge (0.27.0): its rows but for {@link Palette#BAND_EDGE} at each end always, none
     * further out, its edges wandering both ways, so it is 10 to 22 rows thick and about 16 on average; and with band 1
     * plain rock ({@link Terrain#bandOne} off) there is none, as from 0.14 to 0.26.9.
     */
    @Test
    void bandOneIsBandStoneWithWanderingEdges() {
        Terrain t = new Terrain(TerrainSettings.defaults(), PACK_FLOOR, SEEDS[0]);
        Shape sh = t.shape;
        int top = sh.bandTop(1), bot = sh.bandBottom(1), e = Palette.BAND_EDGE;
        int[] tops = new int[2 * e + 1], bots = new int[2 * e + 1];
        long sum = 0;
        int cols = 0, minThick = Integer.MAX_VALUE, maxThick = 0;
        for (int x = -600; x < 600; x += 7) for (int z = -600; z < 600; z += 7) {
            cols++;
            int hi = Integer.MIN_VALUE, lo = Integer.MAX_VALUE, n = 0;
            for (int y = bot - e - 2; y <= top + e + 2; y++) {
                boolean b = t.palette.bandStoneAt(x, y, z);
                if (y >= bot + e && y <= top - e) assertTrue(b, "no band stone in the band's core at " + x + " " + y + " " + z);
                if (y > top + e || y < bot - e) assertFalse(b, "band stone outside its edges at " + x + " " + y + " " + z);
                if (b) {
                    n++;
                    hi = Math.max(hi, y);
                    lo = Math.min(lo, y);
                }
            }
            assertEquals(hi - lo + 1, n, "a gap in the band at " + x + " " + z);
            tops[hi - top + e]++;
            bots[bot - lo + e]++;
            sum += n;
            minThick = Math.min(minThick, n);
            maxThick = Math.max(maxThick, n);
        }
        System.out.printf("band 1: %d to %d rows thick, %.2f on average; top edge offsets %s, bottom %s%n", minThick, maxThick, sum / (double) cols,
                java.util.Arrays.toString(tops), java.util.Arrays.toString(bots));
        assertTrue(Math.abs(sum / (double) cols - sh.bandThickness(1)) < 1.0, "the band's mean thickness strays: " + sum / (double) cols);
        for (int i = 0; i <= 2 * e; i++) assertTrue(tops[i] > 0 && bots[i] > 0, "an edge never wanders to " + (i - e));
        t.bandOne = false;
        for (int x = -300; x < 300; x += 13) for (int z = -300; z < 300; z += 13) for (int y = bot - e; y <= top + e; y++)
            assertFalse(t.palette.bandStoneAt(x, y, z), "band stone in band 1 with the band off at " + x + " " + y + " " + z);
    }
}
