package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

/**
 * One Lone Monolith's rock (biome overhaul, Phase 4, 0.42.0; the doc: "great red sandstone rocks standing alone over
 * the plain", in place of WWOO's Uluru): where it stands and how high, worked out from the world's seed and its site
 * alone, so every chunk builds its own columns of the one rock.
 *
 * <p>A long whaleback lying at the site's own angle: a blunt head, a long low tail, one flank broader than the other
 * (the dip slope and the scarp), steep flanks under a broad back that swells and sags and is never level, and gullies
 * down its flanks between ribs. Up to three smaller domes stand round it. Its strata are tilted, so their bands run
 * slanting across its faces. It stands on the most level ground its site has near its middle, and a site with none
 * that is level enough has no rock: on a hillside it stood over the low side as a tower.
 */
public final class MonolithShape {
    /** The stone a block of the rock is. */
    public enum Rock { SMOOTH, BANDED, RED, ORANGE, OCHRE }

    /** The ground's height at a column before anything stood on it. */
    public interface Ground {
        int at(int x, int z);
    }

    private static final Rock[] STRATA = {Rock.SMOOTH, Rock.SMOOTH, Rock.BANDED, Rock.SMOOTH, Rock.SMOOTH, Rock.SMOOTH, Rock.ORANGE,
            Rock.SMOOTH, Rock.SMOOTH, Rock.BANDED, Rock.SMOOTH, Rock.RED, Rock.OCHRE, Rock.SMOOTH, Rock.SMOOTH, Rock.BANDED, Rock.SMOOTH,
            Rock.SMOOTH, Rock.RED};

    /** Whether a column is the rock's own landscape: it never stands over another land's ground. */
    public interface Land {
        boolean holds(int x, int z);
    }

    /** The rock's own middle: the most level ground the site has near its own middle. */
    public final int midX, midZ;
    /** The ground the rock stands on. */
    public final int base;
    /** False where the landscape left no room for it, or no ground level enough: a site with no rock. */
    public final boolean standing;
    private final double cos, sin, length, width, height, bow, phase, humps;
    private final double[][] domes;
    private final Perlin skin;

    /** How much the ground may rise and fall under a rock's foot. On a hillside it stood over the low side as a tower. */
    static final int LEVEL = 9;
    /** The sizes tried, as shares of the full rock: under seven tenths it is a boulder and no monolith. */
    private static final double[] SCALES = {1, 0.85, 0.7};
    /** How far over or under the rock's base the ground may lie where one of its smaller domes stands. */
    private static final int DOME_LEVEL = 3;

    /**
     * @param siteX      the hidden site's middle
     * @param siteRadius the hidden site's radius: the rock keeps well inside it
     * @param ground     the pack's ground, asked round the foot of each place the rock might stand
     * @param land       the rock's landscape: the rock is made smaller until its whole foot lies in it, so no chunk of
     *                   another land is left to build a part of it (a rock cut off along a chunk's edge)
     */
    public MonolithShape(long seed, int siteX, int siteZ, double siteRadius, Ground ground, Land land) {
        long h = Hashing.mix(seed, 0x40E0L, siteX, siteZ);
        skin = new Perlin(h);
        double angle = Math.PI * Hashing.unit(h);
        cos = Math.cos(angle);
        sin = Math.sin(angle);
        double full = siteRadius * (0.36 + 0.10 * Hashing.unit(h ^ 0x11)), ratio = 0.44 + 0.16 * Hashing.unit(h ^ 0x22), fit = 0;
        // A site is chosen by its land alone, and badlands are seldom level. The rock takes the largest size that fits,
        // on the nearest ground to the site's middle that is level enough for it: the middle itself, then three rings
        // of eight places round it, out to half the site's radius.
        int mx = siteX, mz = siteZ, low = 0;
        double turn = 6.28 * Hashing.unit(h ^ 0x77);
        for (int ring = 0; ring <= 3 && fit < 1; ring++) {
            for (int k = 0; k < (ring == 0 ? 1 : 8) && fit < 1; k++) {
                double a = turn + k * Math.PI / 4 + ring * 0.39, d = siteRadius * ring / 6.0;
                int cx = siteX + (int) Math.round(d * Math.cos(a)), cz = siteZ + (int) Math.round(d * Math.sin(a));
                for (double scale : SCALES) {
                    if (scale <= fit) break;
                    if (!fits(land, cx, cz, full * scale, full * scale * ratio)) continue;
                    int[] span = span(ground, cx, cz, full * scale, full * scale * ratio);
                    if (span[1] - span[0] > LEVEL) continue;
                    fit = scale;
                    mx = cx;
                    mz = cz;
                    low = span[0];
                    break;
                }
            }
        }
        midX = mx;
        midZ = mz;
        standing = fit > 0;
        length = full * Math.max(fit, SCALES[SCALES.length - 1]);
        width = length * ratio;
        height = Math.max(20, Math.min(46, width * (0.95 + 0.4 * Hashing.unit(h ^ 0x33))));
        bow = length * 0.14 * (Hashing.unit(h ^ 0x44) - 0.5) * 2;
        phase = 6.28 * Hashing.unit(h ^ 0x55);
        humps = 6.28 * Hashing.unit(h ^ 0x88);
        int n = standing ? (int) (Hashing.unit(h ^ 0x66) * 3.7) : 0;
        java.util.List<double[]> made = new java.util.ArrayList<>();
        for (int k = 0; k < n; k++) {
            long hk = Hashing.mix(h, 0xD03E, k, 0);
            double a = 6.28 * Hashing.unit(hk), r = 7 + 9 * Hashing.unit(hk ^ 0x7);
            // beside the rock, out along a line through its middle
            double along = Math.abs(Math.cos(a - angle)), reach = width + (length * 1.15 - width) * along * along;
            double d = reach + r * (0.6 + 0.9 * Hashing.unit(hk ^ 0x9));
            double x = midX + d * Math.cos(a), z = midZ + d * Math.sin(a);
            // a dome is a few blocks high: on ground much over the rock's own it would be a button, and under it a pillar
            boolean in = Math.abs(ground.at((int) Math.round(x), (int) Math.round(z)) - low) <= DOME_LEVEL;
            for (int q = 0; q < 4 && in; q++)
                in = land.holds((int) Math.round(x + (q < 2 ? (q == 0 ? r : -r) * 1.2 : 0)), (int) Math.round(z + (q >= 2 ? (q == 2 ? r : -r) * 1.2 : 0)));
            if (in) made.add(new double[]{x, z, r, height * (0.25 + 0.3 * Hashing.unit(hk ^ 0xB))});
        }
        domes = made.toArray(new double[0][]);
        // It stands on the lowest ground round its foot, a little into the higher ground, never on a ledge of its own.
        base = low;
    }

    /** The twelve points round a rock's foot that are tried, a little outside it, and its middle last. */
    private int[][] round(int cx, int cz, double len, double wid, double out) {
        int[][] at = new int[13][];
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6, ca = Math.cos(a), sa = Math.sin(a);
            double along = out * ca * (ca >= 0 ? len : len * 1.3), across = out * sa * (sa >= 0 ? wid * 1.2 : wid * 0.85);
            at[k] = new int[]{cx + (int) Math.round(along * cos - across * sin), cz + (int) Math.round(along * sin + across * cos)};
        }
        at[12] = new int[]{cx, cz};
        return at;
    }

    /** Whether a rock this long and wide has its whole foot, and a little round it, in its own landscape. */
    private boolean fits(Land land, int cx, int cz, double len, double wid) {
        for (int[] p : round(cx, cz, len, wid, 1.12)) if (!land.holds(p[0], p[1])) return false;
        return true;
    }

    /** The lowest and the highest ground at a rock's foot and under its middle. */
    private int[] span(Ground ground, int cx, int cz, double len, double wid) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int[] p : round(cx, cz, len, wid, 0.9)) {
            int y = ground.at(p[0], p[1]);
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        return new int[]{low, high};
    }

    /** How far from its middle any of the rock stands. */
    public double reach() {
        if (!standing) return 0;
        double far = length * 1.3 + Math.abs(bow) + 4;
        for (double[] d : domes) far = Math.max(far, Math.hypot(d[0] - midX, d[1] - midZ) + d[2] * 1.15);
        return far;
    }

    /** A field of the rock's own, as a slice of the 3D noise: the 2D field's contours run straight along its lattice. */
    private double field(double x, double z) { return 0.8 * skin.noise3(x, 0, z); }

    /** The whaleback's own radius at a column: under 1 on it, 1 at its foot. */
    private double rho(int x, int z, double along, double across) {
        // the head blunt, the tail long; the dip slope broader than the scarp
        double la = along >= 0 ? length : length * 1.3, wa = across >= 0 ? width * 1.2 : width * 0.85;
        double rho = Math.sqrt(along * along / (la * la) + across * across / (wa * wa));
        // gullies between ribs, some deep and some hardly there, none evenly spaced
        double ribs = Math.abs(Math.sin(along * 0.36 + 2.6 * field(x / 34.0, z / 34.0)));
        double depth = 0.09 + 0.07 * field(x / 21.0 + 300, z / 21.0);
        return rho * (1 + depth * ribs * Math.min(1, rho * 1.6) + 0.05 * field(x / 9.0, z / 9.0));
    }

    /** How high the rock stands over its base at a column: 0 where it does not. */
    public double rise(int x, int z) {
        double dx = x - midX, dz = z - midZ;
        double along = dx * cos + dz * sin, across = dz * cos - dx * sin + bow * Math.sin(1.4 * (dx * cos + dz * sin) / length + phase);
        double rho = rho(x, z, along, across), h = 0;
        if (rho < 1) {
            // steep flanks under a broad back: the head's face the steepest, the tail running down more gently
            h = height * Math.pow(1 - Math.pow(rho, along >= 0 ? 3.6 : 2.6), 0.56);
            // the back is no table: it swells and sags along its length, falls away toward the tail, and is rough all over
            double sag = along < 0 ? 0.22 * Math.min(1, -along / (length * 1.3)) : 0;
            h *= (0.9 + 0.1 * Math.sin(along * 5.2 / length + humps)) * (1 - sag) * (0.9 + 0.12 * field(x / 26.0 + 40, z / 26.0));
        }
        for (double[] d : domes) {
            double r = Math.hypot(x - d[0], z - d[1]) / d[2] * (1 + 0.1 * field(x / 8.0 + 77, z / 8.0));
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
        double s = y + 0.2 * ((x - midX) * cos + (z - midZ) * sin) + 2.4 * field(x / 37.0, z / 37.0);
        int layer = Math.floorMod((int) Math.floor(s), STRATA.length);
        // Occasional ochre above a red bed. The seam pinches out along the face, leaving
        // stretches of plain sandstone between outcrops. The red beds thicken locally.
        if (STRATA[layer] == Rock.OCHRE && field(x / 23.0 + 70, z / 23.0) <= -0.03) return Rock.SMOOTH;
        if (STRATA[(layer + 1) % STRATA.length] == Rock.RED && field(x / 19.0, z / 19.0 + 50) > 0.19) return Rock.RED;
        return STRATA[layer];
    }
}
