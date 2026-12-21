package com.explorationremix.world.surface.land;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The dry lands' shapes (biome overhaul, Phase 4, 0.42.0), which every chunk works out for its own columns from the
 * seed alone: the Dune Sea's dunes ({@link DuneField}) rise and fall without a step a chunk border could show, stand
 * tall in places and low in others, and lie the same way for a seed every time; a Lone Monolith ({@link MonolithShape})
 * is one sloping rock with no level top, stands whole inside its own landscape, shrinks to fit a small one and is left
 * out where there is no room for it.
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
        double wx = Math.cos(dunes.wind()), wz = Math.sin(dunes.wind());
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

    private static final MonolithShape.Ground FLAT = (x, z) -> 70;
    private static final MonolithShape.Land EVERYWHERE = (x, z) -> true;

    @Test
    void aMonolithIsOneSlopingRockWithNoLevelTop() {
        for (long seed = 1; seed <= 40; seed++) {
            double radius = 75 + (seed * 37 % 60);
            MonolithShape m = new MonolithShape(seed, 1000, -2000, radius, FLAT, EVERYWHERE);
            assertTrue(m.standing);
            assertEquals(70, m.base);
            int reach = (int) Math.ceil(m.reach()), columns = 0, highest = Integer.MIN_VALUE, atTop = 0;
            assertTrue(reach < radius * 0.75, "seed " + seed + ": a rock reaching " + reach + " in a site of radius " + radius);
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
            assertTrue(highest >= m.base + 13, "seed " + seed + ": a rock only " + (highest - m.base) + " high");
            assertTrue(columns > 400, "seed " + seed + ": " + columns + " columns of rock");
            // a domed top: its highest level is a small part of it, never a flat table
            assertTrue(atTop < columns / 6, "seed " + seed + ": a level top of " + atTop + " columns out of " + columns);
            assertEquals(Integer.MIN_VALUE, m.top(1000 + reach + 30, -2000));
            assertTrue(m.outside(1000 + reach + 30, -2000) > 10);
        }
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
        int smooth = 0, other = 0, slanted = 0;
        for (int y = 71; y < 100; y++) {
            for (int x = -30; x <= 30; x += 3) {
                MonolithShape.Rock here = m.rock(x, y, 0);
                if (here == MonolithShape.Rock.SMOOTH) smooth++;
                else other++;
                if (here != m.rock(x + 12, y, 12)) slanted++;
            }
        }
        // mostly smooth red sandstone, broken by bands; a band does not stay at one height across the rock
        assertTrue(smooth > other * 1.5 && other > smooth / 8, smooth + " smooth, " + other + " banded");
        assertTrue(slanted > 30, "level strata: " + slanted);
    }
}
