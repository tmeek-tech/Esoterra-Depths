package com.explorationremix.creature.bat;

import com.explorationremix.creature.MossbackEntity;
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
        // its walk home, a carry, its roam, its search (on a wall too): on the move
        double floor = MossbackEntity.SPEED, wall = 0.85 * floor;
        for (double pace : new double[]{0.6, 0.65, MossbackEntity.ROAM_SPEED, MossbackEntity.SEARCH_SPEED})
            for (double moved : new double[]{pace * floor, pace * wall})
                assertEquals(HUNTER, hunterRange(moved), "moving " + moved);
        // its chase and its rush, on the floor and on a wall: running
        for (double pace : new double[]{MossbackEntity.CHASE_SPEED, MossbackEntity.BURST_SPEED})
            for (double moved : new double[]{pace * floor, pace * wall})
                assertEquals(HUNTER_RUN, hunterRange(moved), "running " + moved);
        assertTrue(HUNTER >= 2.0 * PLAYER_RUN, "a burst from further off than a player could startle it means a hunter");
        assertTrue(HUNTER_HEARD < HUNTER && HUNTER_HEARD > PLAYER, "heard on the rock nearer than seen");
        assertEquals(Math.max(HUNTER_RUN, PLAYER_RUN), REACH);
        assertEquals(16.0, HUNTER, "16 blocks (the bats card, 0.26.8: further, the same warning time)");
        assertEquals(20.0, HUNTER_RUN, "and 20 running");
    }

    /**
     * The warning a colony gives (Taran's first card picked 12 blocks when a Mossback roamed at 0.1 a tick, 16 running
     * when it chased at 0.24): it goes up about as long before a Mossback gets there as it did, now the lizard is faster.
     */
    @Test
    void itGoesUpAsLongBeforeAFasterMossbackGetsThere() {
        double roamBefore = 12.0 / 0.1, runBefore = 16.0 / 0.24;
        double roam = HUNTER / (MossbackEntity.ROAM_SPEED * MossbackEntity.SPEED);
        double run = HUNTER_RUN / (MossbackEntity.CHASE_SPEED * MossbackEntity.SPEED);
        assertEquals(roamBefore, roam, 0.1 * roamBefore, "ticks of warning before a roaming Mossback arrives");
        assertEquals(runBefore, run, 0.15 * runBefore, "ticks of warning before a running Mossback arrives");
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
