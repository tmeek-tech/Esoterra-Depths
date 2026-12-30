package com.explorationremix.client;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the ceilings of the wet caves drip, and when ({@link DripSpots}). */
class DripSpotsTest {
    /** Low rock drips more than level rock and tips the most, more of them all where more is asked for, and none at none. */
    @Test
    void lowPlacesDripMost() {
        Random r = new Random(4);
        int[] n = new int[3], twice = new int[3];
        int all = 100_000;
        for (int k = 0; k < all; k++) {
            int x = r.nextInt(100_000) - 50_000, y = r.nextInt(120) - 60, z = r.nextInt(100_000) - 50_000;
            for (int from = 0; from < 3; from++) {
                assertFalse(DripSpots.drips(x, y, z, from, 0));
                if (DripSpots.drips(x, y, z, from, 1)) {
                    n[from]++;
                    assertTrue(DripSpots.drips(x, y, z, from, 2), "a spot that drips does so at a greater amount too");
                    assertTrue(DripSpots.may(x, y, z, 1), "never passed over unread");
                }
                if (DripSpots.drips(x, y, z, from, 2)) twice[from]++;
            }
        }
        assertEquals(0.045, n[DripSpots.LEVEL] / (double) all, 0.004);
        assertEquals(0.16, n[DripSpots.LOW] / (double) all, 0.006);
        assertEquals(0.24, n[DripSpots.TIP] / (double) all, 0.008);
        for (int from = 0; from < 3; from++) assertEquals(2, twice[from] / (double) n[from], 0.08);
    }

    /** Drops come one by one: each spot in its own time, slowly for the most part, and gathered before the next is due. */
    @Test
    void eachInItsOwnTime() {
        Random r = new Random(5);
        int slow = 0, all = 50_000;
        for (int k = 0; k < all; k++) {
            int x = r.nextInt(10_000), y = r.nextInt(60), z = r.nextInt(10_000), period = DripSpots.period(x, y, z);
            assertTrue(period >= DripSpots.LEAST && period <= DripSpots.MOST, "" + period);
            assertTrue(DripSpots.phase(x, y, z) >= 0 && DripSpots.phase(x, y, z) < period);
            int gathers = DripSpots.gathers(period, r.nextDouble());
            assertTrue(gathers >= 16 && gathers < period, gathers + " of " + period);
            for (int i = 0; i < 2; i++) {
                double at = DripSpots.at(x, y, z, i);
                assertTrue(at > 0.15 && at < 0.85, "" + at);
            }
            if (period >= 100) slow++;
        }
        assertTrue(slow > all * 0.75, "" + slow);
    }
}
