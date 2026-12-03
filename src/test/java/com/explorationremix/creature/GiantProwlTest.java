package com.explorationremix.creature;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The giant Skein's prowl round a quarry it cannot reach: a loop on its own rock, its near side across the way to them
 * through where it is, set off along the way it heads, longer round than its body; and its head turned to watch them,
 * held to its most.
 */
class GiantProwlTest {
    private static final double EPS = 1.0E-9;
    /** The giant's length, head to the tips of its tail fan (GiantSkeinEntity.BODY_LENGTH: 0.6 + 1.2 x 22 + 2.4). */
    private static final double BODY = 29.4;
    // on a wall facing +x, heading north (-z); its quarry below it and out in the rift
    private static final double[] C = {10, 40, 10}, N = {1, 0, 0}, H = {0, 0, -1}, Q = {16, 22, 12};

    private static double[] corner(double[] loop, int k) {
        return new double[]{loop[3 * k], loop[3 * k + 1], loop[3 * k + 2]};
    }

    private static double dist(double[] a, double[] b) {
        return Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
    }

    private static double[] sub(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    @Test
    void itsLoopLiesOnItsRockAcrossTheWayToItsQuarry() {
        double[] loop = new double[12];
        assertTrue(GiantProwl.loop(C, N, Q, H, loop));
        for (int k = 0; k < 4; k++) assertEquals(0.0, GiantProwl.dot(sub(corner(loop, k), C), N), EPS, "corner " + k + " off its rock's plane");
        // its near side runs through where it is, across the way to its quarry (down the wall from it)
        double[] near0 = corner(loop, 3), near1 = corner(loop, 0);
        for (int i = 0; i < 3; i++) assertEquals(C[i], (near0[i] + near1[i]) / 2.0, EPS);
        double[] toQuarry = GiantProwl.flat(sub(Q, C), N);
        assertEquals(0.0, GiantProwl.dot(sub(near1, near0), toQuarry), 1.0E-6, "its near side runs square to the way to its quarry");
        // its far side further back from them, by the loop's depth
        assertTrue(dist(corner(loop, 1), Q) > dist(corner(loop, 0), Q) + 3.0);
        assertTrue(dist(corner(loop, 2), Q) > dist(corner(loop, 3), Q) + 3.0);
        assertEquals(GiantProwl.LONG, dist(near0, near1), 1.0E-6);
        assertEquals(GiantProwl.DEEP, dist(corner(loop, 0), corner(loop, 1)), 1.0E-6);
    }

    @Test
    void itSetsOffTheWayItHeadsAndGoesRoundOneWay() {
        double[] loop = new double[12];
        for (double[] h : new double[][]{{0, 0, -1}, {0, 0, 1}, {0, 0.6, -0.8}, {0, -0.6, 0.8}}) {
            assertTrue(GiantProwl.loop(C, N, Q, h, loop));
            assertTrue(GiantProwl.dot(sub(corner(loop, 0), C), h) > 0.0, "it sets off ahead, not back the way it came");
            // each turn at a corner is the same way round (the loop never doubles back on itself)
            double turn0 = 0.0;
            for (int k = 0; k < 4; k++) {
                double[] a = sub(corner(loop, k), corner(loop, (k + 3) % 4)), b = sub(corner(loop, (k + 1) % 4), corner(loop, k));
                double t = GiantProwl.dot(GiantProwl.cross(a, b), N);
                assertNotEquals(0.0, t);
                if (k == 0) turn0 = t;
                else assertEquals(Math.signum(turn0), Math.signum(t));
            }
        }
    }

    @Test
    void roundItIsLongerThanItsBody() {
        // its corners rounded on its widest turn (GiantCrawl.TURN_RADIUS 2.4): each quarter turn cuts 2r - pi r / 2
        double r = 2.4, round = 2.0 * (GiantProwl.LONG + GiantProwl.DEEP) - 4.0 * (2.0 * r - Math.PI * r / 2.0);
        assertTrue(round > BODY + 4.0, "its head would come back over its own tail: " + round);
    }

    @Test
    void overItsQuarryItsLoopRunsTheWayItHeads() {
        // on a roof right over them: its near side along the way it heads
        double[] c = {0, 50, 0}, n = {0, -1, 0}, q = {0, 30, 0}, h = {1, 0, 0}, loop = new double[12];
        assertTrue(GiantProwl.loop(c, n, q, h, loop));
        assertEquals(c[0] + GiantProwl.LONG / 2.0, loop[0], EPS);
        for (int k = 0; k < 4; k++) assertEquals(50.0, loop[3 * k + 1], EPS);
        // heading straight out from its rock: no loop
        assertFalse(GiantProwl.loop(c, n, q, new double[]{0, 1, 0}, loop));
    }

    @Test
    void itsHeadTurnsToWatchItsQuarryAsFarAsItMay() {
        double[] f = {0, 0, -1}, n = {1, 0, 0}, out = new double[2];
        // straight ahead
        GiantProwl.look(f, n, new double[]{0, 0, -10}, 0.0, out);
        assertEquals(0.0, out[0], EPS);
        assertEquals(0.0, out[1], EPS);
        // 30 degrees to its right (its right on a wall facing +x, heading north, is down): turned all the way
        double a = Math.toRadians(30.0);
        GiantProwl.look(f, n, new double[]{0, -Math.sin(a) * 10, -Math.cos(a) * 10}, 0.0, out);
        assertEquals(a, out[0], 1.0E-9);
        // straight to its left, or behind it: held to its most
        GiantProwl.look(f, n, new double[]{0, 10, 0}, 0.0, out);
        assertEquals(-GiantProwl.TURN, out[0], EPS);
        GiantProwl.look(f, n, new double[]{0, -1, 10}, 0.0, out);
        assertEquals(GiantProwl.TURN, out[0], EPS);
        // out from its rock and ahead: it tilts its head up, no more than its most; into its rock, it dips only a little
        GiantProwl.look(f, n, new double[]{5, 0, -5}, 0.0, out);
        assertEquals(GiantProwl.TILT, out[1], EPS);
        GiantProwl.look(f, n, new double[]{-5, 0, -5}, 0.0, out);
        assertEquals(-GiantProwl.DIP, out[1], EPS);
        // behind it on its left, looking back over its right shoulder already: it keeps to that shoulder
        GiantProwl.look(f, n, new double[]{0, 1, 10}, GiantProwl.TURN, out);
        assertEquals(GiantProwl.TURN, out[0], EPS);
        GiantProwl.look(f, n, new double[]{0, 1, 10}, 0.0, out);
        assertEquals(-GiantProwl.TURN, out[0], EPS);
        // come round ahead of it on its left, it turns to them there
        GiantProwl.look(f, n, new double[]{0, 3, -10}, GiantProwl.TURN, out);
        assertEquals(Math.atan2(-3, 10), out[0], EPS);
    }

    @Test
    void itsHeadPointsWhereItLooks() {
        double[] f = {0, 0, -1}, n = {1, 0, 0}, out = new double[2], g = new double[3];
        GiantProwl.turned(f, n, 0.0, 0.0, g);
        assertArrayEquals(f, g, EPS);
        // within its most, turned as it looks it points straight at what it watches
        double[] d = {1.5, -3.0, -6.0};
        GiantProwl.look(f, n, d, 0.0, out);
        GiantProwl.turned(f, n, out[0], out[1], g);
        double l = GiantProwl.len(d);
        for (int i = 0; i < 3; i++) assertEquals(d[i] / l, g[i], 1.0E-9);
        assertEquals(1.0, GiantProwl.len(g), 1.0E-9);
    }
}
