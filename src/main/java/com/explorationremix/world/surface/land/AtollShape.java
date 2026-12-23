package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

/**
 * An atoll (biome overhaul, Phase 6, 0.45.1): a ring of coral built up from a warm sea's bed to the surface, islets of sand
 * thrown up on it in a broken string, two or three passes through it, and inside it a shallow lagoon with heads of coral
 * standing on its white floor. Outside, grooves with sand in them run down the reef between its spurs, and it drops away
 * steeply into deep water.
 *
 * <p>Pure functions of the site and a column. Heights are blocks over the sea's level, as {@link RiverShape}'s.
 */
final class AtollShape {
    /** Where no part of it reaches. */
    static final double NONE = -99;
    /** The reef's half width, awash; and how far the islets reach across it at most. */
    private static final double FLAT = 11, ISLET = 15;

    final int siteX, siteZ;
    /** The ring's middle radius. */
    final double radius;
    private final long hash;
    private final Perlin ring, small;
    /** Which way the passes lie, from 0 to a whole turn, west being 0. */
    private final double[] passes;

    AtollShape(long seed, int siteX, int siteZ, double site) {
        this.siteX = siteX;
        this.siteZ = siteZ;
        hash = Hashing.mix(seed, 0xA7011, siteX, siteZ);
        radius = Math.min(86, site * 0.47) * (0.84 + 0.16 * Hashing.unit(hash, 1));
        ring = LandBlocks.noise(seed, 66);
        small = LandBlocks.noise(seed, 61);
        passes = new double[2 + (int) (2 * Hashing.unit(hash, 2))];
        for (int k = 0; k < passes.length; k++) passes[k] = 2 * Math.PI * (k + 0.2 + 0.6 * Hashing.unit(hash, 3 + k)) / passes.length;
    }

    /** How far past the ring's middle a column lies, under 0 toward the lagoon; the ring wanders, and is longer one way. */
    double across(double x, double z) {
        double dx = x - siteX, dz = z - siteZ, a = 6.283 * Hashing.unit(hash, 9), along = dx * Math.cos(a) + dz * Math.sin(a), over = dz * Math.cos(a) - dx * Math.sin(a);
        double d = Math.hypot(along * 0.86, over * 1.1);
        return d - radius + 21 * ring.noise3(x / 58.0, 0.5, z / 58.0) + 5 * ring.noise3(x / 19.0 + 60, 0.5, z / 19.0);
    }

    /** How much of an islet lies on the ring here: 0 where the reef is only awash. */
    double islet(double x, double z) {
        double there = DuneField.smooth((ring.noise3(x / 41.0 + 200, 0.5, z / 41.0) + 0.3 * ring.noise3(x / 13.0 + 200, 0.5, z / 13.0) + 0.11) / 0.24);
        return there * (1 - pass(x, z, 1.7));
    }

    /** How much of a pass through the ring is here, this many times as wide as it is deep water. */
    private double pass(double x, double z, double wide) {
        double a = Math.atan2(z - siteZ, x - siteX) + Math.PI, out = 0;
        for (double p : passes) {
            double d = Math.abs(a - p);
            d = Math.min(d, 2 * Math.PI - d) * Math.hypot(x - siteX, z - siteZ) + 3 * small.noise3(x / 9.0, 0.5, z / 9.0);
            out = Math.max(out, DuneField.smooth((11 * wide - d) / 7));
        }
        return out;
    }

    /** The top of the atoll at a column, or {@link #NONE} well outside it. */
    double top(double x, double z) {
        double t = across(x, z);
        if (t > 70) return NONE;
        double bumps = small.noise3(x / 5.0 + 20, 0.5, z / 5.0), awash = -2.3 + 1.7 * bumps - groove(x, z, t), y;
        if (t > FLAT) y = awash - 0.95 * (t - FLAT) - 0.012 * (t - FLAT) * (t - FLAT);
        else if (t < -FLAT) y = Math.max(lagoon(x, z), awash - 0.42 * (-FLAT - t));
        else y = awash;
        double islet = islet(x, z);
        if (islet > 0) {
            // highest toward the sea, where the storms pile it, and running down into the lagoon in a long beach
            double off = (t - 1) / (t > 1 ? ISLET * 0.72 : ISLET * 1.35), sand = (1 - off * off) * (3 + 1.4 * ring.noise3(x / 17.0 + 90, 0.5, z / 17.0)) * islet - 1.4 * (1 - islet);
            y = Math.max(y, Math.abs(off) < 1.6 ? sand : NONE);
        }
        double pass = pass(x, z, 1);
        if (pass > 0 && t < 30) y = Math.min(y, y * (1 - pass) + (-6.5 + 1.5 * bumps) * pass);
        return y;
    }

    /** How deep the grooves are cut here that the surge has worn into the reef's seaward side, running straight out to sea. */
    private double groove(double x, double z, double t) {
        double out = DuneField.smooth((t + 3) / 9);
        if (out <= 0) return 0;
        double d = Math.max(1, Math.hypot(x - siteX, z - siteZ)), round = radius / 9;
        double g = Math.abs(small.noise3((x - siteX) / d * round + 700, t / 60, (z - siteZ) / d * round));
        return 4.2 * out * (1 - DuneField.smooth((g - 0.03) / 0.1));
    }

    /** The lagoon's floor, with its coral heads. */
    private double lagoon(double x, double z) {
        double floor = -5.2 + 1.5 * ring.noise3(x / 27.0 + 400, 0.5, z / 27.0);
        return Math.max(floor, head(x, z));
    }

    /** Coral heads standing in the lagoon, each a few blocks across. */
    private double head(double x, double z) {
        double best = NONE;
        int cx = (int) Math.floor(x / 13), cz = (int) Math.floor(z / 13);
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                long h = Hashing.mix(hash, i, j, 0x4EAD);
                if (Hashing.unit(h) > 0.55) continue;
                double r = 1.6 + 3.2 * Hashing.unit(h, 1) * Hashing.unit(h, 2), px = (i + Hashing.unit(h, 3)) * 13, pz = (j + Hashing.unit(h, 4)) * 13;
                double d = Math.hypot(x - px, z - pz) + 0.8 * small.noise3(x / 3.0, 0.5, z / 3.0);
                if (d < r) best = Math.max(best, -2 - 2 * Hashing.unit(h, 5) - 2.5 * (d / r) * (d / r));
            }
        }
        return best;
    }

    /** Whether a column of it is loose sand rather than reef: the islets, the lagoon's floor and pockets in the reef. */
    boolean sandy(double x, double z, double top) {
        double t = across(x, z);
        if (islet(x, z) > 0.25 && Math.abs(t) < ISLET * 1.5 && top > -2.6) return true;
        if (t < -FLAT) return top < -3.6 && head(x, z) < -20;
        return groove(x, z, t) > 1.7 || small.noise3(x / 7.0 + 500, 0.5, z / 7.0) > 0.26;
    }
}
