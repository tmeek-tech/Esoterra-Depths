package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

/** One contour for the water, its submerged shelf and the bank. Coordinates are relative to the pool.
 * A smooth bend in its axis and two irregular bays keep even a small pool from being an ellipse. */
record BasinShape(double radius, double width, double azimuth, double phase, Perlin shore, int x, int z) {
    static final int REACH = 15;

    /** Signed distance, in approximate blocks from the shoreline. */
    double distance(int dx, int dz) {
        double u = dx * Math.cos(azimuth) + dz * Math.sin(azimuth);
        double v = (dz * Math.cos(azimuth) - dx * Math.sin(azimuth)) / width;
        v += 0.16 * radius * Math.sin(3.5 * u / radius + phase);
        double a = Math.atan2(v, u);
        double bay = 0.14 * Math.cos(3 * a + phase) + 0.075 * Math.sin(5 * a - phase);
        double cut = 1.35 * shore.noise2((x + dx) / 4.0, (z + dz) / 4.0);
        return Math.max(Math.hypot(u, v) - radius * (1 + bay) + cut, Math.max(Math.abs(dx), Math.abs(dz)) - (REACH - 2));
    }

    int depth(double distance, int max) {
        return Math.min(max, 1 + (int) Math.floor(Math.max(0, -distance) * 0.73));
    }
}
