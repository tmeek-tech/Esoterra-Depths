package com.explorationremix.client;

import com.explorationremix.world.lava.LavaCycle;
import com.explorationremix.world.quake.QuakeSchedule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rising lava's own tremor (LavaTremor, 0.29.6): it grows through the build-up and is strongest while the lava climbs,
 * easing into the brim and fading out at full, with nothing in the calm and the fall; its pulse quickens and its hum
 * climbs toward the rise, all without a step between the phases; the lava's own rumbles swell it for a few seconds and
 * come closer together toward the rise.
 */
class LavaTremorTest {
    private static final LavaCycle.Phase CALM = LavaCycle.Phase.CALM, WARNING = LavaCycle.Phase.WARNING, RISE = LavaCycle.Phase.RISE,
            FULL = LavaCycle.Phase.FULL, DRAIN = LavaCycle.Phase.DRAIN;

    @Test
    void itGrowsThroughTheBuildUpAndIsStrongestWhileTheLavaClimbs() {
        double last = -1;
        for (int i = 0; i <= 200; i++) {
            double l = LavaTremor.level(WARNING, i / 200.0, 0);
            assertTrue(l >= last, "the build-up's tremor eased at " + i / 200.0);
            last = l;
        }
        assertEquals(LavaTremor.FROM, LavaTremor.level(WARNING, 0, 0), 1e-12);
        assertEquals(LavaTremor.TO, LavaTremor.level(WARNING, 1, 0), 1e-12);
        double peak = 0;
        for (int i = 0; i <= 200; i++) {
            double l = LavaTremor.level(RISE, i / 200.0, 0);
            assertTrue(l >= LavaTremor.TO - 1e-12 && l <= 1 + 1e-12, "the rise's tremor " + l);
            peak = Math.max(peak, l);
        }
        assertEquals(1, peak, 1e-9);
        // no step from the build-up into the rise, nor from the rise into the full lava
        assertEquals(LavaTremor.level(WARNING, 1, 0), LavaTremor.level(RISE, 0, 0), 1e-12);
        assertEquals(LavaTremor.level(RISE, 1, 0), LavaTremor.level(FULL, 0, 0), 1e-12);
        // at full it fades out over its first 15 seconds
        assertEquals(LavaTremor.TO / 2, LavaTremor.level(FULL, 0.5, LavaTremor.FULL_FADE / 2), 1e-12);
        assertEquals(0, LavaTremor.level(FULL, 0.5, LavaTremor.FULL_FADE), 1e-12);
        assertEquals(0, LavaTremor.level(FULL, 0.9, 5000), 1e-12);
        // the calm and the fall have none of it (the fall keeps its own shake)
        for (LavaCycle.Phase p : new LavaCycle.Phase[]{CALM, DRAIN}) {
            for (int i = 0; i <= 10; i++) assertEquals(0, LavaTremor.level(p, i / 10.0, i * 100), 1e-12, p.name());
        }
    }

    @Test
    void itsPulseQuickensAndItsHumClimbsTowardTheRise() {
        double lastRate = 0, lastPitch = 0;
        for (int i = 0; i <= 200; i++) {
            double u = i / 200.0, r = LavaTremor.rate(WARNING, u, 0), p = LavaTremor.pitch(WARNING, u, 0);
            assertTrue(r >= lastRate && p >= lastPitch, "the pulse slowed or the hum fell at " + u);
            lastRate = r;
            lastPitch = p;
        }
        assertTrue(LavaTremor.rate(WARNING, 1, 0) > LavaTremor.rate(WARNING, 0, 0));
        assertTrue(LavaTremor.pitch(WARNING, 1, 0) > LavaTremor.pitch(WARNING, 0, 0));
        // about a throb a second, and the hum within the pitches the game plays (0.5 to 2)
        for (LavaCycle.Phase ph : LavaCycle.Phase.values()) {
            for (int i = 0; i <= 20; i++) {
                double r = LavaTremor.rate(ph, i / 20.0, i * 20), p = LavaTremor.pitch(ph, i / 20.0, i * 20);
                assertTrue(r >= 0.7 && r <= 1.3, ph + ": " + r + " throbs a second");
                assertTrue(p >= 0.5 && p <= 2, ph + ": pitch " + p);
            }
        }
        // no step between the phases
        assertEquals(LavaTremor.rate(WARNING, 1, 0), LavaTremor.rate(RISE, 0, 0), 1e-12);
        assertEquals(LavaTremor.pitch(WARNING, 1, 0), LavaTremor.pitch(RISE, 0, 0), 1e-12);
        assertEquals(LavaTremor.rate(RISE, 1, 0), LavaTremor.rate(FULL, 0, 0), 1e-12);
        assertEquals(LavaTremor.pitch(RISE, 1, 0), LavaTremor.pitch(FULL, 0, 0), 1e-12);
    }

    @Test
    void theHumIsFaintAtFirstAndNeverLouderThanItsMost() {
        assertEquals(0, LavaTremor.humVolume(0), 1e-12);
        assertEquals(LavaTremor.HUM_MAX, LavaTremor.humVolume(1), 1e-12);
        assertEquals(LavaTremor.HUM_MAX, LavaTremor.humVolume(1.3), 1e-12);
        double first = LavaTremor.humVolume(LavaTremor.FROM);
        assertTrue(first > 0 && first < LavaTremor.HUM_MAX / 2, "the build-up's first hum " + first);
    }

    @Test
    void theLavasRumblesSwellItAndComeCloserTogether() {
        assertEquals(0, LavaTremor.swell(-1), 1e-12);
        assertEquals(0, LavaTremor.swell(LavaTremor.SWELL_LEN), 1e-12);
        assertEquals(0, LavaTremor.swell(Double.NaN), 1e-12);
        assertEquals(0, LavaTremor.swell(0), 1e-12);
        double peak = 0, last = 0;
        for (int age = 0; age < LavaTremor.SWELL_LEN; age++) {
            double s = LavaTremor.swell(age);
            assertTrue(s >= 0 && s <= 1, "swell " + s);
            // smooth: no jump of more than a tenth from one tick to the next
            assertTrue(Math.abs(s - last) < 0.1, "the swell jumped at " + age);
            peak = Math.max(peak, s);
            last = s;
        }
        assertEquals(1, peak, 1e-9);
        for (double r : new double[]{0, 0.3, 0.7, 1}) assertTrue(LavaTremor.rumbleGap(1, r) < LavaTremor.rumbleGap(0, r), "draw " + r);
        assertEquals(Math.round(LavaTremor.RUMBLE_FIRST * 0.75), LavaTremor.rumbleGap(0, 0));
        assertEquals(Math.round(LavaTremor.RUMBLE_LAST * 1.25), LavaTremor.rumbleGap(1, 1));
        // each rumble's swell is over before the next can come
        assertTrue(LavaTremor.SWELL_LEN < LavaTremor.rumbleGap(1, 0));
    }

    @Test
    void aRumbleKeepsClearOfTheNextQuake() {
        // the default 3-minute build-up: quakes at 0, 60, 100, 127, 144, 156 and 164 seconds, nonstop from 169.5
        int w = 3600, stop = QuakeSchedule.nonstopFrom(w);
        assertEquals(7, stop);
        assertEquals(1200, LavaTremor.toNextQuake(0, w));
        assertEquals(1, LavaTremor.toNextQuake(1199, w));
        assertEquals(800, LavaTremor.toNextQuake(1200, w));
        // the last before the nonstop quake counts too
        assertEquals(QuakeSchedule.runUpStart(stop, w) - 3300, LavaTremor.toNextQuake(3300, w));
        assertEquals(Integer.MAX_VALUE, LavaTremor.toNextQuake(QuakeSchedule.runUpStart(stop, w), w));
        // the rig heard a rumble start 2 seconds before the quake at 144 s: now it waits for that quake to pass
        assertTrue(LavaTremor.toNextQuake(2849, w) <= LavaTremor.RUMBLE_AHEAD);
        // and the first three gaps still leave a rumble room to start, after even the longest quake (the config's 10
        // seconds and a quarter more) and before the next comes near
        for (int k = 1; k <= 3; k++) {
            int gap = QuakeSchedule.runUpStart(k, w) - QuakeSchedule.runUpStart(k - 1, w);
            int quake = Math.min(250, QuakeSchedule.runUpLength(k - 1, w));
            assertTrue(gap - quake - LavaTremor.RUMBLE_CLEAR - LavaTremor.RUMBLE_AHEAD > 0, "gap " + k);
        }
    }
}
