package com.explorationremix.client;

import com.explorationremix.client.UpperCaveSounds.Hush;
import com.explorationremix.client.UpperCaveSounds.Hush.Change;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Upper Caves' crickets (0.20.9): the chorus plays only well underground and is softer in a tight tunnel than in a
 * big cave; a cricket near you goes quiet the moment you come within a few blocks (Taran's card pick: "Yes, it goes
 * quiet"), stays quiet while you linger near it, and sings again once you have kept away for a few seconds. Leaving a
 * cricket cave (0.37.0, Taran: "Make cricket noises quieter before they cut out completely when you leave lush caves"),
 * the crickets fade as you walk off, over a few seconds' walk rather than two seconds at the cave's edge.
 */
class UpperCaveSoundsTest {
    /** A player walking, in blocks a tick (4.3 blocks a second). */
    private static final double WALK = 0.215;

    @Test
    void theChorusPlaysOnlyWellUnderground() {
        assertEquals(0, UpperCaveSounds.underground(15, 0), "on the surface");
        assertEquals(0, UpperCaveSounds.underground(15, 30), "under a skylight");
        assertEquals(0, UpperCaveSounds.underground(0, 4), "a few blocks under the ground");
        assertEquals(0, UpperCaveSounds.underground(9, 20), "in a cave's mouth, the daylight reaching in");
        assertEquals(1, UpperCaveSounds.underground(0, 40), 1e-6, "deep in a cave");
        assertEquals(1, UpperCaveSounds.underground(2, 14), 1e-6, "past the mouth, ground well over it");
        // between the two it fades, a little more with each block of ground and each step out of the light
        float last = 0;
        for (int depth = 6; depth <= 14; depth++) {
            float u = UpperCaveSounds.underground(0, depth);
            assertTrue(u >= last, "deeper is never quieter: " + depth);
            last = u;
        }
        last = 0;
        for (int sky = 7; sky >= 2; sky--) {
            float u = UpperCaveSounds.underground(sky, 30);
            assertTrue(u >= last, "darker is never quieter: " + sky);
            last = u;
        }
    }

    @Test
    void theChorusIsSofterInATightTunnel() {
        float tunnel = UpperCaveSounds.roomGain(0.08F), hall = UpperCaveSounds.roomGain(0.7F);
        assertEquals(1, hall, 1e-6, "full in a big cave");
        assertTrue(tunnel > 0.5F && tunnel < 0.6F, "about half in a tight tunnel: " + tunnel);
    }

    @Test
    void aCricketSingsOnWhileYouKeepYourDistance() {
        Hush h = new Hush();
        for (int t = 0; t < 600; t++) {
            assertEquals(Change.NONE, h.tick(7 + 6 * Math.abs(Math.sin(t * 0.05))), "tick " + t);
            assertFalse(h.quiet());
        }
    }

    @Test
    void itGoesQuietTheMomentYouComeClose() {
        Hush h = new Hush();
        int fell = -1;
        double d = 16;
        for (int t = 0; d > 2; t++, d -= WALK) {
            Change c = h.tick(d);
            if (c == Change.FELL_QUIET) {
                assertEquals(-1, fell, "it falls quiet once");
                fell = t;
                assertTrue(d < 6.5 && d > 6.5 - WALK - 1e-9, "on the first step within a few blocks: " + d);
            } else {
                assertEquals(Change.NONE, c);
            }
            assertEquals(d < 6.5, h.quiet(), "at " + d);
        }
        assertTrue(fell >= 0, "it never fell quiet");
    }

    @Test
    void itStaysQuietWhileYouLingerNearIt() {
        Hush h = new Hush();
        assertEquals(Change.FELL_QUIET, h.tick(5));
        // standing about, a step this way and that, just past where it fell quiet: for half a minute it keeps still
        for (int t = 0; t < 600; t++) {
            assertEquals(Change.NONE, h.tick(8 + 1.8 * Math.sin(t * 0.1)), "tick " + t);
            assertTrue(h.quiet());
        }
    }

    @Test
    void itSingsAgainOnceYouHaveKeptAwayAFewSeconds() {
        Hush h = new Hush();
        assertEquals(Change.FELL_QUIET, h.tick(4));
        // walking off: past 10 blocks it counts three seconds, then may sing
        double d = 4;
        int t = 0, past = -1;
        Change c;
        do {
            d = Math.min(14, d + WALK);
            c = h.tick(d);
            if (d > 10 && past < 0) past = t;
            t++;
        } while (c == Change.NONE && t < 1000);
        assertEquals(Change.MAY_SING, c);
        int waited = t - past;
        assertTrue(waited > Hush.AWAY_TICKS && waited <= Hush.AWAY_TICKS + 2, "about three seconds after passing 10 blocks: " + waited);
        assertFalse(h.quiet());
    }

    @Test
    void comingBackResetsItsWait() {
        Hush h = new Hush();
        h.tick(4);
        for (int t = 0; t < Hush.AWAY_TICKS - 5; t++) assertEquals(Change.NONE, h.tick(12));
        // a step back within 10 blocks, though still out of its reach: the wait starts again
        assertEquals(Change.NONE, h.tick(9.5));
        for (int t = 0; t < Hush.AWAY_TICKS; t++) assertEquals(Change.NONE, h.tick(12), "tick " + t);
        assertEquals(Change.MAY_SING, h.tick(12));
        // and once it sings, coming close again quiets it again
        assertEquals(Change.FELL_QUIET, h.tick(6));
    }

    // ============================================================================================== leaving a cricket cave

    /**
     * The chorus's volume a tick at a time for a player walking {@code inside} ticks through a cricket cave up to its edge
     * at x = 0, then along a path out of it.
     */
    private static float[] walk(int inside, double[] outPath) {
        UpperCaveSounds.Trail trail = new UpperCaveSounds.Trail();
        float level = 0;
        float[] out = new float[outPath.length];
        for (int t = 0; t < inside; t++) level = UpperCaveSounds.follow(level, trail.tick((t - inside) * WALK, 40, 0, 1));
        for (int t = 0; t < outPath.length; t++) {
            // past the cave's edge at x = 0 the crickets are nothing where the player stands alone
            double x = outPath[t];
            level = UpperCaveSounds.follow(level, trail.tick(x, 40, 0, x <= 0 ? 1 : 0));
            out[t] = level;
        }
        return out;
    }

    private static double[] walkingOff(int ticks, double speed) {
        double[] p = new double[ticks];
        for (int t = 0; t < ticks; t++) p[t] = (t + 1) * speed;
        return p;
    }

    private static int firstBelow(float[] levels, double v) {
        for (int t = 0; t < levels.length; t++) if (levels[t] < v) return t;
        return -1;
    }

    private static double db(double v) { return 20 * Math.log10(v); }

    @Test
    void theCricketsCarrySofterWithEveryBlock() {
        assertEquals(1, UpperCaveSounds.carry(0), 1e-6, "full where they were heard at their loudest");
        float last = 1;
        for (double d = 0.5; d < UpperCaveSounds.CARRY; d += 0.5) {
            float c = UpperCaveSounds.carry(d);
            assertTrue(c < last && c > 0, "softer with every step: " + d);
            last = c;
        }
        assertEquals(0, UpperCaveSounds.carry(UpperCaveSounds.CARRY));
        assertEquals(0, UpperCaveSounds.carry(500));
        assertEquals(0, UpperCaveSounds.carry(Double.NaN));
        // about 10 dB down 10 blocks out, and gone to the ear (30 dB down) about 20 blocks out
        assertEquals(-10.6, db(UpperCaveSounds.carry(10)), 1);
        assertEquals(-28.6, db(UpperCaveSounds.carry(20)), 1.5);
    }

    /** 0.38.8: into a cold cave they carry less far, so the ice caves by a cricket cave are still. */
    @Test
    void intoAColdCaveTheyCarryLessFar() {
        assertEquals(1, UpperCaveSounds.carry(0, UpperCaveSounds.COLD_CARRY), 1e-6);
        float last = 1;
        for (double d = 0.5; d < UpperCaveSounds.COLD_CARRY; d += 0.5) {
            float c = UpperCaveSounds.carry(d, UpperCaveSounds.COLD_CARRY);
            assertTrue(c < last && c > 0 && c < UpperCaveSounds.carry(d), "softer with every step, and sooner than elsewhere: " + d);
            last = c;
        }
        assertEquals(0, UpperCaveSounds.carry(UpperCaveSounds.COLD_CARRY, UpperCaveSounds.COLD_CARRY));
        // about 10 dB down 4 blocks in, and gone to the ear (30 dB down) about 8 in
        assertEquals(-10.6, db(UpperCaveSounds.carry(4, UpperCaveSounds.COLD_CARRY)), 1);
        assertEquals(-28.6, db(UpperCaveSounds.carry(8, UpperCaveSounds.COLD_CARRY)), 1.5);
        // the trail carries as far as it is told, from the same loudest spot
        UpperCaveSounds.Trail trail = new UpperCaveSounds.Trail();
        trail.tick(0, 40, 0, 1);
        assertEquals(UpperCaveSounds.carry(6, UpperCaveSounds.COLD_CARRY), trail.tick(6, 40, 0, 0, UpperCaveSounds.COLD_CARRY), 1e-6);
        assertEquals(UpperCaveSounds.carry(6), trail.tick(6, 40, 0, 0), 1e-6);
        assertEquals(0, trail.tick(13, 40, 0, 0, UpperCaveSounds.COLD_CARRY));
    }

    @Test
    void walkingOutOfACaveTheyFadeOverAFewSeconds() {
        float[] levels = walk(200, walkingOff(400, WALK));
        // before, the chorus was half gone a second past the edge and gone in two; the crickets close by stopped at once
        int down10 = firstBelow(levels, 0.316), down20 = firstBelow(levels, 0.1), down30 = firstBelow(levels, 0.0316), gone = firstBelow(levels, 0.001);
        assertTrue(down10 >= 40 && down10 <= 60, "10 dB down two or three seconds out: " + down10);
        assertTrue(down20 >= 65 && down20 <= 85, "20 dB down after three or four: " + down20);
        assertTrue(down30 >= 85 && down30 <= 105, "30 dB down after four or five: " + down30);
        assertTrue(gone > down30 && gone * WALK <= UpperCaveSounds.CARRY + 1, "then gone, by the time the trail runs out: " + gone);
        // evenly: never more than a dB and a half a tick while it can still be heard
        for (int t = 1; t < levels.length && levels[t] > 0.0316; t++)
            assertTrue(db(levels[t] / levels[t - 1]) > -1.5, "a drop at tick " + t + ": " + levels[t - 1] + " -> " + levels[t]);
    }

    @Test
    void runningOutTheyStillFadeEvenly() {
        // a sprint, then flying in creative: the chorus falls as fast as it may and no faster
        for (double speed : new double[]{0.28, 0.55, 2.0}) {
            float[] levels = walk(200, walkingOff(400, speed));
            int gone = firstBelow(levels, 0.001);
            assertTrue(gone >= 35, "not cut short at " + speed + " blocks a tick: " + gone);
            for (int t = 1; t < levels.length && levels[t] > 0.0316; t++)
                assertTrue(db(levels[t] / levels[t - 1]) > -1.5, "a drop at tick " + t + " at " + speed + " blocks a tick");
        }
    }

    @Test
    void standingJustOutsideTheyPlayOn() {
        double[] path = new double[600];
        for (int t = 0; t < path.length; t++) path[t] = Math.min(2, (t + 1) * WALK);
        float[] levels = walk(200, path);
        for (int t = 0; t < levels.length; t++)
            assertTrue(levels[t] >= UpperCaveSounds.carry(2 + WALK) - 1e-6, "two blocks out, nearly as loud as inside: tick " + t + " " + levels[t]);
        // and along the cave's ragged edge, in and out of it, they hardly change
        for (int t = 0; t < path.length; t++) path[t] = (t / 7 % 2 == 0) ? 0.3 : -0.3;
        levels = walk(200, path);
        for (float l : levels) assertTrue(l > 0.9F, "along the edge: " + l);
    }

    @Test
    void aStepBackInBringsThemUpAgain() {
        // ten blocks out, then back in
        double[] path = new double[200];
        for (int t = 0; t < path.length; t++) path[t] = t < 47 ? (t + 1) * WALK : Math.max(-3, 10 - (t - 46) * WALK);
        float[] levels = walk(200, path);
        assertTrue(levels[46] < 0.35F && levels[46] > 0.25F, "about 10 dB down ten blocks out: " + levels[46]);
        int back = -1;
        for (int t = 47; t < path.length; t++) if (path[t] <= 0) { back = t; break; }
        assertTrue(back > 0);
        for (int t = 47; t < back; t++) assertTrue(levels[t] >= levels[t - 1] - 1e-6, "louder coming back: tick " + t);
        assertEquals(1, levels[Math.min(path.length - 1, back + 20)], 1e-6, "full again within a second of stepping back in");
    }

    @Test
    void cutShortTheyFallAwayEvenlyInAboutTwoSeconds() {
        // a dive, a teleport: from full, nothing at once
        float level = 1;
        int t = 0;
        while (level > 0 && t < 200) {
            float next = UpperCaveSounds.follow(level, 0);
            if (level > 0.1F) assertTrue(db(next / level) > -1.0, "even, no more than a dB a tick: " + level + " -> " + next);
            level = next;
            t++;
        }
        assertTrue(t >= 38 && t <= 50, "gone in about two seconds: " + t);
        // and they come in over two seconds, as the biomes' loops do
        level = 0;
        for (t = 0; level < 1; t++) level = UpperCaveSounds.follow(level, 1);
        assertTrue(t == 40 || t == 41, "in over two seconds: " + t);
    }

    @Test
    void theTrailKeepsToTheLoudestSpot() {
        UpperCaveSounds.Trail trail = new UpperCaveSounds.Trail();
        assertEquals(0, trail.tick(0, 40, 0, 0), "nothing before a cricket cave is ever heard");
        assertEquals(1, trail.tick(0, 40, 0, 1), 1e-6);
        // half as loud a spot (one of the pack's caves near its mouth) a block on: what carries from the full spot wins
        assertEquals(UpperCaveSounds.carry(1), trail.tick(1, 40, 0, 0.5F), 1e-6);
        // a cave wherever it is loud enough becomes the spot that carries
        assertEquals(0.5F, trail.tick(25, 40, 0, 0.5F), 1e-6);
        assertEquals(0.5F * UpperCaveSounds.carry(5), trail.tick(30, 40, 0, 0), 1e-6);
        // far off, nothing carries; and cleared (a new world, another dimension), nothing is left to
        assertEquals(0, trail.tick(100, 40, 0, 0));
        trail.tick(0, 40, 0, 1);
        trail.clear();
        assertEquals(0, trail.tick(1, 40, 0, 0));
    }
}
