package com.explorationremix.world.surface.land;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The dry lands' shapes (biome overhaul, Phase 4, 0.42.0), which every chunk works out for its own columns from the
 * seed alone: the Dune Sea's dunes ({@link DuneField}) rise and fall without a step a chunk border could show, stand
 * tall in places and low in others, and lie the same way for a seed every time; a Lone Monolith ({@link MonolithShape})
 * is one sloping rock with no level top, stands whole inside its own landscape on the most level ground its site has,
 * shrinks to fit a small one and is left out where there is no room for it or no ground level enough. The ground a Salt
 * Flat or an Oasis makes level ({@link LevelGround}) ends in a slope, never in a wall.
 */
class DryShapesTest {
    @Test
    void dunesRiseGentlyAndFallSteeplyWithoutASingleCliff() {
        DuneField dunes = new DuneField(8675309L);
        double most = 0, sum = 0;
        int low = 0, tall = 0, n = 0;
        for (int x = -400; x < 400; x++) {
            for (int z = -400; z < 400; z += 3) {
                double h = dunes.height(x, z);
                assertTrue(h >= 0 && h <= DuneField.MAX, "dune height " + h + " at " + x + " " + z);
                // no wall of sand: a slip face falls about a block for every block along
                assertTrue(Math.abs(h - dunes.height(x + 1, z)) < 2.6, "a step in the dunes at " + x + " " + z);
                assertTrue(Math.abs(h - dunes.height(x, z + 1)) < 2.6, "a step in the dunes at " + x + " " + z);
                most = Math.max(most, h);
                sum += h;
                n++;
                if (h < 2) low++;
                if (h > 10) tall++;
            }
        }
        System.out.printf("dunes: mean %.1f, most %.1f, %.0f%% under 2, %.0f%% over 10%n", sum / n, most, 100.0 * low / n, 100.0 * tall / n);
        assertTrue(most > 13, "no tall dune in 800 blocks: " + most);
        assertTrue(sum / n > 3.5 && sum / n < 10, "mean dune height " + sum / n);
        assertTrue(low > n / 50, "no troughs between the dunes");
        assertTrue(tall > n / 50, "no high crests");
    }

    @Test
    void dunesLieAcrossTheWindAndFaceDownwind() {
        DuneField dunes = new DuneField(42L);
        double wx = dunes.wind()[0], wz = dunes.wind()[1];
        // going downwind the sand climbs slowly and drops fast: more columns climb than fall, and the falls are steeper
        int up = 0, down = 0;
        double steepestUp = 0, steepestDown = 0;
        for (int k = 0; k < 4000; k++) {
            double x = -300 + (k % 40) * 15 + wx * (k / 40) * 0.0, z = -300 + (k / 40) * 6.0;
            for (int s = 0; s < 60; s++) {
                double a = dunes.height((int) Math.round(x + wx * s), (int) Math.round(z + wz * s));
                double b = dunes.height((int) Math.round(x + wx * (s + 1)), (int) Math.round(z + wz * (s + 1)));
                if (b > a + 0.01) { up++; steepestUp = Math.max(steepestUp, b - a); }
                if (b < a - 0.01) { down++; steepestDown = Math.max(steepestDown, a - b); }
            }
        }
        assertTrue(up > down * 1.3, "the dunes do not face downwind: " + up + " up, " + down + " down");
        assertTrue(steepestDown > steepestUp, "the slip faces are no steeper than the backs");
    }

    @Test
    void theSameSeedGivesTheSameDunesAndAnotherSeedOther() {
        DuneField a = new DuneField(7L), b = new DuneField(7L), c = new DuneField(8L);
        int differ = 0;
        for (int x = -200; x < 200; x += 7) {
            for (int z = -200; z < 200; z += 5) {
                assertEquals(a.height(x, z), b.height(x, z));
                if (Math.abs(a.height(x, z) - c.height(x, z)) > 1) differ++;
            }
        }
        assertTrue(differ > 500, "another seed's dunes are the same: " + differ);
    }

    /** A strip of land that rises along a, 60 columns of it, with nothing but sand on it, and a dune of one height all over. */
    private static double[] sandOn(java.util.function.IntUnaryOperator land, java.util.function.IntPredicate water, java.util.function.IntPredicate rock, double dune) {
        int n = 60, wide = 2 * DuneField.NEAR + 1;
        int[][] lay = new int[n][wide];
        boolean[][] wet = new boolean[n][wide], bare = new boolean[n][wide];
        for (int a = 0; a < n; a++)
            for (int b = 0; b < wide; b++) {
                lay[a][b] = land.applyAsInt(a);
                wet[a][b] = water.test(a);
                bare[a][b] = rock.test(a);
            }
        double[] top = new double[n];
        for (int a = DuneField.NEAR; a < n - DuneField.NEAR; a++)
            top[a] = lay[a][0] + (wet[a][0] || bare[a][0] ? 0 : DuneField.beside(dune, lay, wet, bare, a, DuneField.NEAR));
        return top;
    }

    /** Down a hillside the dunes go on whole, however the slope is stepped; there is no trench along it (0.50.8). */
    @Test
    void dunesFollowAHillside() {
        for (double slope : new double[]{0.2, 0.5, 0.72, 0.8, 1}) {
            double[] top = sandOn(a -> 70 + (int) (a * slope), a -> false, a -> false, 9);
            for (int a = DuneField.NEAR; a < 60 - DuneField.NEAR; a++) assertEquals(79 + (int) (a * slope), top[a], 1e-9, "slope " + slope + " at " + a);
        }
    }

    /** At a cliff's edge the sand starts from nothing and climbs back in a slope, on a low ledge it only comes down a little, and nowhere is a trench. */
    @Test
    void dunesClimbBackFromTheEdgeOfACliff() {
        for (int cliff = 1; cliff <= 24; cliff++) {
            int drop = cliff;
            double[] top = sandOn(a -> a < 30 ? 70 : 70 + drop, a -> false, a -> false, 9);
            assertEquals(79, top[29], 1e-9, "the foot of a cliff keeps its dune");
            assertTrue(top[30] - top[29] <= Math.max(2, drop - 9 + 1), drop + " high: a wall of " + (top[30] - top[29]));
            for (int a = 30; a < 60 - DuneField.NEAR - 1; a++) {
                assertTrue(top[a + 1] >= top[a] - 1e-9, drop + " high: a trench at " + a);
                assertTrue(top[a + 1] - top[a] < 2.6, drop + " high: a step of " + (top[a + 1] - top[a]) + " at " + a);
            }
            assertEquals(79 + drop, top[45], 1e-9, "the dune is whole again further back");
        }
    }

    /** Beside water the first block stays bare, and no sand stands over a pit in the rock. */
    @Test
    void dunesStandBackFromWaterAndPits() {
        double[] shore = sandOn(a -> 70, a -> a < 30, a -> false, 9), pit = sandOn(a -> a < 30 ? 60 : 70, a -> false, a -> a < 30, 9);
        assertEquals(70, shore[30], 1e-9);
        assertTrue(shore[31] < 71 && pit[30] < 71, shore[31] + " and " + pit[30]);
        assertEquals(79, shore[42], 1e-9);
        assertEquals(79, pit[42], 1e-9);
    }

    private static final MonolithShape.Ground FLAT = (x, z) -> 70;
    private static final MonolithShape.Land EVERYWHERE = (x, z) -> true;

    @Test
    void aMonolithIsOneSlopingRockWithNoLevelTop() {
        for (long seed = 1; seed <= 40; seed++) {
            double radius = 75 + (seed * 37 % 60);
            MonolithShape.Land site = (x, z) -> Math.hypot(x - 1000, z + 2000) <= radius;
            MonolithShape m = new MonolithShape(seed, 1000, -2000, radius, FLAT, site);
            assertTrue(m.standing);
            assertEquals(70, m.base);
            // on level ground it stands at its site's middle, at its full size
            assertEquals(1000, m.midX);
            assertEquals(-2000, m.midZ);
            int reach = (int) Math.ceil(m.reach()), columns = 0, highest = Integer.MIN_VALUE, atTop = 0;
            assertTrue(reach <= radius + 6, "seed " + seed + ": a rock reaching " + reach + " in a site of radius " + radius);
            for (int x = 1000 - reach - 8; x <= 1000 + reach + 8; x++) {
                for (int z = -2000 - reach - 8; z <= -2000 + reach + 8; z++) {
                    int top = m.top(x, z);
                    boolean far = Math.hypot(x - 1000, z + 2000) > reach;
                    if (top == Integer.MIN_VALUE) continue;
                    assertFalse(far, "seed " + seed + ": rock past its reach at " + x + " " + z);
                    assertTrue(m.outside(x, z) < 1.5, "seed " + seed + ": rock outside its own foot at " + x + " " + z);
                    assertTrue(top > m.base && top <= m.base + 50, "seed " + seed + ": top " + top);
                    columns++;
                    if (top > highest) {
                        highest = top;
                        atTop = 0;
                    }
                    if (top == highest) atTop++;
                }
            }
            // a great rock: the smallest stands well over a tree, and covers more ground than a house
            assertTrue(highest >= m.base + 14, "seed " + seed + ": a rock only " + (highest - m.base) + " high");
            assertTrue(columns > 1200, "seed " + seed + ": " + columns + " columns of rock");
            // a domed top: its highest level is a small part of it, never a flat table
            assertTrue(atTop < columns / 6, "seed " + seed + ": a level top of " + atTop + " columns out of " + columns);
            assertEquals(Integer.MIN_VALUE, m.top(1000 + reach + 30, -2000));
            assertTrue(m.outside(1000 + reach + 30, -2000) > 10);
        }
    }

    @Test
    void aMonolithStandsOnLevelGroundAndAHillsideIsLeftBare() {
        int stood = 0, moved = 0;
        for (long seed = 1; seed <= 40; seed++) {
            double radius = 95 + (seed * 37 % 40);
            MonolithShape.Land site = (x, z) -> Math.hypot(x, z) <= radius;
            // a hillside all the way across: a rock on it stood over the low side as a tower
            assertFalse(new MonolithShape(seed, 0, 0, radius, (x, z) -> 90 + x, site).standing, "seed " + seed + ": a rock on a hillside");
            // level ground east of the site's middle, a hillside west of it
            MonolithShape.Ground half = (x, z) -> x >= 0 ? 70 : 70 - x / 2;
            MonolithShape m = new MonolithShape(seed, 0, 0, radius, half, site);
            if (!m.standing) continue;
            stood++;
            if (m.midX != 0 || m.midZ != 0) moved++;
            assertTrue(m.base >= 70 && m.base <= 70 + MonolithShape.LEVEL, "seed " + seed + ": base " + m.base);
            int reach = (int) Math.ceil(m.reach());
            for (int x = m.midX - reach; x <= m.midX + reach; x++) {
                for (int z = m.midZ - reach; z <= m.midZ + reach; z++) {
                    if (m.top(x, z) == Integer.MIN_VALUE) continue;
                    // its ribs and skin wander a little past the points whose ground was asked
                    assertTrue(half.at(x, z) <= m.base + MonolithShape.LEVEL + 3, "seed " + seed + ": rock over the hillside at " + x + " " + z);
                    assertTrue(site.holds(x, z) || Math.hypot(x, z) <= radius + 6, "seed " + seed + ": rock outside its site at " + x + " " + z);
                }
            }
        }
        System.out.printf("monoliths beside a hillside: %d of 40 stand, %d of them moved off the site's middle%n", stood, moved);
        assertTrue(stood >= 28, "only " + stood + " of 40 sites found level ground beside a hillside");
        assertTrue(moved >= stood / 2, "only " + moved + " of " + stood + " rocks moved to the level ground");
    }

    @Test
    void aMonolithStaysInsideItsLandscapeAndIsLeftOutWhereThereIsNoRoom() {
        int kept = 0, smaller = 0, none = 0;
        for (long seed = 1; seed <= 60; seed++) {
            double radius = 110;
            int room = 20 + (int) (seed * 13 % 60);
            MonolithShape.Land disc = (x, z) -> Math.hypot(x - 500, z - 500) <= room;
            MonolithShape whole = new MonolithShape(seed, 500, 500, radius, FLAT, EVERYWHERE);
            MonolithShape m = new MonolithShape(seed, 500, 500, radius, FLAT, disc);
            if (!m.standing) {
                none++;
                assertEquals(Integer.MIN_VALUE, m.top(500, 500));
                assertEquals(0, m.reach());
                continue;
            }
            if (m.reach() < whole.reach() - 1) smaller++;
            else kept++;
            for (int x = 380; x <= 620; x++) {
                for (int z = 380; z <= 620; z++) {
                    if (m.top(x, z) == Integer.MIN_VALUE) continue;
                    // its ribs and skin wander a little past the points that were tried
                    assertTrue(Math.hypot(x - 500, z - 500) <= room + 6, "seed " + seed + ": rock outside its landscape at " + x + " " + z);
                }
            }
        }
        System.out.printf("monoliths in small landscapes: %d whole, %d made smaller, %d left out%n", kept, smaller, none);
        assertTrue(smaller > 0 && none > 0, "no rock was ever made smaller or left out");
        assertFalse(new MonolithShape(3, 0, 0, 100, FLAT, (x, z) -> false).standing);
    }

    @Test
    void aMonolithsStrataRunSlantingAcrossItsFaces() {
        MonolithShape m = new MonolithShape(11, 0, 0, 120, FLAT, EVERYWHERE);
        int smooth = 0, other = 0, slanted = 0, ochre = 0;
        for (int y = 71; y < 100; y++) {
            for (int x = -30; x <= 30; x += 3) {
                MonolithShape.Rock here = m.rock(x, y, 0);
                if (here == MonolithShape.Rock.SMOOTH) smooth++;
                else other++;
                if (here == MonolithShape.Rock.OCHRE) {
                    assertEquals(MonolithShape.Rock.RED, m.rock(x, y - 1, 0));
                    ochre++;
                }
                if (here != m.rock(x + 12, y, 12)) slanted++;
            }
        }
        // mostly smooth red sandstone, broken by bands; a band does not stay at one height across the rock
        assertTrue(smooth > other * 1.5 && other > smooth / 8, smooth + " smooth, " + other + " banded");
        assertTrue(slanted > 30, "level strata: " + slanted);
        assertTrue(ochre > 0 && ochre < other / 4, "ochre should be an accent: " + ochre);
    }

    @Test
    void aFlatEndsInASlopeWhereTheLandClimbs() {
        int floor = 70;
        for (int y = 40; y <= 100; y++) {
            int t = LevelGround.settled(y, floor, 1);
            if (Math.abs(y - floor) <= LevelGround.NEAR) assertEquals(floor, t, "not level at " + y);
            if (Math.abs(y - floor) >= LevelGround.FAR) assertEquals(y, t, "moved at " + y);
            assertTrue(t >= Math.min(y, floor) && t <= Math.max(y, floor), "from " + y + " to " + t);
            // ground that climbs a block climbs at most two here: no wall
            int step = LevelGround.settled(y + 1, floor, 1) - t;
            assertTrue(step >= 0 && step <= 2, "a step of " + step + " at " + y);
            assertEquals(y, LevelGround.settled(y, floor, 0), "moved outside the site at " + y);
        }
        // out to the rim of a site on a slope of one in two: its levelling fades over 22 blocks, and still no wall
        int before = Integer.MIN_VALUE;
        for (int x = 0; x < 60; x++) {
            double share = DuneField.smooth((60 - x) / 22.0);
            int t = LevelGround.settled(floor + x / 2, floor, share);
            if (before != Integer.MIN_VALUE) assertTrue(Math.abs(t - before) <= 2, "a step of " + (t - before) + " at " + x);
            before = t;
        }
    }
}
