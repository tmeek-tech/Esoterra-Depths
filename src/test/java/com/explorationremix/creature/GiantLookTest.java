package com.explorationremix.creature;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The giant Skein's head turned to watch a quarry as it passes them: held to its most, kept to the shoulder it looks
 * over while they are behind it, and pointing at them when turned as it looks.
 */
class GiantLookTest {
    private static final double EPS = 1.0E-9;

    @Test
    void itsHeadTurnsToWatchItsQuarryAsFarAsItMay() {
        double[] f = {0, 0, -1}, n = {1, 0, 0}, out = new double[2];
        // straight ahead
        GiantLook.look(f, n, new double[]{0, 0, -10}, 0.0, out);
        assertEquals(0.0, out[0], EPS);
        assertEquals(0.0, out[1], EPS);
        // 30 degrees to its right (its right on a wall facing +x, heading north, is down): turned all the way
        double a = Math.toRadians(30.0);
        GiantLook.look(f, n, new double[]{0, -Math.sin(a) * 10, -Math.cos(a) * 10}, 0.0, out);
        assertEquals(a, out[0], 1.0E-9);
        // straight to its left, or behind it: held to its most
        GiantLook.look(f, n, new double[]{0, 10, 0}, 0.0, out);
        assertEquals(-GiantLook.TURN, out[0], EPS);
        GiantLook.look(f, n, new double[]{0, -1, 10}, 0.0, out);
        assertEquals(GiantLook.TURN, out[0], EPS);
        // out from its rock and ahead: it tilts its head up, no more than its most; into its rock, it dips only a little
        GiantLook.look(f, n, new double[]{5, 0, -5}, 0.0, out);
        assertEquals(GiantLook.TILT, out[1], EPS);
        GiantLook.look(f, n, new double[]{-5, 0, -5}, 0.0, out);
        assertEquals(-GiantLook.DIP, out[1], EPS);
        // behind it on its left, looking back over its right shoulder already: it keeps to that shoulder
        GiantLook.look(f, n, new double[]{0, 1, 10}, GiantLook.TURN, out);
        assertEquals(GiantLook.TURN, out[0], EPS);
        GiantLook.look(f, n, new double[]{0, 1, 10}, 0.0, out);
        assertEquals(-GiantLook.TURN, out[0], EPS);
        // come round ahead of it on its left, it turns to them there
        GiantLook.look(f, n, new double[]{0, 3, -10}, GiantLook.TURN, out);
        assertEquals(Math.atan2(-3, 10), out[0], EPS);
    }

    @Test
    void itsHeadPointsWhereItLooks() {
        double[] f = {0, 0, -1}, n = {1, 0, 0}, out = new double[2], g = new double[3];
        GiantLook.turned(f, n, 0.0, 0.0, g);
        assertArrayEquals(f, g, EPS);
        // within its most, turned as it looks it points straight at what it watches
        double[] d = {1.5, -3.0, -6.0};
        GiantLook.look(f, n, d, 0.0, out);
        GiantLook.turned(f, n, out[0], out[1], g);
        double l = GiantLook.len(d);
        for (int i = 0; i < 3; i++) assertEquals(d[i] / l, g[i], 1.0E-9);
        assertEquals(1.0, GiantLook.len(g), 1.0E-9);
    }
}
