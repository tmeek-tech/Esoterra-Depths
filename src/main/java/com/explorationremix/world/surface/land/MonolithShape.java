package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

/**
 * One Lone Monolith's rock (biome overhaul, Phase 4, 0.42.0; the doc: "great red sandstone rocks standing alone over
 * the plain", in place of WWOO's Uluru): where it stands and how high, worked out from the world's seed and its site
 * alone, so every chunk builds its own columns of the one rock.
 *
 * <p>A long whaleback lying at the site's own angle: a blunt head, a long low tail, one flank broader than the other
 * (the dip slope and the scarp), a domed top that is never level, and gullies down its flanks between ribs. Up to three
 * smaller domes stand round it. Its strata are tilted, so their bands run slanting across its faces.
 */
public final class MonolithShape {
    /** The stone a block of the rock is. */
    public enum Rock { SMOOTH, BANDED, RED, ORANGE }

    /** The ground's height at a column before anything stood on it. */
    public interface Ground {
        int at(int x, int z);
    }

    private static final Rock[] STRATA = {Rock.SMOOTH, Rock.SMOOTH, Rock.BANDED, Rock.SMOOTH, Rock.SMOOTH, Rock.SMOOTH, Rock.ORANGE,
            Rock.SMOOTH, Rock.SMOOTH, Rock.BANDED, Rock.SMOOTH, Rock.RED, Rock.SMOOTH, Rock.SMOOTH, Rock.SMOOTH, Rock.BANDED, Rock.SMOOTH,
            Rock.SMOOTH, Rock.RED};

    /** Whether a column is the rock's own landscape: it never stands over another land's ground. */
    public interface Land {
        boolean holds(int x, int z);
    }

    public final int midX, midZ;
    /** The ground the rock stands on. */
    public final int base;
    /** False where the landscape left no room for it: a site with no rock. */
    public final boolean standing;
    private final double cos, sin, length, width, height, bow, phase;
    private final double[][] domes;
    private final Perlin skin;

    /**
     * @param siteRadius the hidden site's radius: the rock keeps well inside it
     * @param ground     the pack's ground, asked at the rock's middle and round its foot
     * @param land       the rock's landscape: the rock is made smaller until its whole foot lies in it, so no chunk of
     *                   another land is left to build a part of it (a rock cut off along a chunk's edge)
     */
    public MonolithShape(long seed, int midX, int midZ, double siteRadius, Ground ground, Land land) {
        this.midX = midX;
        this.midZ = midZ;
        long h = Hashing.mix(seed, 0x40E0L, midX, midZ);
        skin = new Perlin(h);
        double angle = Math.PI * Hashing.unit(h);
        cos = Math.cos(angle);
        sin = Math.sin(angle);
        double full = siteRadius * (0.30 + 0.10 * Hashing.unit(h ^ 0x11)), ratio = 0.42 + 0.20 * Hashing.unit(h ^ 0x22), fit = 0;
        for (double scale : new double[]{1, 0.85, 0.7, 0.55}) {
            if (fits(land, full * scale, full * scale * ratio)) {
                fit = scale;
                break;
            }
        }
        standing = fit > 0;
        length = full * Math.max(fit, 0.55);
        width = length * ratio;
        height = Math.max(16, Math.min(44, width * (1.0 + 0.45 * Hashing.unit(h ^ 0x33))));
        bow = length * 0.14 * (Hashing.unit(h ^ 0x44) - 0.5) * 2;
        phase = 6.28 * Hashing.unit(h ^ 0x55);
        int n = standing ? (int) (Hashing.unit(h ^ 0x66) * 3.7) : 0;
        java.util.List<double[]> made = new java.util.ArrayList<>();
        for (int k = 0; k < n; k++) {
            long hk = Hashing.mix(h, 0xD03E, k, 0);
            double a = 6.28 * Hashing.unit(hk), r = 7 + 9 * Hashing.unit(hk ^ 0x7);
            // beside the rock, out along a line through its middle, never past six tenths of the site
            double along = Math.abs(Math.cos(a - angle)), reach = width + (length * 1.15 - width) * along * along;
            double d = Math.min(siteRadius * 0.6 - r, reach + r * (0.6 + 0.9 * Hashing.unit(hk ^ 0x9)));
            double x = midX + d * Math.cos(a), z = midZ + d * Math.sin(a);
            boolean in = true;
            for (int q = 0; q < 4 && in; q++)
                in = land.holds((int) Math.round(x + (q < 2 ? (q == 0 ? r : -r) * 1.2 : 0)), (int) Math.round(z + (q >= 2 ? (q == 2 ? r : -r) * 1.2 : 0)));
            if (in) made.add(new double[]{x, z, r, height * (0.3 + 0.35 * Hashing.unit(hk ^ 0xB))});
        }
        domes = made.toArray(new double[0][]);
        // It stands on the lowest ground round its foot, a little into the slope on a hillside, never on a ledge of its own.
        int mid = ground.at(midX, midZ), low = mid;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            low = Math.min(low, ground.at(midX + (int) Math.round(Math.cos(a) * width), midZ + (int) Math.round(Math.sin(a) * width)));
        }
        base = Math.max(low, mid - 10);
    }

    /** Whether a rock this long and wide has its whole foot, and a little round it, in its own landscape. */
    private boolean fits(Land land, double len, double wid) {
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6, ca = Math.cos(a), sa = Math.sin(a);
            double along = 1.12 * ca * (ca >= 0 ? len : len * 1.3), across = 1.12 * sa * (sa >= 0 ? wid * 1.2 : wid * 0.85);
            if (!land.holds(midX + (int) Math.round(along * cos - across * sin), midZ + (int) Math.round(along * sin + across * cos))) return false;
        }
        return land.holds(midX, midZ);
    }

    /** How far from its middle any of the rock stands. */
    public double reach() {
        if (!standing) return 0;
        double far = length * 1.3 + Math.abs(bow) + 4;
        for (double[] d : domes) far = Math.max(far, Math.hypot(d[0] - midX, d[1] - midZ) + d[2] * 1.15);
        return far;
    }

    /** The whaleback's own radius at a column: under 1 on it, 1 at its foot. */
    private double rho(int x, int z, double along, double across) {
        // the head blunt, the tail long; the dip slope broader than the scarp
        double la = along >= 0 ? length : length * 1.3, wa = across >= 0 ? width * 1.2 : width * 0.85;
        double rho = Math.sqrt(along * along / (la * la) + across * across / (wa * wa));
        double ribs = Math.abs(Math.sin(along * 0.42 + 2.2 * skin.noise2(x / 34.0, z / 34.0)));
        return rho * (1 + 0.10 * ribs * Math.min(1, rho * 1.6) + 0.06 * skin.noise2(x / 9.0, z / 9.0));
    }

    /** How high the rock stands over its base at a column: 0 where it does not. */
    public double rise(int x, int z) {
        double dx = x - midX, dz = z - midZ;
        double along = dx * cos + dz * sin, across = dz * cos - dx * sin + bow * Math.sin(1.4 * (dx * cos + dz * sin) / length + phase);
        double rho = rho(x, z, along, across), h = 0;
        if (rho < 1) {
            h = height * Math.pow(1 - Math.pow(rho, along >= 0 ? 2.7 : 1.9), 0.62);
            h *= 0.88 + 0.12 * skin.noise2(x / 26.0 + 40, z / 26.0);
        }
        for (double[] d : domes) {
            double r = Math.hypot(x - d[0], z - d[1]) / d[2] * (1 + 0.1 * skin.noise2(x / 8.0 + 77, z / 8.0));
            if (r < 1) h = Math.max(h, d[3] * Math.pow(1 - Math.pow(r, 2.2), 0.7));
        }
        return h;
    }

    /** The rock's top block at a column, or {@link Integer#MIN_VALUE} where it does not stand. */
    public int top(int x, int z) {
        if (!standing) return Integer.MIN_VALUE;
        double h = rise(x, z);
        return h < 0.5 ? Integer.MIN_VALUE : base + (int) Math.round(h);
    }

    /** About how many blocks a column lies outside the rock's foot (under 0 on the rock): where its skirt of sand lies. */
    public double outside(int x, int z) {
        if (!standing) return Double.MAX_VALUE;
        double dx = x - midX, dz = z - midZ;
        double along = dx * cos + dz * sin, across = dz * cos - dx * sin + bow * Math.sin(1.4 * along / length + phase);
        double out = (rho(x, z, along, across) - 1) * width;
        for (double[] d : domes) out = Math.min(out, Math.hypot(x - d[0], z - d[1]) - d[2]);
        return out;
    }

    /** The stone at a block: tilted strata, most of them smooth red sandstone. */
    public Rock rock(int x, int y, int z) {
        double s = y + 0.2 * ((x - midX) * cos + (z - midZ) * sin) + 2.0 * skin.noise2(x / 37.0, z / 37.0);
        return STRATA[Math.floorMod((int) Math.floor(s), STRATA.length)];
    }
}
