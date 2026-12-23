package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

import java.util.ArrayList;
import java.util.List;

/**
 * The pillars of rock standing off one stretch of cliffs (biome overhaul, Phase 6, 0.45.0): what is left of a headland the
 * sea has cut through. Those by the cliff are nearly as high and as broad as it is, and they shrink away from it to bare
 * teeth of rock a few blocks over the waves; the largest near the shore is pierced through as an arch. Each is ledged by the
 * same beds as the cliffs ({@link CliffShape}), undercut where the waves work at it, and stands on a wide foot under water.
 *
 * <p>Worked out from the seed, the site and the pack's own ground, so each chunk builds its own part of a stack.
 */
final class SeaStacks {
    /** The pack's ground at a column, in blocks over the sea. */
    interface Ground {
        int at(int x, int z);
    }

    /**
     * @param r       how far its side lies from its middle just over the waves
     * @param top     how high it stands over the sea
     * @param stretch how many times longer than wide it is, along (cos, sin)
     * @param taper   how much narrower its top is than its foot, 0 to 1
     */
    record Stack(double x, double z, double r, double top, double cos, double sin, double stretch, double taper, double leanX, double leanZ,
                 double tilt, boolean arch) {
        double reach() { return r * stretch * 1.75 + 5; }
    }

    private static final int STEP = 4;
    /** The nearest a stack stands to dry land, and the farthest. */
    private static final double LEAST = 6, MOST = 66;
    /** How many large grey ones a site may have, and how many teeth. */
    private static final int LARGE = 10, TEETH = 14;

    final List<Stack> stacks = new ArrayList<>();
    private final Perlin rough;
    private final CliffShape cliffs;
    private final boolean chalk;

    /**
     * @param radius the site's
     * @param chalk  whether they are the white cliffs', which stand in a row off one headland
     */
    SeaStacks(long seed, int siteX, int siteZ, double radius, boolean chalk, Ground ground, CliffShape cliffs) {
        this.cliffs = cliffs;
        this.chalk = chalk;
        rough = LandBlocks.noise(seed, 52);
        int n = (int) Math.ceil((radius + MOST) / STEP), w = 2 * n + 1;
        int[][] h = new int[w][w];
        double[][] off = new double[w][w];
        int cliff = 12;
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < w; j++) {
                h[i][j] = ground.at(siteX + (i - n) * STEP, siteZ + (j - n) * STEP);
                off[i][j] = h[i][j] >= 0 ? 0 : 1e6;
                if (Math.hypot(i - n, j - n) * STEP < radius) cliff = Math.max(cliff, h[i][j]);
            }
        }
        spread(off, w);
        cliff = Math.min(cliff, 46);
        long salt = Hashing.mix(seed, chalk ? 0xC4A1 : 0x57AC, siteX, siteZ);
        if (chalk) row(salt, h, off, siteX - n * STEP, siteZ - n * STEP, n, radius);
        else scatter(salt, h, off, siteX, siteZ, n, radius, cliff);
    }

    /**
     * Chalk wears away along one line: an arch still joined to the headland that stands farthest out, a needle past the gap
     * where the next arch fell, and lower blades of it beyond.
     */
    private void row(long salt, int[][] h, double[][] off, int x0, int z0, int n, double radius) {
        int w = off.length, reach = 44 / STEP;
        double best = 1e9, way = 0, cliff = 0;
        int bi = -1, bj = -1;
        for (int i = reach; i < w - reach; i++) {
            for (int j = reach; j < w - reach; j++) {
                if (off[i][j] < 6 || off[i][j] >= 12 || Math.hypot(i - n, j - n) * STEP > radius * 0.78) continue;
                double axis = slope(off, i, j), cos = Math.cos(axis), sin = Math.sin(axis);
                // open water all along the row, and a cliff behind it
                double behind = 0;
                for (int d = 8; d <= 28; d += 4) behind = Math.max(behind, height(h, i, j, cos, sin, -off[i][j] - d));
                boolean open = height(h, i, j, cos, sin, -off[i][j] - 12) >= 14 && behind >= 20;
                for (int d = 8; d <= 56 && open; d += 8) open = height(h, i, j, cos, sin, d) < -5 && height(off, i, j, cos, sin, d) > 5 + 0.6 * d;
                if (!open) continue;
                int land = 0, all = 0;
                for (int a = -reach; a <= reach; a++) {
                    for (int b = -reach; b <= reach; b++) {
                        if (a * a + b * b > reach * reach) continue;
                        all++;
                        if (h[i + a][j + b] >= CoastChunk.HIGH) land++;
                    }
                }
                // the farther out and the higher the headland the better
                double score = land / (double) all - 0.014 * Math.min(46, behind) + 0.05 * Hashing.unit(Hashing.mix(salt, i, j, 5));
                if (score < best) {
                    best = score;
                    cliff = Math.min(46, behind);
                    way = axis;
                    bi = i;
                    bj = j;
                }
            }
        }
        if (bi < 0) return;
        double cos = Math.cos(way), sin = Math.sin(way);
        double x = x0 + bi * STEP - cos * off[bi][bj], z = z0 + bj * STEP - sin * off[bi][bj];
        double u = Hashing.unit(salt), r = 5.6 + 1.2 * u, stretch = 2.6, at = r * stretch - 8;
        stacks.add(new Stack(x + cos * at, z + sin * at, r, cliff * (0.78 + 0.08 * u), cos, sin, stretch, 0.12, 0, 0, -0.16, true));
        at += r * stretch;
        // (thickness, how long for that, height for the cliff's, taper, gap before it)
        double[][] rest = {{4.7, 1.25, 0.94, 0.66, 5}, {3.7, 1.9, 0.5, 0.5, 6}, {2.7, 1.7, 0.2, 0.4, 7}};
        for (int k = 0; k < rest.length; k++) {
            double[] p = rest[k];
            double size = 0.85 + 0.3 * Hashing.unit(salt, 0x91 + k), side = 7 * (Hashing.unit(salt, 0xB3 + k) - 0.5);
            at += p[4] + p[0] * p[1] * size;
            stacks.add(new Stack(x + cos * at - sin * side, z + sin * at + cos * side, p[0] * size, Math.max(4, cliff * p[2] * size), cos, sin, p[1], p[3], 0, 0,
                    -0.12, false));
            at += p[0] * p[1] * size;
        }
    }

    /** What a grid holds some blocks from a node, along a bearing; its edge past that. */
    private static double height(int[][] h, int i, int j, double cos, double sin, double d) {
        int w = h.length;
        return h[Math.max(0, Math.min(w - 1, i + (int) Math.round(cos * d / STEP)))][Math.max(0, Math.min(w - 1, j + (int) Math.round(sin * d / STEP)))];
    }

    private static double height(double[][] h, int i, int j, double cos, double sin, double d) {
        int w = h.length;
        return h[Math.max(0, Math.min(w - 1, i + (int) Math.round(cos * d / STEP)))][Math.max(0, Math.min(w - 1, j + (int) Math.round(sin * d / STEP)))];
    }

    /** The grey ones stand anywhere off the cliff: an arch, large ones crowding toward the land, and broken teeth of rock between them. */
    private void scatter(long salt, int[][] h, double[][] off, int siteX, int siteZ, int n, double radius, int cliff) {
        int large = 0, teeth = 0;
        boolean arch = false;
        for (int k = 0; k < 2400 && teeth < TEETH; k++) {
            boolean tooth = k >= 1500 || large >= LARGE;
            long hk = Hashing.mix(salt, k, 1, 2);
            double a = 2 * Math.PI * Hashing.unit(hk, 1), d = radius * 0.94 * Math.sqrt(Hashing.unit(hk, 2));
            double x = siteX + d * Math.cos(a), z = siteZ + d * Math.sin(a);
            int i = n + (int) Math.round((x - siteX) / STEP), j = n + (int) Math.round((z - siteZ) / STEP);
            double out = off[i][j];
            if (h[i][j] > -5 || h[i][j] < -44 || out < LEAST || out > MOST) continue;
            // they thin out away from the cliff
            if (Hashing.unit(hk, 3) > Math.exp(-(out - LEAST) / (tooth ? 24 : 34))) continue;
            double size = Hashing.unit(hk, 4), near = 1 - (out - LEAST) / (MOST - LEAST);
            // the first that can be is the arch, and no other is
            boolean pierced = !arch && k < 700;
            if (pierced && (out < 10 || out > 30)) continue;
            double r, top;
            if (tooth) {
                r = 1.5 + 2.4 * size;
                top = 1 + 9 * size * near;
            } else if (pierced) {
                r = 4.8 + 1.6 * size;
                top = cliff * (0.56 + 0.2 * size);
            } else {
                r = 2.8 + 5.2 * near * (0.35 + 0.65 * size);
                top = cliff * (0.2 + 0.6 * near * near) * (0.7 + 0.45 * Hashing.unit(hk, 5));
            }
            // an arch runs out from the land, as the headland did
            double axis = pierced ? slope(off, i, j) : 2 * Math.PI * Hashing.unit(hk, 6);
            double stretch = pierced ? 2.5 : 1 + 0.55 * Hashing.unit(hk, 7);
            double taper = tooth ? 0.7 : pierced ? 0.2 : 0.18 + 0.6 * Math.pow(Hashing.unit(hk, 8), 1.6);
            double lean = tooth || pierced ? 0 : 0.09 * Hashing.unit(hk, 9), way = 2 * Math.PI * Hashing.unit(hk, 10);
            if (pierced && out < r * 2.5 + 2) continue;
            double room = tooth ? 2 : 4 + 11 * Hashing.unit(hk, 11);
            boolean clear = true;
            for (Stack o : stacks) clear &= Math.hypot(o.x - x, o.z - z) - o.r * o.stretch - r * stretch >= room;
            if (!clear) continue;
            stacks.add(new Stack(x, z, r, top, Math.cos(axis), Math.sin(axis), stretch, taper, lean * Math.cos(way), lean * Math.sin(way),
                    0.3 * (Hashing.unit(hk, 12) - 0.5), pierced));
            arch |= pierced;
            if (tooth) teeth++;
            else large++;
        }
    }

    /** Turns "0 on land" into the distance to it, in blocks, in two sweeps over the grid. */
    private static void spread(double[][] off, int w) {
        double side = STEP, corner = STEP * Math.sqrt(2);
        for (int i = 0; i < w; i++) for (int j = 0; j < w; j++) relax(off, i, j, -1, side, corner, w);
        for (int i = w - 1; i >= 0; i--) for (int j = w - 1; j >= 0; j--) relax(off, i, j, 1, side, corner, w);
    }

    private static void relax(double[][] off, int i, int j, int d, double side, double corner, int w) {
        double v = off[i][j];
        if (in(i + d, w)) v = Math.min(v, off[i + d][j] + side);
        if (in(j + d, w)) v = Math.min(v, off[i][j + d] + side);
        if (in(i + d, w) && in(j + d, w)) v = Math.min(v, off[i + d][j + d] + corner);
        if (in(i + d, w) && in(j - d, w)) v = Math.min(v, off[i + d][j - d] + corner);
        off[i][j] = v;
    }

    private static boolean in(int i, int w) { return i >= 0 && i < w; }

    /** The bearing straight out from the land at a node. */
    private static double slope(double[][] off, int i, int j) {
        int w = off.length, a = Math.max(1, Math.min(w - 2, i)), b = Math.max(1, Math.min(w - 2, j));
        return Math.atan2(off[a][b + 1] - off[a][b - 1], off[a + 1][b] - off[a - 1][b]);
    }

    /** The stacks that reach into a chunk. */
    List<Stack> near(int x0, int z0) {
        List<Stack> out = new ArrayList<>();
        for (Stack s : stacks) if (Math.abs(s.x - x0 - 7.5) < s.reach() + 9 && Math.abs(s.z - z0 - 7.5) < s.reach() + 9) out.add(s);
        return out;
    }

    /** Whether a block is a stack's; {@code y} in blocks over the sea. */
    boolean holds(Stack s, int x, int y, int z) {
        if (y > s.top + 3) return false;
        double dx = x - s.x - s.leanX * Math.max(0, y), dz = z - s.z - s.leanZ * Math.max(0, y);
        double u = dx * s.cos + dz * s.sin, v = dz * s.cos - dx * s.sin, d = Math.hypot(u / s.stretch, v);
        if (d > s.r * 1.75 + 5) return false;
        double shape;
        if (y < -1) shape = 1.05 + Math.min(0.55, -0.035 * y);
        else if (y < 3) shape = s.arch ? 0.97 : 0.84;
        else shape = 1 - s.taper * Math.pow(Math.min(1, (y - 3) / Math.max(4, s.top - 3)), 1.5);
        double r = s.r * shape + (s.arch ? 0.13 : 0.2) * s.r * rough.noise3(x / 7.0, y / 16.0, z / 7.0) + 0.6 * rough.noise3(x / 3.1 + 50, y / 4.0, z / 3.1);
        // the beds stand out far less than on a cliff, or a pillar would be a stack of plates
        double ledge = s.arch ? 0.07 * s.r : 0.17 * s.r;
        if (y >= 3) r += chalk ? Math.max(-0.25 * s.r, 0.5 * cliffs.hollow(x, y, z)) : Math.max(-ledge, Math.min(ledge, 0.4 * cliffs.shift(x, y, z, 999)));
        if (d > r) return false;
        // a broken top, tilted the way its beds lie
        if (y > s.top + s.tilt * u + 2.2 * rough.noise3(x / 4.6 + 90, 0, z / 4.6)) return false;
        if (!s.arch) return true;
        double half = s.r * s.stretch * 0.46, high = s.top * 0.6, hole = Math.hypot((u - 0.1 * half) / half, (y - 0.5) / high);
        return hole > 1 + 0.16 * rough.noise3(x / 5.0 + 130, y / 5.0, z / 5.0);
    }
}
