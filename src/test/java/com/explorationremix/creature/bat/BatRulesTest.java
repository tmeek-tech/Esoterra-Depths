package com.explorationremix.creature.bat;

import org.junit.jupiter.api.Test;

import static com.explorationremix.creature.bat.BatRules.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * When a roost of Cave Bats goes up: a Mossback on the move from well off, a player only up close, so a colony bursting
 * from the ceiling further off than you could startle it means a hunter is coming.
 */
class BatRulesTest {
    @Test
    void coloniesHoldTwentyToFortyEvenly() {
        assertEquals(MIN, colonySize(0.0));
        assertEquals(MAX, colonySize(0.9999999));
        assertEquals(MAX, colonySize(1.0), "a roll of one is the biggest, not past it");
        assertEquals(MIN, colonySize(-0.5));
        int[] counts = new int[MAX + 1];
        int rolls = (MAX - MIN + 1) * 1000;
        for (int k = 0; k < rolls; k++) counts[colonySize((k + 0.5) / rolls)]++;
        for (int n = MIN; n <= MAX; n++) assertEquals(1000, counts[n], 1, "every size as likely: " + n);
        assertEquals(20, MIN);
        assertEquals(40, MAX);
        assertTrue(MAX <= MOST && MOST <= BatFlock.MAX, "a flock holds the biggest colony a command can make");
    }

    @Test
    void aPlayerOnlyStartlesThemUpClose() {
        assertEquals(4.0, playerRange(false, false), "walking, as near as vanilla's bats let you come");
        assertTrue(playerRange(true, false) < playerRange(false, false), "sneaking, nearer");
        assertTrue(playerRange(false, true) > playerRange(false, false), "running, further");
        assertEquals(playerRange(true, false), playerRange(true, true), "sneaking wins over running");
        assertTrue(HEARD <= PLAYER_SNEAK, "within reach of a hand they go whatever lies between");
    }

    @Test
    void aMossbackOnTheMoveSendsThemUpFromWellOff() {
        assertEquals(0.0, hunterRange(0.0), "one lying still in the plants goes unseen");
        assertEquals(0.0, hunterRange(STILL - 0.001));
        // its roam, its walk home, a carry, its search: on the move
        for (double moved : new double[]{0.1, 0.12, 0.13, 0.17}) assertEquals(HUNTER, hunterRange(moved), "moving " + moved);
        assertEquals(HUNTER_RUN, hunterRange(0.24), "its chase: from further still");
        assertTrue(HUNTER >= 2.0 * PLAYER_RUN, "a burst from further off than a player could startle it means a hunter");
        assertTrue(HUNTER_HEARD < HUNTER && HUNTER_HEARD > PLAYER, "heard on the rock nearer than seen");
        assertEquals(Math.max(HUNTER_RUN, PLAYER_RUN), REACH);
        assertEquals(12.0, HUNTER, "Taran's card pick: 12 blocks");
        assertEquals(16.0, HUNTER_RUN, "and 16 running");
    }

    @Test
    void aMossbackCountsAcrossTheFloorUnderAHighRoost() {
        assertTrue(inBand(0.0), "level with it");
        assertTrue(inBand(-14.0), "on the floor fourteen blocks under a high roost: measured flat, so still in range");
        assertTrue(inBand(-BELOW) && inBand(ABOVE));
        assertFalse(inBand(-BELOW - 0.5), "far down a shaft under it");
        assertFalse(inBand(ABOVE + 0.5), "up over the roost's rock");
        assertTrue(BELOW >= 20.0, "the tallest caves' roosts");
    }

    @Test
    void aColonyHangsInAPatchAboutTwoBlocksAcross() {
        double e = patchExtent(30);
        assertTrue(e > 0.8 && e < 1.6, "thirty reach " + e + " from the anchor's middle");
        assertTrue(patchExtent(MAX) > patchExtent(MIN));
        assertEquals(0.4, patchExtent(0), 1e-9);
        assertTrue(patchExtent(MOST) < Roosts.REACH, "even the biggest fits in the reach the client hangs them in");
    }

    @Test
    void eachColonyGoesOutAtDuskAndIsHomeByMorning() {
        for (int seed = 0; seed < 400; seed++) {
            int out = BatRules.leaveAt(seed), back = BatRules.backAt(seed);
            assertTrue(out >= 12300 && out < 13200, "after sunset: " + out);
            assertTrue(back >= 22300 && back < 23000, "before sunrise: " + back);
            assertFalse(BatRules.nightOut(6000, seed), "in at noon");
            assertTrue(BatRules.nightOut(18000, seed), "out at midnight");
            assertTrue(BatRules.nightOut(out, seed) && !BatRules.nightOut(out - 1, seed), "out from its time");
            assertFalse(BatRules.nightOut(back, seed), "home from its time");
            assertTrue(BatRules.nightOut(24000L * 37 + 18000, seed), "any day");
        }
        // not all at once
        java.util.Set<Integer> times = new java.util.HashSet<>();
        for (int seed = 0; seed < 50; seed++) times.add(BatRules.leaveAt(seed));
        assertTrue(times.size() > 30, "each its own time: " + times.size());
        assertEquals(100, BatRules.since(22400, 22300));
        assertEquals(1700, BatRules.since(24000L * 5, 22300), "past midnight it wraps round");
    }
}
