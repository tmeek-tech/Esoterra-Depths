package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of where the ways into the caves gather (0.48.1, {@link CaveCountry}; Taran: "I think sinkholes are too common right
 * now. It would also feel better if most of the cave entrances were gathered together in hilly and mountainous regions."), in a
 * made-up land that is flat in the west and grassy ridges in the east, in strips of woods, grass and sand:
 * <ul>
 *     <li>a plain gathers none, the hills do in stretches, and only small spots of a plain may hold one by itself;</li>
 *     <li>so few of the sunken ways and sinkholes on flat land are left, nearly all of them as they were;</li>
 *     <li>in any land's hillsides caves open, several beside each other: one large, the others smaller, apart from each other,
 *     each walked into and on to a tunnel;</li>
 *     <li>the lands that tell of the caves under them keep all of theirs;</li>
 *     <li>under dense woods sunken ways are common on flat land too (0.48.5; Taran: "make sunken ways in the woods common in densely
 *     wooded areas"), and no other way in is changed by them;</li>
 *     <li>the same answers on every thread.</li>
 * </ul>
 */
class CaveCountryTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64, HALF = 432;
    private static final UpperShapes.Openings GATHERED = new UpperShapes.Openings(true, 0.3);

    /** Flat land west of x -40, the ridges of {@link CliffCavesTest.Crags} east of 40; woods, grass and sand by turns along z. */
    static class Land implements Overhead {
        static int ground(int x, int z) {
            double flat = 88 + 3 * Math.sin(x / 47.0) + 3 * Math.cos(z / 39.0);
            return (int) Math.round(UpperShapes.lerp(UpperShapes.smooth((x + 40) / 80.0), flat, CliffCavesTest.Crags.ground(x, z)));
        }

        static Cover cover(int z) {
            return switch (Math.floorMod(Math.floorDiv(z, 144), 3)) {
                case 0 -> Cover.FOREST;
                case 1 -> Cover.PLAINS;
                default -> Cover.DESERT;
            };
        }

        @Override
        public Surface at(int x, int z) {
            Cover c = cover(z);
            return new Surface(ground(x, z) - Math.floorMod((x >> 2) * 7 + (z >> 2) * 3, 3), c == Cover.FOREST ? RootKind.OAK : RootKind.NONE, false, true, c, false, false);
        }

        @Override
        public double packDensity(int x, int y, int z) {
            int g = ground(x, z);
            if (y > g) return -1;
            double tube = Math.hypot(z - Math.round(z / 90.0) * 90.0, y - (52 + 6 * Math.sin(x / 37.0))) - 3.5;
            return Math.max(-1, Math.min(1, Math.min(tube, g + 0.5 - y) / 6.0));
        }
    }

    /** The same land, all of it telling of the caves under it. */
    static final class Telling extends Land {
        @Override public boolean tells(int x, int z) { return true; }
    }

    /** The same land, all its woods dense ones. */
    static final class Dense extends Land {
        @Override public boolean wooded(int x, int z) { return cover(z) == Cover.FOREST; }
    }

    private static final Land LAND = new Land();

    private static UpperShapes shapes(long seed, Overhead land, UpperShapes.Openings o) { return new UpperShapes(seed, PACK_FLOOR, land, land::packDensity, o); }

    private static boolean flat(int x) { return x < -120; }

    @Test
    void hillsGatherThemAndPlainsDoNot() {
        for (long seed : SEEDS) {
            CaveCountry c = new CaveCountry(seed, LAND);
            int plain = 0, hills = 0, country = 0, alone = 0, all = 0;
            for (int x = -1600; x < 1600; x += 8) for (int z = -1600; z < 1600; z += 8) {
                double g = c.gathers(x, z), h = c.hills(x, z), a = c.alone(x, z);
                assertTrue(g >= 0 && g <= h && h <= 1 && a >= 0 && a <= 1, g + ", " + h + " and " + a + " at " + x + " " + z);
                all++;
                if (a > 0.5) alone++;
                if (flat(x)) {
                    plain++;
                    assertEquals(0, g, "ways in gather on the plain at " + x + " " + z);
                } else if (x > 120) {
                    hills++;
                    if (g > 0.5) country++;
                }
            }
            System.out.printf("seed %d: %.1f %% of the hills are cave country, %.1f %% of all land a spot for one alone%n", seed, 100.0 * country / hills, 100.0 * alone / all);
            assertTrue(plain > 0 && country > 0.03 * hills && country < 0.3 * hills, country + " of " + hills);
            assertTrue(alone > 0.02 * all && alone < 0.14 * all, alone + " of " + all);
        }
    }

    /** Open columns of a kind on the plain and in the hills. */
    private static int[] open(UpperShapes s, int kind) {
        int[] n = new int[2];
        for (int x = -HALF; x < HALF; x += 2) for (int z = -HALF; z < HALF; z += 2) if ((flat(x) || x > 120) && s.wayIn(x, z) == kind) n[flat(x) ? 0 : 1]++;
        return n;
    }

    @Test
    void fewAreLeftOnThePlain() {
        int[] mouths = new int[2], pits = new int[2];
        int fresh = 0;
        for (long seed : SEEDS) {
            UpperShapes every = shapes(seed, LAND, UpperShapes.Openings.EVERYWHERE), few = shapes(seed, LAND, GATHERED);
            mouths[0] += open(every, UpperShapes.MOUTH)[0];
            mouths[1] += open(few, UpperShapes.MOUTH)[0];
            pits[0] += open(every, UpperShapes.PIT)[0];
            pits[1] += open(few, UpperShapes.PIT)[0];
            for (int x = -HALF; x < -120; x += 2) for (int z = -HALF; z < HALF; z += 2)
                if (few.wayIn(x, z) == UpperShapes.PIT && every.wayIn(x, z) != UpperShapes.PIT) fresh++;
        }
        System.out.printf("columns of sunken ways on the plain: %d of %d left, of sinkholes: %d of %d, %d of them new%n", mouths[1], mouths[0], pits[1], pits[0], fresh);
        assertTrue(mouths[0] > 200 && pits[0] > 400, mouths[0] + " and " + pits[0]);
        assertTrue(mouths[1] < 0.4 * mouths[0], mouths[1] + " of " + mouths[0]);
        assertTrue(pits[1] < 0.4 * pits[0], pits[1] + " of " + pits[0]);
        // those that are left are as they were (one may open that a larger one beside it kept shut)
        assertTrue(fresh <= 0.25 * pits[1], fresh + " of " + pits[1]);
    }

    @Test
    void theLandsThatTellKeepTheirs() {
        Telling land = new Telling();
        UpperShapes every = shapes(SEEDS[0], land, UpperShapes.Openings.EVERYWHERE), told = shapes(SEEDS[0], land, GATHERED);
        int open = 0;
        for (int x = -HALF; x < -120; x += 2) for (int z = -HALF; z < HALF; z += 2) {
            assertEquals(every.wayIn(x, z), told.wayIn(x, z), "at " + x + " " + z);
            if (told.wayIn(x, z) != UpperShapes.NO_WAY_IN) open++;
        }
        assertTrue(open > 300, "only " + open);
    }

    @Test
    void sunkenWaysAreCommonUnderDenseWoods() {
        Dense land = new Dense();
        int before = 0, few = 0, dense = 0;
        for (long seed : SEEDS) {
            before += open(shapes(seed, LAND, UpperShapes.Openings.EVERYWHERE), UpperShapes.MOUTH)[0];
            UpperShapes thin = shapes(seed, LAND, GATHERED), thick = shapes(seed, land, GATHERED);
            few += open(thin, UpperShapes.MOUTH)[0];
            dense += open(thick, UpperShapes.MOUTH)[0];
            assertEquals(open(thin, UpperShapes.PIT)[0], open(thick, UpperShapes.PIT)[0], "sinkholes under other lands changed");
        }
        System.out.printf("columns of sunken ways on the plain: %d under open woods, %d under dense ones, %d up to 0.48.0%n", few, dense, before);
        assertTrue(dense > 1.1 * before && dense < 3 * before, dense + " where there were " + before);
        assertTrue(dense > 2 * few, dense + " and " + few);
    }

    /** The caves in the hills, wherever these are cave country. */
    private static List<CliffCaves.Cave> caves(UpperShapes s) { return s.cliffs.around(HALF, 0, HALF); }

    @Test
    void cavesOpenBesideEachOtherInEveryLand() {
        int all = 0, inCompany = 0, large = 0;
        java.util.Set<Overhead.Cover> lands = new java.util.HashSet<>();
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed, LAND, GATHERED);
            assertTrue(s.cliffs.around(-HALF, 0, HALF - 120).isEmpty(), "a cave in the plain");
            List<CliffCaves.Cave> hills = new ArrayList<>();
            for (int sx = 0; sx < 9; sx++) for (int sz = -6; sz < 6; sz++) {
                CliffCaves.Cave[] list = s.cliffs.square(sx, sz);
                assertTrue(list.length <= CliffCaves.MOST);
                hills.addAll(List.of(list));
                for (int i = 0; i < list.length; i++) {
                    lands.add(Land.cover((int) Math.floor(list[i].z)));
                    assertTrue(i == 0 ? list[i].size == 1 : list[i].size < 0.96, "the cave " + i + " of a square is of size " + list[i].size);
                    if (i == 0) large++;
                    for (int j = 0; j < i; j++)
                        assertTrue(Math.hypot(list[i].x - list[j].x, list[i].z - list[j].z) > CliffCaves.APART - 13, "two mouths side by side at " + list[i].x + " " + list[i].z);
                }
            }
            all += hills.size();
            for (CliffCaves.Cave k : hills)
                if (hills.stream().anyMatch(o -> o != k && Math.hypot(o.x - k.x, o.z - k.z) < 60)) inCompany++;
        }
        System.out.printf("%d caves in the hills, %d of them the largest of their square, %d with another within 60 blocks; under %s%n", all, large, inCompany, lands);
        // (as many as these, spread at random over the same hills, would have another as near in 18 of 100 places)
        assertTrue(all > 40 && inCompany > 0.45 * all, all + " caves, " + inCompany + " in company");
        assertEquals(3, lands.size(), "only under " + lands);
        // without gathering they stay in the bare mountains
        assertTrue(shapes(SEEDS[0], LAND, UpperShapes.Openings.EVERYWHERE).cliffs.around(HALF, 0, HALF).isEmpty());
    }

    @Test
    void eachIsWalkedIntoAndOnToATunnel() {
        List<String> bad = Collections.synchronizedList(new ArrayList<>());
        int[] all = new int[1];
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed, LAND, GATHERED);
            List<CliffCaves.Cave> list = caves(s);
            all[0] += list.size();
            list.parallelStream().forEach(k -> {
                String why = CliffCavesTest.walk(s, k, LAND);
                if (why != null) bad.add(String.format("mouth %.0f %.0f %.0f %s", k.x, k.floor, k.z, why));
            });
        }
        System.out.printf("%d caves walked, %d not: %s%n", all[0], bad.size(), bad);
        assertTrue(all[0] > 15, "only " + all[0]);
        assertTrue(bad.size() <= all[0] / 25, bad.toString());
    }

    @Test
    void theSameOnEveryThread() {
        UpperShapes one = shapes(SEEDS[1], LAND, GATHERED), many = shapes(SEEDS[1], LAND, GATHERED);
        List<int[]> spots = new ArrayList<>();
        for (int x = -HALF; x < HALF; x += 7) for (int z = -HALF; z < HALF; z += 7) spots.add(new int[]{x, z});
        double[] want = spots.stream().mapToDouble(p -> look(one, p)).toArray(), got = new double[want.length];
        List<Integer> order = new ArrayList<>(IntStream.range(0, want.length).boxed().toList());
        Collections.shuffle(order, new Random(7));
        order.parallelStream().forEach(i -> got[i] = look(many, spots.get(i)));
        assertArrayEquals(want, got, 0);
    }

    /** What the shapes make of a column, as one number. */
    private static double look(UpperShapes s, int[] p) {
        int g = Land.ground(p[0], p[1]);
        double sum = s.openingOut(p[0], p[1]) + 7 * s.wayIn(p[0], p[1]);
        for (int y = g - 24; y < g + 8; y += 5) sum = 1.7 * sum % 1e6 + Math.min(64, s.carve(p[0], y, p[1]));
        return sum;
    }
}
