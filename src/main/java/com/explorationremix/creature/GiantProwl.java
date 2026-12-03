package com.explorationremix.creature;

/**
 * The giant Skein's prowl (0.34.5, Taran's ask of 2 Dec 2026: it is never still where it cannot reach you, nor get up
 * onto the roof over you), as plain numbers that the server and the client work out alike: the loop it goes slowly round
 * on the rock nearest its quarry, and how its head turns and lifts to watch them as it goes.
 *
 * <p>The loop: its near side runs across the way to its quarry, through where it came nearest them, its far side
 * {@link #DEEP} further back from them, each {@link #LONG} long. It goes round it always the same way, setting off
 * along its near side the way it was heading (no turning back where it starts), and so it paces to and fro in front of
 * them without ever coming back along its own body: round, the loop is about 52 blocks, so its thirty blocks fill only
 * a little over half of it and its head never comes near its tail (a loop it filled would curl it up in a tight ring
 * under them, as the first one, 14 by 6, did in the test rig; pacing on one line would bring its head back over its own
 * plates at every turn).
 *
 * <p>Positions are in blocks; vectors are three doubles. No game classes, so it can be tested on its own.
 */
public final class GiantProwl {
    private GiantProwl() {}

    /** The loop's near and far sides are this long, and this far apart (blocks). */
    public static final double LONG = 20.0, DEEP = 8.0;
    /**
     * Watching its quarry as it goes, its head turns to them no more than this either way from the way it crawls (Taran's
     * card: up to about 50 degrees), tilts up off its rock to them no more than this, and dips towards its rock no more
     * than this (radians).
     */
    public static final double TURN = Math.toRadians(50.0), TILT = Math.toRadians(25.0), DIP = Math.toRadians(8.0);

    /**
     * The loop's corners, in the order it goes round them, into {@code out} (four points, twelve numbers): from {@code c}
     * (where it is, the middle of its near side), on rock whose way out is {@code n}, its quarry at {@code q}, heading
     * {@code h}. With its quarry straight out from the rock from it, its near side runs the way it heads. False (out
     * untouched) when that way is not along the rock either.
     */
    public static boolean loop(double[] c, double[] n, double[] q, double[] h, double[] out) {
        double[] u = GiantStrike.unit(n, new double[]{0, 1, 0});
        double[] to = flat(new double[]{q[0] - c[0], q[1] - c[1], q[2] - c[2]}, u);
        double[] ahead = flat(h, u);
        double[] across, back;
        if (len(to) > 0.5) {
            // its near side across the way to them, setting off the way it heads; its far side back from them
            back = GiantStrike.unit(new double[]{-to[0], -to[1], -to[2]}, to);
            across = GiantStrike.unit(cross(to, u), to);
            if (dot(across, ahead) < 0.0) across = new double[]{-across[0], -across[1], -across[2]};
        } else {
            // they are straight out from its rock (it is on the roof right over them): along the way it heads
            if (len(ahead) < 1.0E-3) return false;
            across = GiantStrike.unit(ahead, ahead);
            back = GiantStrike.unit(cross(u, across), across);
        }
        double half = LONG / 2.0;
        for (int k = 0; k < 4; k++) {
            // ahead along its near side, back from them, back along its far side, and in again to its near side
            double a = k == 0 || k == 1 ? half : -half, b = k == 1 || k == 2 ? DEEP : 0.0;
            for (int i = 0; i < 3; i++) out[3 * k + i] = c[i] + across[i] * a + back[i] * b;
        }
        return true;
    }

    /**
     * How its head turns to look at a point {@code d} away from it (out[0]: radians to its right, out[1]: radians up off
     * its rock), its head pointing along {@code f} on rock whose way out is {@code n}: each held to its most. Turned
     * {@code was} to its right now: with them behind it, further round than it can turn, it keeps looking back over the
     * shoulder it already looks over (its head does not flick from one side to the other as they pass behind it).
     */
    public static void look(double[] f, double[] n, double[] d, double was, double[] out) {
        double[] u = GiantStrike.unit(n, new double[]{0, 1, 0});
        double[] ahead = GiantStrike.unit(flat(f, u), new double[]{1, 0, 0});
        double[] right = cross(ahead, u);
        double x = dot(d, right), y = dot(d, u), z = dot(d, ahead);
        if (x * x + y * y + z * z < 1.0E-6) {
            out[0] = 0.0;
            out[1] = 0.0;
            return;
        }
        double yaw = Math.atan2(x, z);
        if (Math.abs(yaw) > TURN && was * yaw < 0.0) yaw = -yaw;
        out[0] = Math.max(-TURN, Math.min(TURN, yaw));
        out[1] = Math.max(-DIP, Math.min(TILT, Math.atan2(y, Math.sqrt(x * x + z * z))));
    }

    /**
     * The way its head points, turned {@code yaw} to its right and {@code tilt} up off its rock from {@code f} (along rock
     * whose way out is {@code n}), into out.
     */
    public static void turned(double[] f, double[] n, double yaw, double tilt, double[] out) {
        double[] u = GiantStrike.unit(n, new double[]{0, 1, 0});
        double[] ahead = GiantStrike.unit(flat(f, u), new double[]{1, 0, 0});
        double[] right = cross(ahead, u);
        double cy = Math.cos(yaw), sy = Math.sin(yaw), ct = Math.cos(tilt), st = Math.sin(tilt);
        for (int i = 0; i < 3; i++) out[i] = ct * (cy * ahead[i] + sy * right[i]) + st * u[i];
    }

    /** {@code v} with its part along {@code u} (a unit vector) taken out: the part of it along the rock. */
    static double[] flat(double[] v, double[] u) {
        double a = dot(v, u);
        return new double[]{v[0] - u[0] * a, v[1] - u[1] * a, v[2] - u[2] * a};
    }

    static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    static double len(double[] v) { return Math.sqrt(dot(v, v)); }

    static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}
