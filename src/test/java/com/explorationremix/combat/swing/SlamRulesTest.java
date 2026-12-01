package com.explorationremix.combat.swing;

import com.explorationremix.combat.Poise;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An axe's slam (Taran 2026-12-01, the cards' picks): the shockwave reaches about 3 blocks round from a hop and about 5
 * from a long drop, gives what it catches a third of the blow (less towards its edge) and throws it up and away, and
 * catches only what stands on the ground; the ground heaves in a ring that runs out to its edge and settles.
 */
class SlamRulesTest {
    @Test
    void itReachesAbout3BlocksFromAHopAnd5FromALongDrop() {
        assertEquals(3.0, SlamRules.radius(0.0), 1.0E-9);
        assertEquals(3.0, SlamRules.radius(1.25), 1.0E-9, "a jump on the flat");
        assertEquals(5.0, SlamRules.radius(8.0), 1.0E-9);
        assertEquals(5.0, SlamRules.radius(40.0), 1.0E-9, "never wider");
        double mid = SlamRules.radius(4.0);
        assertTrue(mid > 3.5 && mid < 4.0, "between: " + mid);
    }

    /** An iron axe (9) off a hop: 18 on the creature in front, 6 next to where the axe met the ground, 4.2 at the edge. */
    @Test
    void whatItCatchesTakesAThirdOfTheBlowLessTowardsItsEdge() {
        float blow = 9.0F * Poise.jumpDamage(1.25, true);
        assertEquals(18.0F, blow, 1.0E-4);
        assertEquals(6.0F, blow * SlamRules.share(SlamRules.out(0.0, 3.0)), 1.0E-4);
        assertEquals(4.2F, blow * SlamRules.share(SlamRules.out(3.0, 3.0)), 1.0E-4);
        float last = Float.MAX_VALUE;
        for (double d = 0.0; d <= 3.0; d += 0.25) {
            float s = SlamRules.share(SlamRules.out(d, 3.0));
            assertTrue(s <= last, "less further out: " + d);
            last = s;
        }
        // and wears off its poise as an axe's hit of that much does
        assertEquals(6.0F * Poise.Weapon.AXE.factor, SlamRules.poise(6.0F), 1.0E-6);
        assertEquals(0.0F, SlamRules.poise(-1.0F), 1.0E-6);
    }

    @Test
    void itThrowsUpAndAwayHarderNearTheAxe() {
        assertEquals(SlamRules.OUT_NEAR, SlamRules.throwOut(0.0), 1.0E-9);
        assertEquals(SlamRules.OUT_EDGE, SlamRules.throwOut(1.0), 1.0E-9);
        assertEquals(SlamRules.UP_NEAR, SlamRules.throwUp(0.0), 1.0E-9);
        assertEquals(SlamRules.UP_EDGE, SlamRules.throwUp(1.0), 1.0E-9);
        assertTrue(SlamRules.throwOut(0.5) < SlamRules.OUT_NEAR && SlamRules.throwOut(0.5) > SlamRules.OUT_EDGE);
        assertEquals(SlamRules.throwOut(1.0), SlamRules.throwOut(3.0), 1.0E-9, "nothing past the edge");
    }

    @Test
    void itCatchesWhatStandsOnTheGroundOrAStepOffItAndPassesUnderWhatFlies() {
        assertTrue(SlamRules.caught(0.0, true), "on the ground");
        assertTrue(SlamRules.caught(1.0, true), "on a step up");
        assertTrue(SlamRules.caught(-1.0, true), "on a step down");
        assertTrue(SlamRules.caught(0.4, false), "in a hop");
        assertFalse(SlamRules.caught(1.0, false), "flying a block up");
        assertFalse(SlamRules.caught(3.0, true), "on a ledge over it");
        assertFalse(SlamRules.caught(-2.5, true), "in a pit under it");
    }

    @Test
    void theGroundHeavesInARingThatRunsOutToItsEdgeAndSettles() {
        // the ring reaches the edge in a little over 4 ticks from a hop, in about 7 from a long drop
        assertEquals(3.0 / SlamRules.SPEED, SlamRules.reach(3.0), 1.0E-5);
        assertTrue(SlamRules.reach(3.0) > 4.0F && SlamRules.reach(3.0) < 4.5F);
        assertTrue(SlamRules.reach(5.0) > 7.0F && SlamRules.reach(5.0) < 7.5F);
        assertEquals(SlamRules.reach(5.0) + SlamRules.SETTLE, SlamRules.length(5.0), 1.0E-5);
        // each block: still before the ring, up to its top, back down, one small bounce, still after
        float top = SlamRules.height(0.0, 3.0, 1.0F);
        assertEquals(SlamRules.HEIGHT, top, 1.0E-6);
        assertEquals(0.0F, SlamRules.lift(top, -0.5F), 1.0E-6);
        assertEquals(0.0F, SlamRules.lift(top, 0.0F), 1.0E-6);
        assertEquals(top, SlamRules.lift(top, SlamRules.RISE), 1.0E-5);
        assertEquals(0.0F, SlamRules.lift(top, SlamRules.FALL), 1.0E-5);
        assertEquals(0.0F, SlamRules.lift(top, SlamRules.SETTLE), 1.0E-6);
        assertEquals(0.0F, SlamRules.lift(top, 30.0F), 1.0E-6);
        float bounce = SlamRules.lift(top, (SlamRules.FALL + SlamRules.SETTLE) * 0.5F);
        assertEquals(top * SlamRules.BOUNCE, bounce, 1.0E-5);
        // smooth: no jump between frames
        float last = 0.0F;
        for (float t = -1.0F; t <= SlamRules.SETTLE + 1.0F; t += 0.05F) {
            float h = SlamRules.lift(top, t);
            assertTrue(h >= 0.0F && h <= top + 1.0E-6F, "within its jump at " + t);
            assertTrue(Math.abs(h - last) < top * 0.1F, "no jump at " + t);
            last = h;
        }
        // lower further out, and lower for a weaker slam
        assertEquals(SlamRules.HEIGHT * SlamRules.HEIGHT_EDGE, SlamRules.height(3.0, 3.0, 1.0F), 1.0E-6);
        assertTrue(SlamRules.height(1.5, 3.0, 1.0F) < top && SlamRules.height(1.5, 3.0, 1.0F) > SlamRules.height(3.0, 3.0, 1.0F));
        assertTrue(SlamRules.height(0.0, 3.0, 0.7F) < top);
    }

    @Test
    void aBlockTiltsItsNearSideUpAsItRisesAndDownAsItFalls() {
        float top = SlamRules.HEIGHT;
        assertTrue(SlamRules.tilt(top, SlamRules.RISE * 0.5F) > 0.0F, "rising");
        assertTrue(SlamRules.tilt(top, (SlamRules.RISE + SlamRules.FALL) * 0.5F) < 0.0F, "falling");
        for (float t = -1.0F; t <= SlamRules.SETTLE + 1.0F; t += 0.05F) {
            float tilt = SlamRules.tilt(top, t);
            assertTrue(Math.abs(tilt) <= SlamRules.TILT_MOST + 1.0E-5F, "never past its most at " + t);
            // its lower edge never dips under where its top lay at rest
            assertTrue(0.5F * Math.sin(Math.toRadians(Math.abs(tilt))) <= SlamRules.lift(top, t) + 1.0E-5F, "sinks at " + t);
        }
        assertEquals(0.0F, SlamRules.tilt(top, SlamRules.SETTLE + 1.0F), 1.0E-6);
        assertTrue(SlamRules.tilt(top, SlamRules.RISE * 0.25F) > SlamRules.TILT_MOST * 0.5F, "it tilts as it starts up");
    }

    @Test
    void theGroundHeavesHardestWhenTheBlowStruckAndFromHigher() {
        assertTrue(SlamRules.strength(true, 1.25) > SlamRules.strength(false, 1.25));
        assertTrue(SlamRules.strength(true, 8.0) > SlamRules.strength(true, 1.25));
        assertEquals(1.0F, SlamRules.strength(true, 8.0), 1.0E-6);
        assertTrue(SlamRules.strength(false, 1.25) > 0.5F, "a slam into nothing still heaves the ground");
    }
}
