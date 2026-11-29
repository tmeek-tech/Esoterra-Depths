package com.explorationremix.world.quake;

import com.explorationremix.world.lava.LavaCycle;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * When the quakes come (0.9.0, spec 4.1): the tremors' and the big quakes' gaps, tremors kept clear of big quakes, the
 * gates that skip or hold them, and the same quakes from the same seed; since 0.25.4 the lava's own quakes (the
 * build-up's, closer and closer together, then one nonstop through the rise) and the calm's kept out of their window.
 */
class QuakeScheduleTest {
    /** The pick's numbers: tremors every 30 to 60 s, big quakes every 3 to 7 minutes lasting 10 s. */
    private static final QuakeSchedule.Settings PICK = new QuakeSchedule.Settings(true, 30, 60, 3, 7, 10);

    /** A quake the schedule started, and when. */
    private record Got(long at, QuakeSchedule.Start start) {
        long end() { return at + start.duration(); }
    }

    /**
     * Runs a schedule from tick 0 until {@code count} quakes of {@code kind} have started (or {@code until}), visiting
     * each tick something is due at (and the next tick after a start, as the game does), with no quiet window, nothing
     * held and players there.
     */
    private static List<Got> run(QuakeSchedule q, QuakeSchedule.Settings s, int kind, int count, long until) {
        List<Got> out = new ArrayList<>();
        long now = 0;
        int n = 0;
        while (n < count && now < until) {
            QuakeSchedule.Start st = q.tick(now, s, null, false, true, false);
            if (st != null) {
                out.add(new Got(now, st));
                if (st.kind() == kind) n++;
            }
            long next = s.tremors() ? Math.min(q.nextTremor(), q.nextBig()) : q.nextBig();
            now = Math.max(now + 1, next);
        }
        return out;
    }

    @Test
    void tremorGapsAndBigGapsAreThePicks() {
        // tremors alone (the big quakes four hours off): 30 to 60 s apart, 30 to 50 ticks long, strength 0.15 to 0.35
        QuakeSchedule q = new QuakeSchedule(1);
        List<Got> got = run(q, new QuakeSchedule.Settings(true, 30, 60, 240, 240, 10), QuakeSchedule.TREMOR, 10_000, Long.MAX_VALUE);
        long min = Long.MAX_VALUE, max = 0;
        Got prev = null;
        for (Got g : got) {
            if (g.start().kind() != QuakeSchedule.TREMOR) {
                // a big quake puts the tremors around it off: the gap across it is not a tremor gap
                prev = null;
                continue;
            }
            assertTrue(g.start().duration() >= 30 && g.start().duration() <= 50);
            assertTrue(g.start().strength() >= 0.15F && g.start().strength() <= 0.35F);
            assertFalse(g.start().silent());
            if (prev != null) {
                long gap = g.at() - prev.at();
                min = Math.min(min, gap);
                max = Math.max(max, gap);
            }
            prev = g;
        }
        assertTrue(min >= 600 && max <= 1200, "tremor gaps " + min + " to " + max + " ticks");
        assertTrue(min < 610 && max > 1190, "the gaps fill the range: " + min + " to " + max);
        // big quakes alone: 3 to 7 minutes from one's end to the next's start, 7.5 to 12.5 s long, strength 0.5 to 1
        q = new QuakeSchedule(2);
        got = run(q, new QuakeSchedule.Settings(false, 30, 60, 3, 7, 10), QuakeSchedule.BIG, 10_000, Long.MAX_VALUE);
        assertEquals(10_000, got.size());
        min = Long.MAX_VALUE;
        max = 0;
        for (int i = 0; i < got.size(); i++) {
            QuakeSchedule.Start s = got.get(i).start();
            assertEquals(QuakeSchedule.BIG, s.kind());
            assertTrue(s.duration() >= 150 && s.duration() <= 250, "duration " + s.duration());
            assertTrue(s.strength() >= 0.5F && s.strength() <= 1F);
            if (i > 0) {
                long gap = got.get(i).at() - got.get(i - 1).end();
                min = Math.min(min, gap);
                max = Math.max(max, gap);
            }
        }
        assertTrue(min >= 3600 && max <= 8400, "big gaps " + min + " to " + max + " ticks");
        assertTrue(min < 3700 && max > 8300, "the gaps fill the range: " + min + " to " + max);
        // the larger bound counts as at least the smaller
        q = new QuakeSchedule(3);
        got = run(q, new QuakeSchedule.Settings(false, 30, 60, 5, 1, 10), QuakeSchedule.BIG, 50, Long.MAX_VALUE);
        for (int i = 1; i < got.size(); i++) assertEquals(6000, got.get(i).at() - got.get(i - 1).end());
    }

    @Test
    void noTremorComesNearABigQuake() {
        QuakeSchedule q = new QuakeSchedule(4);
        List<Got> got = run(q, PICK, QuakeSchedule.BIG, 400, Long.MAX_VALUE);
        List<Got> bigs = new ArrayList<>(), tremors = new ArrayList<>();
        for (Got g : got) (g.start().kind() == QuakeSchedule.BIG ? bigs : tremors).add(g);
        assertTrue(tremors.size() > 2000);
        for (Got t : tremors) {
            for (Got b : bigs) {
                assertTrue(t.at() < b.at() - QuakeSchedule.AROUND_BIG || t.at() >= b.end() + QuakeSchedule.AROUND_BIG,
                        "a tremor at " + t.at() + " by a big quake from " + b.at() + " to " + b.end());
            }
        }
        // the tremors still come: none of the gaps outside a big quake's reach is longer than the pick's
        for (int i = 1; i < tremors.size(); i++) {
            long a = tremors.get(i - 1).at(), b = tremors.get(i).at();
            boolean big = false;
            for (Got g : bigs) if (g.at() < b + QuakeSchedule.AROUND_BIG && g.end() + QuakeSchedule.AROUND_BIG > a) big = true;
            if (!big) assertTrue(b - a <= 1200, "a gap of " + (b - a));
        }
    }

    @Test
    void withNobodyThereQuakesAreSkipped() {
        QuakeSchedule q = new QuakeSchedule(5);
        long firstBig = -1;
        for (long now = 0; now < 200_000; now++) {
            assertNull(q.tick(now, PICK, null, false, false, false));
            if (now == 0) firstBig = q.nextBig();
        }
        assertTrue(q.nextBig() > 200_000 - 8400 && q.nextBig() != firstBig, "skipped quakes are drawn again, not left due");
        assertTrue(q.nextTremor() > 200_000 - 1200);
        // a player comes: the next one due starts as usual
        long now = 200_000;
        QuakeSchedule.Start s = null;
        while (s == null) s = q.tick(now++, PICK, null, false, true, false);
        assertTrue(now - 200_000 <= 8400);
    }

    @Test
    void nothingStartsWhileHeldAndTheDueOneStartsAtTheRelease() {
        QuakeSchedule q = new QuakeSchedule(6);
        for (long now = 0; now < 20_000; now++) assertNull(q.tick(now, PICK, null, true, true, false));
        assertTrue(q.nextBig() < 20_000, "the clock moved on: the big quake fell due while held");
        QuakeSchedule.Start s = q.tick(20_000, PICK, null, false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.BIG, s.kind(), "the big quake due starts at the release");
        // the tremor that fell due too keeps clear of it
        long end = 20_000 + s.duration();
        assertTrue(q.nextTremor() >= end + QuakeSchedule.AROUND_BIG);
        for (long now = 20_001; now < end + QuakeSchedule.AROUND_BIG; now++) assertNull(q.tick(now, PICK, null, false, true, false));
    }

    @Test
    void tremorsOff() {
        QuakeSchedule q = new QuakeSchedule(7);
        List<Got> got = run(q, new QuakeSchedule.Settings(false, 30, 60, 3, 7, 10), QuakeSchedule.BIG, 100, Long.MAX_VALUE);
        assertEquals(100, got.size());
        for (Got g : got) assertEquals(QuakeSchedule.BIG, g.start().kind());
    }

    // ======================================================================================== the lava's own quakes

    /** Taran's cycle with the flood's rise: 12.75 calm minutes, a 3-minute build-up, a 3-minute rise, 1 full, 15 s of fall. */
    private static final LavaCycle CYCLE = LavaCycle.standard(127);
    private static final int W0 = CYCLE.start(LavaCycle.Phase.WARNING), R0 = CYCLE.start(LavaCycle.Phase.RISE),
            F0 = CYCLE.start(LavaCycle.Phase.FULL), W = CYCLE.length(LavaCycle.Phase.WARNING);

    /** The schedule's view of {@code c} at cycle tick {@code t}. */
    private static QuakeSchedule.Lava lava(LavaCycle c, long t) { return QuakeSchedule.Lava.of(c, c.at(t)); }

    @Test
    void theBuildUpsQuakesComeCloserAndCloserTogether() {
        // a 3-minute build-up: quakes at 0, 60, 100, 127, 144, 156 and 164 seconds, each gap two thirds of the last
        int[] starts = {0, 1200, 2000, 2533, 2889, 3126, 3284, 3389};
        for (int k = 0; k < starts.length; k++) assertEquals(starts[k], QuakeSchedule.runUpStart(k, W), "quake " + k);
        for (int k = 2; k < starts.length; k++) {
            double ratio = (starts[k] - starts[k - 1]) / (double) (starts[k - 1] - starts[k - 2]);
            assertEquals(2.0 / 3.0, ratio, 0.02, "gap " + k);
        }
        // each shakes for at most 70% of the gap to the next, so a still moment parts them, and the shaking goes
        // nonstop where the next would be under 3 seconds: from the eighth's start, 10.5 seconds before the rise
        for (int k = 0; k < 7; k++) {
            int gap = QuakeSchedule.runUpStart(k + 1, W) - QuakeSchedule.runUpStart(k, W);
            assertTrue(QuakeSchedule.runUpLength(k, W) <= 0.7 * gap && QuakeSchedule.runUpLength(k, W) >= QuakeSchedule.RUN_UP_MIN);
        }
        assertEquals(7, QuakeSchedule.nonstopFrom(W));
        assertEquals(211, W - QuakeSchedule.runUpStart(7, W));
        // a build-up too short for a quake of its own shakes nonstop throughout
        assertEquals(0, QuakeSchedule.nonstopFrom(100));
        assertEquals(0, QuakeSchedule.nonstopFrom(0));
        assertEquals(0, QuakeSchedule.runUpStart(3, 0));
    }

    /**
     * Twenty of Taran's cycles, tick by tick, each quake taking its length to run: the calm's quakes keep out of the
     * lava's window, the build-up's come at their times growing stronger, and one nonstop quake runs from 10.5
     * seconds before the rise to its end.
     */
    @Test
    void overTwentyCyclesTheLavasQuakesComeAtTheirTimes() {
        QuakeSchedule q = new QuakeSchedule(8);
        List<Got> got = new ArrayList<>();
        long running = Long.MIN_VALUE;
        for (long now = 0; now < 20L * CYCLE.length(); now++) {
            QuakeSchedule.Start s = q.tick(now, PICK, lava(CYCLE, now), false, true, now < running);
            if (s == null) continue;
            assertFalse(now < running, "a quake started over another at " + now);
            got.add(new Got(now, s));
            running = now + s.duration();
        }
        int stop = QuakeSchedule.nonstopFrom(W);
        int calmBigs = 0, tremors = 0;
        for (int n = 0; n < 20; n++) {
            long base = (long) n * CYCLE.length();
            List<Got> runUp = new ArrayList<>();
            Got firstCalmBig = null;
            for (Got g : got) {
                long t = g.at() - base;
                if (t < 0 || t >= CYCLE.length()) continue;
                QuakeSchedule.Start s = g.start();
                if (t >= W0) {
                    runUp.add(g);
                    continue;
                }
                if (s.kind() == QuakeSchedule.TREMOR) {
                    tremors++;
                    assertTrue(t < W0 - QuakeSchedule.AROUND_BIG, "a tremor " + (W0 - t) + " ticks before the build-up");
                } else {
                    assertEquals(QuakeSchedule.BIG, s.kind());
                    calmBigs++;
                    if (firstCalmBig == null) firstCalmBig = g;
                    assertTrue(t + s.duration() < W0 - QuakeSchedule.CLEAR_BEFORE, "a big quake ends " + (W0 - t - s.duration()) + " ticks before the build-up");
                }
            }
            // the window's quakes: the build-up's seven, then the nonstop one, and nothing else
            assertEquals(stop + 1, runUp.size(), "cycle " + n + ": " + runUp);
            for (int k = 0; k < stop; k++) {
                Got g = runUp.get(k);
                QuakeSchedule.Start s = g.start();
                assertEquals(QuakeSchedule.BIG, s.kind());
                assertEquals(base + W0 + QuakeSchedule.runUpStart(k, W), g.at(), "quake " + k);
                assertTrue(s.duration() <= QuakeSchedule.runUpLength(k, W) && s.duration() >= Math.min(150, QuakeSchedule.runUpLength(k, W)),
                        "quake " + k + " lasts " + s.duration());
                assertTrue(s.strength() >= 0.5F && s.strength() <= 1F);
            }
            assertTrue(runUp.get(0).start().strength() <= 0.6F, "the build-up starts at about half strength");
            assertTrue(runUp.get(stop - 1).start().strength() >= 0.9F, "and ends near full");
            Got rise = runUp.get(stop);
            assertEquals(QuakeSchedule.RISE, rise.start().kind());
            assertEquals(base + W0 + QuakeSchedule.runUpStart(stop, W), rise.at());
            assertEquals(base + F0, rise.end(), "the nonstop quake runs to the end of the rise");
            assertEquals(QuakeSchedule.RISE_STRENGTH, rise.start().strength());
            // a big quake that fell due in the window comes 200 to 600 ticks into the next calm
            if (n > 0) {
                assertNotNull(firstCalmBig);
                long t = firstCalmBig.at() - base;
                assertTrue(t >= QuakeSchedule.QUIET_AFTER && t <= QuakeSchedule.QUIET_AFTER + QuakeSchedule.QUIET_SPREAD, "the calm's first big quake at " + t);
            }
        }
        assertTrue(calmBigs >= 20 * 2 && tremors > 20 * 10, calmBigs + " big quakes and " + tremors + " tremors in the calms");
    }

    @Test
    void aRiseBegunWithNobodyThereShakesWhenSomeoneComes() {
        QuakeSchedule q = new QuakeSchedule(12);
        long base = 10L * CYCLE.length();
        for (int t = R0; t < R0 + 1000; t++) assertNull(q.tick(base + t, PICK, lava(CYCLE, t), false, false, false));
        QuakeSchedule.Start s = q.tick(base + R0 + 1000, PICK, lava(CYCLE, R0 + 1000), false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.RISE, s.kind());
        assertEquals(F0 - R0 - 1000, s.duration(), "to the end of the rise");
        // nothing more while it runs
        for (int t = R0 + 1001; t < F0 - 500; t++) assertNull(q.tick(base + t, PICK, lava(CYCLE, t), false, true, true));
        // ended early (a command) with the rise still on: it starts again for the rest
        s = q.tick(base + F0 - 500, PICK, lava(CYCLE, F0 - 500), false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.RISE, s.kind());
        assertEquals(500, s.duration());
        // with less than 3 seconds of it left, none
        assertNull(q.tick(base + F0 - 59, PICK, lava(CYCLE, F0 - 59), false, true, false));
        // held: nothing
        QuakeSchedule h = new QuakeSchedule(13);
        for (int t = R0; t < F0; t += 7) assertNull(h.tick(base + t, PICK, lava(CYCLE, t), true, true, false));
    }

    @Test
    void comingInPartWayThroughTheBuildUpSkipsItsPastQuakes() {
        // the third quake was due 10 ticks ago (a server start, or the first player in): it still comes
        QuakeSchedule q = new QuakeSchedule(14);
        QuakeSchedule.Start s = q.tick(W0 + 2010, PICK, lava(CYCLE, W0 + 2010), false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.BIG, s.kind());
        // 100 ticks ago: skipped, and the next comes at its time
        q = new QuakeSchedule(15);
        for (int t = W0 + 2100; t < W0 + 2533; t++) assertNull(q.tick(t, PICK, lava(CYCLE, t), false, true, false), "at " + (t - W0));
        s = q.tick(W0 + 2533, PICK, lava(CYCLE, W0 + 2533), false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.BIG, s.kind());
        assertTrue(s.duration() <= QuakeSchedule.runUpLength(3, W));
        // the clock set back to the build-up's start (a command): its quakes play again from the first
        long now = W0 + 3000;
        s = q.tick(now, PICK, new QuakeSchedule.Lava(LavaCycle.Phase.WARNING, 0, W, W, F0 - R0, CYCLE.length() - W0), false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.BIG, s.kind());
    }

    @Test
    void shortOrEmptyBuildUpsShakeNonstop() {
        // no build-up: the nonstop quake starts with the rise
        LavaCycle none = new LavaCycle(new int[]{1000, 0, 600, 100, 50}, 127);
        QuakeSchedule q = new QuakeSchedule(16);
        for (int t = 0; t < 1000; t++) assertNull(q.tick(t, PICK, lava(none, t), false, true, false), "at " + t);
        QuakeSchedule.Start s = q.tick(1000, PICK, lava(none, 1000), false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.RISE, s.kind());
        assertEquals(600, s.duration());
        // a 5-second build-up: nonstop from its start to the end of the rise
        LavaCycle brief = new LavaCycle(new int[]{1000, 100, 600, 100, 50}, 127);
        q = new QuakeSchedule(17);
        for (int t = 0; t < 1000; t++) assertNull(q.tick(t, PICK, lava(brief, t), false, true, false));
        s = q.tick(1000, PICK, lava(brief, 1000), false, true, false);
        assertNotNull(s);
        assertEquals(QuakeSchedule.RISE, s.kind());
        assertEquals(700, s.duration());
    }

    @Test
    void theCalmsQuakesWaitForTheWindowToPass() {
        // well before the build-up: clear; within the reach: until the next calm
        assertEquals(0, QuakeSchedule.clearOf(lava(CYCLE, W0 - 1401), 1400));
        assertEquals(CYCLE.length() - (W0 - 1400), QuakeSchedule.clearOf(lava(CYCLE, W0 - 1400), 1400));
        for (LavaCycle.Phase p : new LavaCycle.Phase[]{LavaCycle.Phase.WARNING, LavaCycle.Phase.RISE, LavaCycle.Phase.FULL, LavaCycle.Phase.DRAIN}) {
            int t = CYCLE.start(p) + 5;
            assertEquals(CYCLE.length() - t, QuakeSchedule.clearOf(lava(CYCLE, t), 0), p.id());
        }
        assertEquals(1, QuakeSchedule.clearOf(lava(CYCLE, CYCLE.length() - 1), 0), "the fall's last tick");
    }

    @Test
    void theNonstopQuakeSurgesEveryFiveToTenSeconds() {
        int duration = F0 - W0 - QuakeSchedule.runUpStart(7, W);
        assertEquals(3811, duration);
        int min = Integer.MAX_VALUE, max = 0;
        for (int seed = -500; seed < 500; seed++) {
            int[] s = QuakeSchedule.surges(seed * 7919, duration);
            assertEquals(0, s[0], "the first surge comes at its start");
            for (int i = 1; i < s.length; i++) {
                int gap = s[i] - s[i - 1];
                assertTrue(gap >= 100 && gap <= 200, "a gap of " + gap);
                min = Math.min(min, gap);
                max = Math.max(max, gap);
            }
            assertTrue(s[s.length - 1] < duration && duration - s[s.length - 1] <= 200, "they go on to its end");
            assertArrayEquals(s, QuakeSchedule.surges(seed * 7919, duration), "the server and the client draw the same");
        }
        assertTrue(min < 105 && max > 195, "the gaps fill the range: " + min + " to " + max);
        assertFalse(java.util.Arrays.equals(QuakeSchedule.surges(1, duration), QuakeSchedule.surges(2, duration)));
        assertEquals(0, QuakeSchedule.surges(1, 0).length);
        assertArrayEquals(new int[]{0}, QuakeSchedule.surges(1, 1));
    }

    @Test
    void theSameSeedGivesTheSameQuakes() {
        List<Got> a = run(new QuakeSchedule(42), PICK, QuakeSchedule.BIG, 50, Long.MAX_VALUE);
        List<Got> b = run(new QuakeSchedule(42), PICK, QuakeSchedule.BIG, 50, Long.MAX_VALUE);
        List<Got> c = run(new QuakeSchedule(43), PICK, QuakeSchedule.BIG, 50, Long.MAX_VALUE);
        assertEquals(a, b);
        assertNotEquals(a, c);
    }

    @Test
    void aBigQuakeHeldAndReleasedKeepsItsRest() {
        // a big quake held by command (for a picture) runs on past the end the schedule drew it to. At the release Quakes
        // tells the schedule its moved start (bigStarted again), so the tremor and the big quake that fell due while it
        // was held do not start at the release, which would cut the rest of it short
        QuakeSchedule q = new QuakeSchedule(10);
        long now = 0;
        QuakeSchedule.Start big = null;
        while (big == null) {
            QuakeSchedule.Start s = q.tick(now, PICK, null, false, true, false);
            if (s != null && s.kind() == QuakeSchedule.BIG) big = s;
            else now++;
        }
        long held = 40, release = now + held + 20_000;
        for (long t = now + 1; t < release; t++) assertNull(q.tick(t, PICK, null, true, true, false));
        assertTrue(q.nextTremor() < release && q.nextBig() < release, "both fell due while it was held");
        long start = release - held;
        q.bigStarted(start, big.duration(), PICK);
        long end = start + big.duration();
        for (long t = release; t < end + QuakeSchedule.AROUND_BIG; t++) {
            assertNull(q.tick(t, PICK, null, false, true, false), "at " + t + ": the released big quake runs to " + end);
        }
        assertTrue(q.nextBig() >= end + 3600 && q.nextBig() <= end + 8400, "the next big quake is drawn from its real end");
    }

    @Test
    void aBigQuakeFromACommandMovesTheSchedule() {
        QuakeSchedule q = new QuakeSchedule(9);
        assertNull(q.tick(0, PICK, null, false, true, false));
        q.bigStarted(100, 200, PICK);
        assertTrue(q.nextBig() >= 300 + 3600 && q.nextBig() <= 300 + 8400, "the next big quake is drawn from its end");
        assertTrue(q.nextTremor() >= 300 + QuakeSchedule.AROUND_BIG);
    }
}
