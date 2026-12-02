package com.explorationremix.creature;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Skein's front off its rock (0.33.8, SkeinStrike): coiled into a round S over its body and up off the rock, its
 * head on its aim, rearing up before it draws back; under a low roof a low coil further out, not bunched up; snapped out
 * so its jaws close on the aim when that is within reach, and only as far as its reach when not; each phase going on
 * from where the one before left its head, cut short or not; its plates along the curve each facing the way a rearing
 * snake's do, turning smoothly along it; its head lifted and turned to watch no further than its neck turns.
 */
class SkeinStrikeTest {
    // lying along a floor, its body running +z to its head; the anchor NECK back from its head
    static final double[] N = {0, 1, 0}, D = {0, 0, 1}, A = {0, 0, 0}, H0 = {0, 0, SkeinStrike.NECK};

    static double[] head(int phase, double k, double from, double[] t) {
        double[] out = new double[6];
        SkeinStrike.head(A, N, D, H0, t, phase, k, from, SkeinStrike.COIL_RISE, out);
        return out;
    }

    static double dist(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    @Test
    void itCoilsIntoAnSOverItsBodyUpOffTheRock() {
        double[] t = {0.3, 0.9, 5.2};
        double[] h = head(SkeinStrike.COIL, 1.0, 0.0, t);
        SkeinStrike.Curve c = new SkeinStrike.Curve().set(A, N, D, h, SkeinStrike.NECK);
        System.out.printf(Locale.ROOT, "[skein strike] coiled: head at %.2f %.2f %.2f, its front %.2f long%n", h[0], h[1], h[2], c.length());
        assertEquals(SkeinStrike.COIL_RISE, h[1], 1.0E-9, "its head drawn up off the rock");
        assertTrue(h[2] < H0[2], "and back over its body: " + h[2]);
        assertTrue(c.length() > 0.7 * SkeinStrike.NECK && c.length() < 1.3 * SkeinStrike.NECK,
                "a curve about as long as its front, not a short hook nor stretched: " + c.length());
        double[] o = new double[9], p = new double[9];
        boolean back = false;
        double sharpest = 0.0;
        for (int i = 0; i <= 60; i++) {
            c.sampleBack(i / 60.0, o, 0);
            assertTrue(o[1] > -1.0E-6, "never into the rock under it: " + o[1]);
            // somewhere along an S the curve runs back the way it came, up and over
            if (o[5] < -0.2) back = true;
            if (i > 0) sharpest = Math.max(sharpest, Math.acos(Math.min(1.0, o[3] * p[3] + o[4] * p[4] + o[5] * p[5])) / (c.length() / 60.0));
            System.arraycopy(o, 0, p, 0, 9);
        }
        assertTrue(back, "an S: its curve runs back on itself up off the rock");
        System.out.printf(Locale.ROOT, "[skein strike] its S's tightest bend %.2f blocks round%n", 1.0 / sharpest);
        assertTrue(1.0 / sharpest > 0.12, "its S's bends round, never a kink: " + 1.0 / sharpest);
        // leaning aside at its middle (seen from in front, its neck bows out to one side): still round, still over the rock
        c.set(A, N, D, h, SkeinStrike.NECK, SkeinStrike.LEAN);
        double most = 0.0;
        sharpest = 0.0;
        for (int i = 0; i <= 60; i++) {
            c.sampleBack(i / 60.0, o, 0);
            assertTrue(o[1] > -1.0E-6, "never into the rock under it: " + o[1]);
            most = Math.max(most, o[0]);
            if (i > 0) sharpest = Math.max(sharpest, Math.acos(Math.min(1.0, o[3] * p[3] + o[4] * p[4] + o[5] * p[5])) / (c.length() / 60.0));
            System.arraycopy(o, 0, p, 0, 9);
        }
        assertTrue(most > 0.2, "its middle out to one side: " + most);
        assertTrue(1.0 / sharpest > 0.12, "and its bends round: " + 1.0 / sharpest);
        // its head points at the aim
        double[] to = {t[0] - h[0], t[1] - h[1], t[2] - h[2]};
        double l = Math.sqrt(to[0] * to[0] + to[1] * to[1] + to[2] * to[2]);
        assertTrue((to[0] * h[3] + to[1] * h[4] + to[2] * h[5]) / l > 0.999, "its head on its aim");
    }

    @Test
    void itsJawsCloseOnAnAimInReachAndReachNoFurther() {
        double[] near = {0.4, 0.9, 3.4};
        double[] h = head(SkeinStrike.OUT, 1.0, 0.0, near);
        double[] j = new double[3];
        SkeinStrike.jaws(h, j);
        assertTrue(dist(j, near) < 1.0E-6, "its jaws close on it: " + dist(j, near));
        double[] far = {0, 0.9, 12};
        h = head(SkeinStrike.OUT, 1.0, 0.0, far);
        assertEquals(SkeinStrike.REACH, dist(h, A), 1.0E-6, "its head no further than its reach from where its front leaves the rock");
        // the snap: most of the way out early in the strike
        assertTrue(SkeinStrike.snapped(0.2) > 0.8, "it snaps out: " + SkeinStrike.snapped(0.2));
        assertEquals(1.0, SkeinStrike.snapped(SkeinStrike.SNAP), 1.0E-9);
    }

    @Test
    void eachPhaseGoesOnFromWhereTheLastLeftItsHead() {
        double[] t = {-0.5, 0.9, 4.8};
        // coiled to the strike
        assertArrayEquals(head(SkeinStrike.COIL, 1.0, 0.0, t), head(SkeinStrike.OUT, 0.0, 0.0, t), 1.0E-9);
        assertEquals(SkeinStrike.weight(SkeinStrike.COIL, 1.0, 0.0), SkeinStrike.weight(SkeinStrike.OUT, 0.0, 0.0), 1.0E-9);
        for (double cut : new double[]{0.05, 0.2, 0.6, 1.0}) {
            // a strike over, cut short or not: drawn back from where its head got to
            double from = SkeinStrike.snapped(cut);
            assertArrayEquals(head(SkeinStrike.OUT, cut, 0.0, t), head(SkeinStrike.BACK, 0.0, from, t), 1.0E-9);
            assertEquals(1.0, SkeinStrike.weight(SkeinStrike.BACK, 0.0, from), 1.0E-9);
            // a coil cut short: let down from as far as it had coiled
            double q = SkeinStrike.weight(SkeinStrike.COIL, cut, 0.0);
            assertArrayEquals(head(SkeinStrike.COIL, cut, 0.0, t), head(SkeinStrike.UNCOIL, 0.0, q, t), 1.0E-9);
            assertEquals(q, SkeinStrike.weight(SkeinStrike.UNCOIL, 0.0, q), 1.0E-9);
            // and a new coil begun while it drew back starts from there
            assertEquals(q, SkeinStrike.weight(SkeinStrike.COIL, 0.0, q), 1.0E-9);
        }
        // all the way back down: lying on the rock, none of it off it
        assertArrayEquals(new double[]{H0[0], H0[1], H0[2], D[0], D[1], D[2]}, head(SkeinStrike.BACK, 1.0, 1.0, t), 1.0E-9);
        assertEquals(0.0, SkeinStrike.weight(SkeinStrike.BACK, 1.0, 1.0), 1.0E-9);
        assertEquals(0.0, SkeinStrike.weight(SkeinStrike.UNCOIL, 1.0, 0.7), 1.0E-9);
    }

    @Test
    void itsPlatesFaceAsARearingSnakesDoTurningSmoothly() {
        for (double[] t : new double[][]{{0, 0.9, 5}, {2.5, 1.4, 3.5}, {-1.5, 0.2, 6}}) {
            for (int phase : new int[]{SkeinStrike.COIL, SkeinStrike.OUT}) {
                double[] h = head(phase, 1.0, 0.0, t);
                SkeinStrike.Curve c = new SkeinStrike.Curve().set(A, N, D, h, SkeinStrike.NECK);
                double[] o = new double[9], p = new double[9];
                c.sampleBack(1.0, o, 0);
                assertTrue(o[7] > 0.7, "at the anchor its back faces up off the rock: " + o[7]);
                for (int i = 0; i <= 60; i++) {
                    c.sampleBack(i / 60.0, o, 0);
                    double dot = o[3] * o[6] + o[4] * o[7] + o[5] * o[8];
                    double len = Math.sqrt(o[6] * o[6] + o[7] * o[7] + o[8] * o[8]);
                    assertEquals(0.0, dot, 1.0E-6, "its back square to the way it runs");
                    assertEquals(1.0, len, 1.0E-6);
                    if (i > 0) {
                        assertTrue(o[6] * p[6] + o[7] * p[7] + o[8] * p[8] > 0.9, "turning smoothly along it");
                        assertTrue(o[3] * p[3] + o[4] * p[4] + o[5] * p[5] > 0.93, "and so the way it runs: no kink in it");
                    }
                    System.arraycopy(o, 0, p, 0, 9);
                }
                if (t[0] == 0) {
                    // an aim straight ahead: the S lies in one upright plane, its plates' backs in it, its head's up
                    c.sampleBack(0.0, o, 0);
                    assertEquals(0.0, o[6], 1.0E-6, "its back never rolls aside");
                    assertTrue(o[7] > 0.5, "its head's back up: " + o[7]);
                }
            }
        }
    }

    @Test
    void itRearsUpBeforeItDrawsBackAndCoilsLowUnderALowRoof() {
        double[] t = {0.0, 0.9, 5.0}, h = new double[6];
        double[] c = head(SkeinStrike.COIL, 1.0, 0.0, t);
        // half coiled (as a coil cut short there is let down from)
        SkeinStrike.head(A, N, D, H0, t, SkeinStrike.UNCOIL, 0.0, 0.5, SkeinStrike.COIL_RISE, h);
        assertTrue(h[1] > 0.7 * c[1], "its head well up already: " + h[1]);
        assertTrue(h[2] > (H0[2] + c[2]) / 2.0, "but not yet half drawn back: " + h[2]);
        // a roof just over it: a low coil further out, its front not bunched up under the roof
        SkeinStrike.head(A, N, D, H0, t, SkeinStrike.COIL, 1.0, 0.0, SkeinStrike.COIL_LOW, h);
        SkeinStrike.Curve curve = new SkeinStrike.Curve().set(A, N, D, h, SkeinStrike.NECK);
        assertEquals(SkeinStrike.COIL_LOW, h[1], 1.0E-9);
        assertTrue(curve.length() > 0.75 * SkeinStrike.NECK, "its front not bunched up: " + curve.length());
        // drawn back after a strike close in: on out first, then down
        double from = SkeinStrike.snapped(1.0);
        double[] near = {0.0, 0.9, 1.9}, b = new double[6];
        SkeinStrike.head(A, N, D, H0, near, SkeinStrike.BACK, 0.5, from, SkeinStrike.COIL_RISE, b);
        double[] s = head(SkeinStrike.OUT, 1.0, 0.0, near);
        assertTrue(b[1] > s[1] * 0.6, "still well up half way back: " + b[1]);
    }

    @Test
    void watchingItLiftsItsHeadAndTurnsItNoFurtherThanItsNeckTurns() {
        double[] out = new double[6];
        // a player right behind it, high up
        SkeinStrike.watch(N, D, H0, new double[]{0, 6, -5}, 1.0, out);
        assertEquals(H0[1] + SkeinStrike.WATCH_RISE, out[1], 1.0E-9, "its head lifted");
        double flat = Math.sqrt(out[3] * out[3] + out[5] * out[5]);
        double yaw = Math.acos(Math.max(-1, Math.min(1, out[5] / flat))), tilt = Math.atan2(out[4], flat);
        assertTrue(yaw <= SkeinStrike.WATCH_TURN + 1.0E-6, "turned no further round than its neck lets it: " + Math.toDegrees(yaw));
        assertTrue(tilt <= SkeinStrike.WATCH_TILT + 1.0E-6, "nor up: " + Math.toDegrees(tilt));
        // one to its side: it looks straight at them
        SkeinStrike.watch(N, D, H0, new double[]{6, 0.6, 3}, 1.0, out);
        assertTrue(out[3] > 0.95, "turned to them: " + out[3]);
        assertEquals(SkeinStrike.COIL_RISE, SkeinStrike.rise(10.0), 1.0E-9);
        assertEquals(SkeinStrike.COIL_LOW, SkeinStrike.rise(0.4), 1.0E-9);
    }
}
