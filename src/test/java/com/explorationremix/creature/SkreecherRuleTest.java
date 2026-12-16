package com.explorationremix.creature;

import com.explorationremix.creature.SkreecherRule.Verdict;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * When one more of Alex's Mobs' skreechers may come out (0.39.0, Taran: "turn down the spawn rates instead of disabling
 * them"): the wait round a player, the most round a player, and the spacing from the others.
 */
class SkreecherRuleTest {
    private static final long NONE = Long.MAX_VALUE, GAP = 30 * 20;

    private static Verdict at(double sx, double sz, double[] others, int most, double spacing, long since) {
        return SkreecherRule.judge(sx, 0, sz, 0, 0, 0, others, others.length / 3, most, spacing, since, GAP);
    }

    @Test
    void theFirstComesOut() {
        assertEquals(Verdict.COMES_OUT, at(40, 0, new double[0], 4, 32, NONE));
    }

    @Test
    void noneComeOutWithNoneAllowed() {
        assertEquals(Verdict.TOO_MANY, at(40, 0, new double[0], 0, 32, NONE));
    }

    @Test
    void theNextWaitsItsTurn() {
        assertEquals(Verdict.TOO_SOON, at(40, 0, new double[0], 4, 32, GAP - 1));
        assertEquals(Verdict.COMES_OUT, at(40, 0, new double[0], 4, 32, GAP));
        assertEquals(Verdict.COMES_OUT, SkreecherRule.judge(40, 0, 0, 0, 0, 0, new double[0], 0, 4, 32, 0, 0), "no wait when the gap is 0");
    }

    @Test
    void noMoreThanTheMostRoundAPlayer() {
        double[] three = {100, 0, 0, -100, 0, 0, 0, 0, 100};
        assertEquals(Verdict.COMES_OUT, at(40, 40, three, 4, 32, NONE));
        double[] four = {100, 0, 0, -100, 0, 0, 0, 0, 100, 0, 0, -100};
        assertEquals(Verdict.TOO_MANY, at(40, 40, four, 4, 32, NONE));
    }

    @Test
    void onesFarFromThePlayerDoNotCount() {
        // four of them, but two past the 128 blocks the game spawns in round the player at 0, 0, 0
        double[] four = {100, 0, 0, -100, 0, 0, 0, 0, 129, 0, 90, -100};
        assertEquals(Verdict.COMES_OUT, at(40, 40, four, 4, 32, NONE));
    }

    @Test
    void notRightBesideAnother() {
        double[] one = {60, 0, 40};
        assertEquals(Verdict.TOO_CLOSE, at(40, 40, one, 4, 32, NONE));
        assertEquals(Verdict.COMES_OUT, at(40, 40, one, 4, 20, NONE));
        assertEquals(Verdict.COMES_OUT, at(40, 40, one, 4, 0, NONE), "no spacing when it is 0");
    }

    @Test
    void sinceTheLast() {
        assertEquals(NONE, SkreecherRule.since(500, null));
        assertEquals(NONE, SkreecherRule.since(500, 900L), "a time from another world is long ago");
        assertEquals(100, SkreecherRule.since(500, 400L));
    }
}
