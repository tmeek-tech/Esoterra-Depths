package com.explorationremix.creature;

/**
 * How the giant Skein's head turns and lifts to watch a quarry (0.35.3, for its prowl; since 0.38.5, Taran's ask of
 * 4 Dec 2026, as it passes a quarry it cannot reach on its rounds), as plain numbers that the server and the client work
 * out alike: how far its head turns to them either way from the way it crawls, and lifts off its rock, and the way its
 * head then points.
 *
 * <p>Vectors are three doubles. No game classes, so it can be tested on its own.
 */
public final class GiantLook {
    private GiantLook() {}

    /**
     * Watching its quarry as it goes, its head turns to them no more than this either way from the way it crawls (Taran's
     * card: up to about 50 degrees), tilts up off its rock to them no more than this, and dips towards its rock no more
     * than this (radians).
     */
    public static final double TURN = Math.toRadians(50.0), TILT = Math.toRadians(25.0), DIP = Math.toRadians(8.0);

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
