package com.explorationremix.creature.choir;

import org.junit.jupiter.api.Test;

import static com.explorationremix.creature.choir.ChoirActs.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The Hollow Choir's clock (the remake, 0.26.3): every blow is wound up where it can be seen, lands once inside its act,
 * and can be got out of the way of; the shapes the server strikes by are the ones the floor's signs show.
 */
class ChoirActsTest {
    private static final int[] BLOWS = {SWEEP, STAB, SLAM, BITE, TAIL, BREATH, SONG, CHARGE, BLOOM};

    @Test
    void everyBlowIsWoundUpThenLandsInsideItsAct() {
        for (int act : BLOWS)
            for (int phase = 1; phase <= 3; phase++) {
                int w = wind(act, phase), at = strikeAt(act, phase), len = length(act, phase);
                String n = NAMES[act] + " in phase " + phase;
                assertTrue(w >= 10, n + " is wound up for only " + w + " ticks: too quick to see coming");
                assertTrue(at >= w && at < len, n + " lands at " + at + ", outside its act (wound up to " + w + ", over at " + len + ")");
                assertTrue(windingUp(act, phase, w - 1), n + " is not winding up the tick before it lets go");
                assertFalse(windingUp(act, phase, w), n + " is still winding up as it lets go");
                if (phase > 1) assertTrue(w <= wind(act, phase - 1), n + " winds up slower than in the phase before");
                // the breath only draws them in; everything else hurts
                if (act != BREATH) assertTrue(damage(act) > 0, n + " does nothing");
            }
        for (int act = 0; act < NAMES.length; act++) if (!blow(act)) assertFalse(windingUp(act, 1, 0));
    }

    @Test
    void onlyTheBlowsOfItsBladesBiteAndTailCanBeParried() {
        for (int act : BLOWS) {
            boolean p = act == SWEEP || act == STAB || act == BITE || act == TAIL;
            assertEquals(p, parryable(act), NAMES[act]);
            assertTrue(!parryable(act) || blockable(act), NAMES[act] + " can be parried but not blocked");
        }
        assertFalse(blockable(SONG), "a ring of song is jumped, not blocked");
        assertFalse(blockable(BREATH));
        assertFalse(blockable(BLOOM));
    }

    @Test
    void theSweepCrossesItsWholeArcOnceAndNoFurther() {
        for (int phase = 1; phase <= 3; phase++)
            for (int side : new int[]{1, -1}) {
                int w = wind(SWEEP, phase);
                assertEquals(side * SWEEP_ARC, sweepAngle(phase, side, 0), 1e-9, "it is not drawn back to its side");
                assertEquals(side * SWEEP_ARC, sweepAngle(phase, side, w), 1e-9, "it leaves its side before the wind-up ends");
                assertEquals(-side * SWEEP_ARC, sweepAngle(phase, side, w + SWEEP_SPAN), 1e-9, "it does not reach the far side");
                for (double a = -SWEEP_ARC; a <= SWEEP_ARC; a += 0.01) {
                    int crossed = 0;
                    for (int t = 0; t <= length(SWEEP, phase); t++) if (sweepCrosses(phase, side, t, a)) crossed++;
                    assertTrue(crossed >= 1, "the sweep skips " + Math.toDegrees(a) + " degrees");
                    assertTrue(crossed <= 2, "the sweep crosses " + Math.toDegrees(a) + " degrees " + crossed + " times");
                }
                for (int t = 0; t <= length(SWEEP, phase); t++) {
                    assertFalse(sweepCrosses(phase, side, t, SWEEP_ARC + 0.2), "it strikes past its arc");
                    assertFalse(sweepCrosses(phase, side, t, -SWEEP_ARC - 0.2), "it strikes past its arc");
                }
                // nothing lands during the wind-up, however near the blade is drawn
                for (int t = 0; t <= w; t++) assertFalse(sweepCrosses(phase, side, t, side * SWEEP_ARC));
            }
    }

    @Test
    void theTailSweepsBehindItOnce() {
        for (int phase = 1; phase <= 3; phase++)
            for (int side : new int[]{1, -1}) {
                int w = wind(TAIL, phase);
                assertEquals(0, tailAngle(phase, side, 0), 1e-9, "the tail starts away from straight behind");
                assertEquals(side * TAIL_FROM, tailAngle(phase, side, w), 1e-9);
                for (double a = -TAIL_TO * side; side * a <= TAIL_FROM; a += side * 0.01) {
                    int crossed = 0;
                    for (int t = 0; t <= length(TAIL, phase); t++) if (tailCrosses(phase, side, t, a)) crossed++;
                    assertTrue(crossed >= 1 && crossed <= 2, "the tail crosses " + Math.toDegrees(a) + " degrees " + crossed + " times");
                }
            }
    }

    @Test
    void ringsOfSongRunOutAlongTheFloorAndCanBeJumped() {
        for (int phase = 1; phase <= 3; phase++) {
            assertEquals(phase >= 2 ? 2 : 1, songRings(phase));
            for (int k = 0; k < songRings(phase); k++) {
                assertTrue(Double.isNaN(songRadius(phase, k, wind(SONG, phase) + k * SONG_GAP - 1)), "a ring has left before its time");
                double last = 0;
                int lived = 0;
                for (int t = 0; t <= songEnd(phase); t++) {
                    double r = songRadius(phase, k, t);
                    if (Double.isNaN(r)) continue;
                    assertTrue(r > last, "a ring runs back in");
                    assertTrue(r <= SONG_MAX);
                    last = r;
                    lived++;
                }
                assertTrue(last > SONG_MAX - songSpeed(phase) - 1e-9, "ring " + k + " is spent at " + last + ", short of the bowl's rim");
                assertTrue(lived > 0);
                assertTrue(Double.isNaN(songRadius(phase, k, songEnd(phase))), "a ring outlives the act");
                // nobody standing anywhere on its way is skipped between two ticks; somebody a jump up always is
                for (double d = SONG_R0 + 0.5; d < SONG_MAX - 1; d += 0.05) {
                    boolean struck = false, overJump = false;
                    for (int t = 0; t <= songEnd(phase); t++) {
                        double r = songRadius(phase, k, t);
                        struck |= songStrikes(phase, r, d, 0, Double.MAX_VALUE);
                        overJump |= songStrikes(phase, r, d, 0.8, Double.MAX_VALUE);
                    }
                    assertTrue(struck, "ring " + k + " skips someone " + d + " out");
                    assertFalse(overJump, "ring " + k + " strikes someone in the air");
                }
            }
        }
        // and it stops at whatever stands in its way
        assertFalse(songStrikes(1, 10, 10, 0, 9.5));
        assertTrue(songStrikes(1, 10, 10, 0, 10.5));
    }

    @Test
    void theSlicesRoundARingComeBackToThemselves() {
        for (int s = 0; s < SLICES; s++) {
            double a = sliceAngle(s);
            assertEquals(s, slice(Math.cos(a), Math.sin(a)));
        }
    }

    @Test
    void theBreathTugsHarderFromFurther() {
        assertEquals(TUG_NEAR, tug(0), 1e-9);
        assertEquals(TUG_FAR, tug(BREATH_RANGE), 1e-9);
        assertTrue(tug(5) < tug(12));
        for (int k = 1; k < BREATH_TUGS.length; k++) assertTrue(BREATH_TUGS[k] > BREATH_TUGS[k - 1]);
        assertTrue(wind(BREATH, 1) + BREATH_TUGS[BREATH_TUGS.length - 1] < length(BREATH, 1), "the last tug is after the breath is over");
    }

    @Test
    void everyActStandsItSomewhereSane() {
        Pose p = new Pose();
        for (int act = 0; act < NAMES.length; act++)
            for (int phase = 1; phase <= 3; phase++)
                for (int side : new int[]{1, -1})
                    for (double t = 0; t <= Math.max(40, length(act, phase) + 5); t += 0.5) {
                        pose(p, act, phase, side, t, 5.0, 0.0, side * 1.5);
                        String n = NAMES[act] + " phase " + phase + " side " + side + " at " + t;
                        double[] all = {p.rear, p.crouch, p.collapse, p.roll, p.neck, p.head, p.jaw, p.look, p.tail, p.tailLift,
                                p.song, p.lean, p.ribs, p.edge};
                        for (double v : all) assertTrue(Double.isFinite(v), n + ": a channel is not a number");
                        for (double v : p.blade) assertTrue(Double.isFinite(v), n + ": a blade is not a number");
                        assertTrue(p.collapse >= 0 && p.collapse <= 1, n + ": collapsed " + p.collapse);
                        assertTrue(p.ribs >= 0 && p.ribs <= 1, n + ": ribs " + p.ribs);
                        assertTrue(p.jaw >= -0.05 && p.jaw <= 1.05, n + ": jaw " + p.jaw);
                        assertTrue(Math.abs(p.rear) < 1.2, n + ": reared " + p.rear);
                        assertTrue(Math.abs(p.roll) < 0.7, n + ": rolled " + p.roll);
                        for (int leg = 0; leg < 2; leg++) {
                            double w = p.blade[leg * 4];
                            assertTrue(w >= 0 && w <= 1, n + ": blade weight " + w);
                        }
                    }
    }
}
