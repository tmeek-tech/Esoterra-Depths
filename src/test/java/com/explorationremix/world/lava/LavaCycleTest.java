package com.explorationremix.world.lava;

import com.explorationremix.world.lava.LavaCycle.Phase;
import com.explorationremix.world.terrain.GalleriesField;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The lava cycle's phases and heights as a function of the cycle tick (Taran's 20-minute cycle, 2026-11-01), with
 * 0.21.6's smooth plane and 0.25.4's rise: one climb to the brim of the lower Galleries, steady between its eased ends,
 * after a 3-minute build-up, and one quick fall.
 */
class LavaCycleTest {
    /** The rise with the Galleries' pinned height (144) and their default lava table, 10 over their floor at -784. */
    private static final int RISE = GalleriesField.floodBrim(-641) - (-774);
    private static final LavaCycle STD = LavaCycle.standard(RISE);
    private static final int W0 = 15300, R0 = 18900, F0 = 22500, D0 = 23700;

    @Test
    void theDefaultCycleIsTaransTwentyMinutes() {
        assertEquals(127, RISE, "a block under the lips of the ways up into the Wasteland");
        assertEquals(24000, STD.length());
        assertEquals(RISE, STD.rise());
        // 12.75 calm minutes, a 3-minute build-up, a 3-minute rise, a minute at full, a 15-second fall
        assertArrayEquals(new int[]{15300, 3600, 3600, 1200, 300}, STD.lengths());
        assertEquals(0, STD.start(Phase.CALM));
        assertEquals(W0, STD.start(Phase.WARNING));
        assertEquals(R0, STD.start(Phase.RISE));
        assertEquals(F0, STD.start(Phase.FULL));
        assertEquals(D0, STD.start(Phase.DRAIN));
    }

    @Test
    void phasesChangeExactlyAtTheirBoundaries() {
        // {tick, phase, rows of the band under the plane}
        int[][] cases = {
                {0, 0, 0}, {W0 - 1, 0, 0},                  // calm: the lava at its table
                {W0, 1, 0}, {R0 - 1, 1, 0},                 // the build-up: still at its table
                {R0, 2, 0}, {R0 + 1800, 2, 63},             // halfway through the rise, halfway up (63.5 blocks)
                {F0 - 1, 2, RISE},                          // its last tick: every row under
                {F0, 3, RISE}, {D0 - 1, 3, RISE},           // full
                {D0, 4, RISE}, {D0 + 150, 4, 63}, {23999, 4, 0},  // the fall: halfway down in 7.5 seconds
                {24000, 0, 0}, {-1, 4, 0},                  // wrapped round the cycle both ways
        };
        for (int[] c : cases) {
            LavaCycle.State s = STD.at(c[0]);
            assertEquals(Phase.values()[c[1]], s.phase(), "phase at " + c[0]);
            assertEquals(c[2], s.level(), "rows at " + c[0]);
            assertEquals(STD.level(c[0]), s.level());
            assertEquals(STD.height(c[0]), s.height(), 1e-12, "height at " + c[0]);
        }
        assertEquals(RISE / 2.0, STD.at(R0 + 1800).height(), 1e-9, "the rise is even about its middle: halfway in time is halfway up");
        assertEquals(RISE / 2.0, STD.at(D0 + 150).height(), 1e-9);
        LavaCycle.State s = STD.at(R0 + 900);
        assertEquals(900, s.into());
        assertEquals(3600, s.phaseLength());
        assertEquals(2700, s.left());
        assertEquals(0.25, s.progress(), 1e-9);
        assertEquals(R0 + 900, s.tick());
    }

    /**
     * How warm the Galleries' rock is, which the Cobalt Gardens' blooms show as their colour (0.47.0): warming in the calm's
     * last two minutes, before the first quake, hot while the lava climbs and stands, cool again a minute after it falls.
     */
    @Test
    void theRockWarmsBeforeTheQuakesAndCoolsAfterTheFall() {
        int[][] cases = {{0, 1}, {1199, 1}, {1200, 0}, {W0 - 2401, 0}, {W0 - 2400, 1}, {W0 - 1, 1}, {W0, 2}, {R0 - 1, 2}, {R0, 3}, {F0, 3}, {D0 - 1, 3}, {D0, 2}, {23999, 2}};
        for (int[] c : cases) assertEquals(c[1], STD.at(c[0]).warmth(), "at " + c[0]);
        // one step at a time, round the cycle's end too, so that a garden turns through every colour both ways
        for (int t = 0, last = STD.at(23999).warmth(); t < 24000; t++) {
            int now = STD.at(t).warmth();
            assertTrue(Math.abs(now - last) <= 1, "from " + last + " to " + now + " at " + t);
            last = now;
        }
    }

    @Test
    void theLavaRisesInOneGoAndFallsAtOnce() {
        // Taran: "rise all at once instead of in steps": it never stops between the rise's start and its end
        double steady = RISE / (3600 * (1 - LavaCycle.EASE_SHARE));
        double last = 0;
        int lastRows = 0;
        boolean[] reached = new boolean[RISE + 1];
        for (int t = R0; t < F0; t++) {
            double h = STD.height(t), step = STD.height(t + 1) - h;
            int rows = STD.level(t);
            assertTrue(h >= last - 1e-12, "the rise never goes down: " + last + " to " + h + " at " + t);
            assertTrue(step <= steady + 1e-9, "never faster than its steady pace: " + step + " at " + t);
            if (t > R0) assertTrue(step > 0, "no break: the lava moves on at " + t);
            int into = t - R0;
            if (into >= 360 && into < 3240) assertEquals(steady, step, 1e-9, "steady between its eased ends, at " + t);
            assertTrue(rows == lastRows || rows == lastRows + 1, "rows jump from " + lastRows + " to " + rows + " at " + t);
            reached[rows] = true;
            last = h;
            lastRows = rows;
        }
        for (int h = 0; h <= RISE; h++) assertTrue(reached[h], "the rise passes " + h + " rows");
        assertEquals(RISE, STD.height(F0), 1e-12);
        assertEquals(0.79, steady * 20, 0.01, "0.79 blocks a second, steady");
        // it gathers speed over the first 18 seconds and slows over the last: half its pace 9 seconds in and out
        assertEquals(steady / 2, STD.height(R0 + 180.5) - STD.height(R0 + 179.5), 1e-6);
        assertEquals(steady / 2, STD.height(F0 - 179.5) - STD.height(F0 - 180.5), 1e-6);
        // the fall: one smooth drop, never back up, quicker in the middle than at its ends, down at its table for the calm
        last = RISE;
        for (int t = D0; t < STD.length(); t++) {
            double h = STD.height(t);
            assertTrue(h <= last + 1e-12, "the fall never climbs: " + last + " to " + h + " at " + t);
            assertTrue(last - h <= RISE * 1.5 / 300 + 1e-9, "a drop of " + (last - h) + " at " + t);
            last = h;
        }
        assertTrue(STD.height(23999) < 0.01, "all but down on the fall's last tick: " + STD.height(23999));
        assertEquals(0, STD.height(24000), 0);
    }

    @Test
    void theGlideIsSmoothAndEvenAboutItsMiddle() {
        assertEquals(0, LavaCycle.glide(0), 0);
        assertEquals(1, LavaCycle.glide(1), 0);
        assertEquals(0, LavaCycle.glide(-1), 0);
        assertEquals(1, LavaCycle.glide(2), 0);
        assertEquals(0, LavaCycle.glide(Double.NaN), 0);
        assertEquals(0.5, LavaCycle.glide(0.5), 1e-12);
        double a = LavaCycle.EASE_SHARE, last = 0, lastSpeed = 0;
        for (int i = 1; i <= 1000; i++) {
            double u = i / 1000.0, g = LavaCycle.glide(u);
            assertEquals(1, g + LavaCycle.glide(1 - u), 1e-12, "even about its middle at " + u);
            double speed = (g - last) * 1000;
            // its speed never jumps: it changes by at most its steady speed over the ease, a thousandth at a time
            assertTrue(Math.abs(speed - lastSpeed) <= 1 / (1 - a) / (a * 1000) * 1.01 + 1e-9 || i == 1, "a jolt at " + u);
            last = g;
            lastSpeed = speed;
        }
        // the pace the sounds follow: still at the ends, steady in the middle, half way through each ease
        assertEquals(0, LavaCycle.pace(0), 0);
        assertEquals(0, LavaCycle.pace(1), 0);
        assertEquals(0.5, LavaCycle.pace(a / 2), 1e-12);
        assertEquals(1, LavaCycle.pace(0.5), 0);
        assertEquals(0.5, LavaCycle.pace(1 - a / 2), 1e-12);
    }

    @Test
    void theHeightIsSmoothBetweenTicks() {
        // a client draws the plane between ticks: the height there lies between the heights at the ticks either side
        for (int t = R0 - 2; t < 24000 + 2; t += 7) {
            double a = STD.height(t), b = STD.height(t + 1), m = STD.height(t + 0.5);
            assertTrue(m >= Math.min(a, b) - 1e-12 && m <= Math.max(a, b) + 1e-12, "between " + t + " and " + (t + 1) + ": " + a + ", " + m + ", " + b);
        }
        assertEquals(0, STD.height(Double.NaN), 0, "a tick that is not a number reads as the calm");
        assertEquals(STD.height(R0 + 150), STD.height(R0 + 150 + 24000L * 1000), 1e-6, "the cycle repeats");
    }

    @Test
    void rowsCountTheBlocksWhoseMiddleIsUnderTheSurface() {
        // the plane's surface stands 1/9 under the table's Y plus its height; row i is under once i + 0.5 is
        assertEquals(0, STD.rows(0));
        assertEquals(0, STD.rows(0.5 + LavaCycle.SURFACE_DROP - 1e-9));
        assertEquals(1, STD.rows(0.5 + LavaCycle.SURFACE_DROP + 1e-9));
        assertEquals(10, STD.rows(10));
        assertEquals(126, STD.rows(126.5));
        assertEquals(RISE, STD.rows(RISE));
        assertEquals(RISE, STD.rows(1000), "never more than the rise");
        assertEquals(0, STD.rows(-3));
        assertEquals(0, STD.rows(Double.NaN));
    }

    @Test
    void scalingSharesOutTheWholeCycle() {
        double sum = Arrays.stream(LavaCycle.DEFAULT_SHARES).sum();
        assertEquals(20.0, sum, 1e-12, "the default shares are the 20 minutes");
        for (int total : new int[]{1, 7, 1200, 24000, 24001, 36000, 287999}) {
            int[] l = LavaCycle.scale(total, LavaCycle.DEFAULT_SHARES);
            assertEquals(total, Arrays.stream(l).sum(), "sum for " + total);
            for (int i = 0; i < l.length; i++) {
                double exact = total * LavaCycle.DEFAULT_SHARES[i] / 20.0;
                assertTrue(Math.abs(l[i] - exact) < 1.0, "phase " + i + " of " + total + ": " + l[i] + " for " + exact);
            }
        }
        // a 2-minute test cycle keeps the proportions
        assertArrayEquals(new int[]{1530, 360, 360, 120, 30}, LavaCycle.scale(2400, LavaCycle.DEFAULT_SHARES));
        // bad shares fall back on the default ones
        assertArrayEquals(LavaCycle.scale(24000, LavaCycle.DEFAULT_SHARES), LavaCycle.scale(24000, new double[]{0, 0, 0, 0, 0}));
        assertArrayEquals(LavaCycle.scale(24000, LavaCycle.DEFAULT_SHARES), LavaCycle.scale(24000, new double[]{1, 2}));
        assertArrayEquals(LavaCycle.scale(24000, LavaCycle.DEFAULT_SHARES), LavaCycle.scale(24000, new double[]{1, -1, 1, 1, 1}));
        assertThrows(IllegalArgumentException.class, () -> LavaCycle.scale(0, LavaCycle.DEFAULT_SHARES));
    }

    @Test
    void phasesOfNoLengthAreSkipped() {
        // no warning and no full phase: calm straight into the rise, the rise straight into the fall
        LavaCycle c = new LavaCycle(new int[]{100, 0, 40, 0, 40}, 40);
        assertEquals(Phase.CALM, c.at(99).phase());
        assertEquals(Phase.RISE, c.at(100).phase());
        assertEquals(0, c.at(100).level());
        assertTrue(c.at(139).level() >= 39, "all but up on the rise's last tick: " + c.at(139).level());
        assertEquals(Phase.DRAIN, c.at(140).phase());
        assertEquals(40, c.at(140).level());
        for (int t = 0; t < c.length(); t++) {
            LavaCycle.State s = c.at(t);
            assertTrue(s.phaseLength() > 0, "an empty phase was reported at " + t);
            assertTrue(s.into() >= 0 && s.into() < s.phaseLength());
        }
        // an empty first phase
        LavaCycle d = new LavaCycle(new int[]{0, 10, 10, 10, 10}, RISE);
        assertEquals(Phase.WARNING, d.at(0).phase());
        assertThrows(IllegalArgumentException.class, () -> new LavaCycle(new int[]{0, 0, 0, 0, 0}, RISE));
        assertThrows(IllegalArgumentException.class, () -> new LavaCycle(new int[]{1, 2, 3}, RISE));
        assertThrows(IllegalArgumentException.class, () -> new LavaCycle(new int[]{10, -1, 10, 10, 10}, RISE));
    }

    @Test
    void ticksForPhasesAndHeightsRoundTrip() {
        for (Phase p : Phase.values()) {
            assertEquals(p, STD.at(STD.tickOf(p, 0)).phase());
            assertEquals(0, STD.at(STD.tickOf(p, 0)).into());
            assertEquals(p, STD.at(STD.tickOf(p, 1_000_000)).phase(), "into is held inside the phase");
            assertEquals(STD.length(p) - 1, STD.at(STD.tickOf(p, 1_000_000)).into());
            assertEquals(p, LavaCycle.Phase.byId(p.id()));
        }
        assertNull(LavaCycle.Phase.byId("flood"));
        for (int h = 0; h <= RISE; h++) {
            int t = STD.tickForLevel(h);
            assertEquals(h, STD.level(t), "height " + h);
            // the whole rise is the full lava's first tick (the rise's last tick already has every row under)
            if (h > 0 && h < RISE) assertNotEquals(h, STD.level(t - 1), "the first tick at height " + h);
        }
        assertEquals(Phase.CALM, STD.at(STD.tickForLevel(0)).phase());
        assertEquals(Phase.FULL, STD.at(STD.tickForLevel(RISE)).phase());
        assertEquals(Phase.FULL, STD.at(STD.tickForLevel(RISE + 5)).phase());
        // a rise too short for every height: the nearest height under it, from the rise or the fall
        LavaCycle quick = new LavaCycle(new int[]{100, 10, 20, 10, 20}, 40);
        for (int h = 0; h <= 40; h++) {
            int got = quick.level(quick.tickForLevel(h));
            assertTrue(got <= h && got >= h - 3, "height " + h + " in a 20-tick rise: " + got);
        }
    }

    @Test
    void heightsAreFoundInTheFallWhenTheRiseIsEmpty() {
        // a config may give the rise (or the rise and the full phase) no share: /depths lava level must still find each
        // height, in the fall
        for (double[] shares : new double[][]{{12.75, 3, 0, 1, 2}, {12.75, 3, 0, 0, 2}}) {
            LavaCycle c = new LavaCycle(LavaCycle.scale(24000, shares), RISE);
            for (int h = 0; h <= RISE; h++) assertEquals(h, c.level(c.tickForLevel(h)), "height " + h + " with shares " + Arrays.toString(shares));
        }
        // a 1-tick rise skips every height between 0 and full; the fall has them
        LavaCycle blink = new LavaCycle(new int[]{17999, 2000, 1, 1333, 2667}, RISE);
        for (int h = 0; h <= RISE; h++) assertEquals(h, blink.level(blink.tickForLevel(h)), "height " + h + " after a 1-tick rise");
    }
}
