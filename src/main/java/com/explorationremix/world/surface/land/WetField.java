package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

/**
 * The ground of the lands that lie in shallow water (biome overhaul, Phase 5, 0.44.1), worked out from the world's seed
 * alone, so that every chunk shapes its own columns of the same isle. The pack leaves its swamps three or four blocks
 * under the sea with hardly any dry land in them, and its mushroom fields a flat shelf five or six blocks over it; each
 * pattern is laid out at the sea's own level, where water needs nothing to hold it.
 *
 * <ul>
 *   <li>{@link Pattern#STRINGS}: the Mistfens. Long low ribbons of ground with a dark pool between one and the next, as
 *       in the string fens of the north, broken up by channels and running together into broad beds here and there.</li>
 *   <li>{@link Pattern#ISLETS}: the open swamp. Low isles of every size and shape among winding water.</li>
 *   <li>{@link Pattern#DOMES}: the Glowcap Isles. Round steep-sided isles in a shallow lagoon, with stepping stones
 *       between them.</li>
 * </ul>
 */
public final class WetField {
    public enum Pattern { STRINGS, ISLETS, DOMES }

    /** How far one string lies from the next, and how far apart the round isles' cells are. */
    static final double SPAN = 20, CELL = 31;
    /** The lowest ground still raised into land, in blocks under the water's surface; deeper water stays open. */
    static final int DEEPEST = 9;

    private final Pattern pattern;
    private final Perlin wind, shore, bed;
    private final long seed;
    private final int water;

    /**
     * @param wind  what bends the strings and the isles' outlines
     * @param shore the finer noise of a shore
     * @param bed   how the ground lies on the isles and under the water
     * @param water the height of the water's surface block
     */
    public WetField(Pattern pattern, Perlin wind, Perlin shore, Perlin bed, long seed, int water) {
        this.pattern = pattern;
        this.wind = wind;
        this.shore = shore;
        this.bed = bed;
        this.seed = seed;
        this.water = water;
    }

    /** The height of the water's surface block. */
    public int water() { return water; }

    /** How many steps from the shore a column's distance is counted out; farther in or out the field alone says it. */
    private static final int NEAR = 3;

    /**
     * How far inside the land each column of a square lies, in blocks: under zero in the water, about its distance from the
     * shore either way, and never more than the steps there are to it, so that no bank stands sheer out of the water where
     * the field falls steeply. Every column of ground is part of a two by two block of ground, and no hole of water a block
     * wide lies in it: tussocks and holes a block across are what a shore's fine noise leaves, and look like it.
     */
    public double[][] land(int x0, int z0, int w) {
        int pad = NEAR + 2, n = w + 2 * pad;
        double[][] raw = new double[n][n], out = new double[w][w];
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) raw[i][j] = raw(x0 + i - pad, z0 + j - pad);
        boolean[][] dry = new boolean[n][n], ground = new boolean[n][n];
        for (int i = 1; i < n - 1; i++) {
            for (int j = 1; j < n - 1; j++) {
                dry[i][j] = true;
                if (raw[i][j] < 0)
                    for (int k = 0; k < 9 && dry[i][j]; k++) dry[i][j] = k == 4 || raw[i + k / 3 - 1][j + k % 3 - 1] >= 0;
            }
        }
        for (int i = 2; i < n - 2; i++)
            for (int j = 2; j < n - 2; j++) ground[i][j] = square(dry, i - 1, j - 1) || square(dry, i, j - 1) || square(dry, i - 1, j) || square(dry, i, j);
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < w; j++) {
                boolean land = ground[i + pad][j + pad];
                double d = raw[i + pad][j + pad], most = steps(ground, i + pad, j + pad) - 0.4;
                out[i][j] = land ? Math.min(d >= 0 ? d : 0.5, most) : Math.max(d < 0 ? d : -0.5, -most);
            }
        }
        return out;
    }

    private static boolean square(boolean[][] dry, int i, int j) { return dry[i][j] && dry[i + 1][j] && dry[i][j + 1] && dry[i + 1][j + 1]; }

    /** The steps from a column to the nearest of the other kind, or a great many where it is more than {@link #NEAR}. */
    private static double steps(boolean[][] ground, int i, int j) {
        for (int k = 1; k <= NEAR; k++) {
            for (int a = 0; a < k; a++) {
                int b = k - a;
                if (ground[i + a][j + b] != ground[i][j] || ground[i - a][j - b] != ground[i][j] || ground[i + b][j - a] != ground[i][j]
                        || ground[i - b][j + a] != ground[i][j]) return k;
            }
        }
        return 1e9;
    }

    private double raw(double x, double z) {
        return switch (pattern) {
            case STRINGS -> strings(x, z);
            case ISLETS -> islets(x, z);
            case DOMES -> domes(x, z);
        };
    }

    private double strings(double x, double z) {
        double wx = x + 19 * wind.noise3(x / 58.0, 0, z / 58.0), wz = z + 19 * wind.noise3(x / 58.0 + 300, 0, z / 58.0);
        // they lie side by side, turning slowly over the fen
        double turn = 1.3 * wind.noise3(x / 210.0, 7, z / 210.0), u = wx * Math.cos(turn) + wz * Math.sin(turn), v = wz * Math.cos(turn) - wx * Math.sin(turn);
        double broad = shore.noise3(x / 38.0, 0, z / 38.0), loose = wind.noise3(x / 24.0 + 90, 3, z / 24.0);
        double d = (Math.cos(2 * Math.PI * (u / SPAN + 0.6 * loose)) - 0.22 + 1.45 * broad) * SPAN / (2 * Math.PI);
        // here and there one is tied to the next, so that a pool lies closed in between them
        double tie = (Math.cos(2 * Math.PI * (v / (1.9 * SPAN) + 0.8 * loose)) - 0.86 + 0.5 * broad) * 1.9 * SPAN / (2 * Math.PI);
        d = Math.max(d, Math.min(tie, 2));
        // channels cut across them, wide enough for a boat
        double cut = Math.abs(wind.noise3(x / 47.0 + 700, 0, z / 47.0));
        d = Math.min(d, (cut - 0.06) * 46);
        return d + 0.9 * shore.noise3(x / 5.0, 5, z / 5.0);
    }

    private double islets(double x, double z) {
        double wx = x + 6 * wind.noise3(x / 23.0, 0, z / 23.0), wz = z + 6 * wind.noise3(x / 23.0 + 300, 0, z / 23.0);
        double v = shore.noise3(wx / 40.0, 0, wz / 40.0) + 0.5 * shore.noise3(wx / 17.0, 9, wz / 17.0);
        return (v + 0.03) * 20 + 0.8 * shore.noise3(x / 5.0, 5, z / 5.0);
    }

    private double unit(int a, int b, int salt) { return Hashing.unit(Hashing.mix(seed, salt, a, b)); }

    /** A cell's round isle: its middle and how wide it is, half of the smaller field's cells left empty. */
    private double isle(double x, double z, double cell, int salt, double least, double most, float share) {
        int i = (int) Math.floor(x / cell), j = (int) Math.floor(z / cell);
        double best = -1e9;
        for (int a = i - 1; a <= i + 1; a++) {
            for (int b = j - 1; b <= j + 1; b++) {
                if (unit(a, b, salt) >= share) continue;
                double mx = (a + 0.5 + 0.62 * (unit(a, b, salt + 1) - 0.5)) * cell, mz = (b + 0.5 + 0.62 * (unit(a, b, salt + 2) - 0.5)) * cell;
                double r = least + (most - least) * unit(a, b, salt + 3);
                best = Math.max(best, r - Math.hypot(x - mx, z - mz));
            }
        }
        return best;
    }

    private double domes(double x, double z) {
        double wx = x + 4 * wind.noise3(x / 15.0, 0, z / 15.0), wz = z + 4 * wind.noise3(x / 15.0 + 300, 0, z / 15.0);
        return Math.max(isle(wx, wz, CELL, 41, 5.5, 14.5, 0.86F), isle(wx, wz, CELL * 0.52, 47, 1.6, 4, 0.55F)) + 0.5 * shore.noise3(x / 5.0, 5, z / 5.0);
    }

    /** How high the ground is raised over the water's surface block at a column of the land {@code d} blocks from its shore. */
    private double rise(double x, double z, double d) {
        double lumps = bed.noise3(x / 11.0, 0, z / 11.0);
        return switch (pattern) {
            case STRINGS -> d < 1.6 ? 0 : 0.9 + (d > 3.4 && lumps > 0.12 ? 1 : 0);
            case ISLETS -> Math.min(3.2, Math.max(0, d - 1.2) * (0.26 + 0.14 * lumps));
            // steep at the foot and round over the top
            case DOMES -> (1.5 + 0.42 * d) * smooth(d / 4.5);
        };
    }

    /** How deep the water stands {@code d} blocks from the shore. */
    private double depth(double x, double z, double d) {
        double lumps = 0.9 * bed.noise3(x / 13.0 + 50, 0, z / 13.0);
        return switch (pattern) {
            case STRINGS -> 1 + Math.min(2.2, 0.55 * d) + (d > 2 ? lumps : 0);
            case ISLETS -> 1 + Math.min(2.6, 0.42 * d) + (d > 2.5 ? lumps : 0);
            case DOMES -> 1 + Math.min(3.2, 0.5 * d) + (d > 2 ? lumps : 0);
        };
    }

    private static double smooth(double v) {
        v = Math.max(0, Math.min(1, v));
        return v * v * (3 - 2 * v);
    }

    /**
     * A column's top block once shaped: ground at or over {@link #water()}, or a bed under it.
     *
     * @param land  {@link #land} of the column
     * @param h     where the pack left it
     * @param share how much of the shaping it takes: 1 well inside the land, 0 at its border or beside a village
     */
    public int top(int x, int z, double land, int h, double share) {
        if (share <= 0 || h < water - DEEPEST) return h;
        double to = land >= 0 ? water + rise(x, z, land) : water - Math.max(1, depth(x, z, -land));
        // open water keeps the bed the pack gave it, where that is deeper: only the shallows round the land are filled
        if (land < -3.5) to = Math.min(to, Math.max(h, water - DEEPEST));
        return (int) Math.round(h + (to - h) * share);
    }
}
