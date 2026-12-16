package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * The old roads between a ruin site's towns (0.39.1, {@link RuinTowns}): how one half of a road finds its way over the
 * land, from the edge of its town to where it meets the other half, halfway to the next town. The roads card's first
 * option: a worn road that bends round hills and water rather than over them. A road is routed over a lattice of points
 * {@link #STEP} blocks apart, the cheapest way by length and climb (the steepest climbs are no way at all, nor is water,
 * a cave's mouth or a ruin), then straightened where a straight line goes as well, and set swaying gently from side to
 * side, as a road worn by feet and carts does. No Minecraft here.
 */
public final class RuinRoads {
    private RuinRoads() {}

    /** The lattice's spacing in blocks. */
    public static final int STEP = 4;
    /** The most lattice points looked at for one half (past that the road goes as far as it got). */
    static final int MAX_POINTS = 12000;
    /** The most a road climbs over one lattice step; and the climbs that cost more. */
    static final int MAX_CLIMB = 4;
    /** A road's half-width in blocks: three blocks wide. */
    public static final double HALF_WIDTH = 1.5;
    /** The longest straight piece a road is cut into. */
    public static final int PIECE = 12;

    /** Where a road may run: the ground there, or {@link Integer#MIN_VALUE} where it may not. */
    @FunctionalInterface
    public interface Way {
        int ground(int x, int z);
    }

    /**
     * The meeting point of a road's two halves, as both ends find it: the road's middle where a road may run there, else
     * the first point that may on rings round it (in an order from the road's seed), within {@code box} of both towns'
     * middles; the middle itself when none may.
     */
    public static int[] meeting(int mx, int mz, long seed, Way way, int ax, int az, int bx, int bz, int box) {
        if (way.ground(mx, mz) != Integer.MIN_VALUE) return new int[]{mx, mz};
        double a0 = Hashing.unit(Hashing.mix(seed, 0x4D454554L, mx, mz)) * Math.PI * 2;
        for (int rad = STEP; rad <= 28; rad += STEP)
            for (int k = 0; k < 16; k++) {
                double a = a0 + k * Math.PI / 8;
                int x = mx + (int) Math.round(Math.cos(a) * rad), z = mz + (int) Math.round(Math.sin(a) * rad);
                if (Math.abs(x - ax) > box || Math.abs(z - az) > box || Math.abs(x - bx) > box || Math.abs(z - bz) > box) continue;
                if (way.ground(x, z) != Integer.MIN_VALUE) return new int[]{x, z};
            }
        return new int[]{mx, mz};
    }

    /**
     * The cheapest way from (ax, az) to (bx, bz) over the lattice, as points from a to b, or to the point nearest b
     * that could be reached when b cannot be; null when a road may not start at a.
     */
    public static List<int[]> route(int ax, int az, int bx, int bz, Way way, int minX, int minZ, int maxX, int maxZ) {
        if (way.ground(ax, az) == Integer.MIN_VALUE || ax < minX || ax > maxX || az < minZ || az > maxZ) return null;
        // the lattice is laid from a, so a is a point of it, and kept inside the box
        int oi = Math.floorDiv(ax - minX, STEP), oj = Math.floorDiv(az - minZ, STEP);
        int ni = oi + Math.floorDiv(maxX - ax, STEP) + 1, nj = oj + Math.floorDiv(maxZ - az, STEP) + 1;
        int x0 = ax, z0 = az;
        int n = ni * nj;
        int[] ground = new int[n];
        Arrays.fill(ground, Integer.MAX_VALUE);
        double[] cost = new double[n];
        Arrays.fill(cost, Double.MAX_VALUE);
        int[] from = new int[n];
        boolean[] done = new boolean[n];
        PriorityQueue<double[]> open = new PriorityQueue<>((p, q) -> p[0] != q[0] ? Double.compare(p[0], q[0]) : Double.compare(p[1], q[1]));
        int start = oi * nj + oj;
        ground[start] = way.ground(ax, az);
        cost[start] = 0;
        from[start] = -1;
        open.add(new double[]{Math.hypot(bx - ax, bz - az), start});
        int best = start, seen = 0;
        double bestLeft = Math.hypot(bx - ax, bz - az);
        int goal = -1;
        while (!open.isEmpty() && seen < MAX_POINTS) {
            double[] top = open.poll();
            int at = (int) top[1];
            if (done[at]) continue;
            done[at] = true;
            seen++;
            int i = at / nj, j = at % nj;
            int x = x0 + (i - oi) * STEP, z = z0 + (j - oj) * STEP;
            double left = Math.hypot(bx - x, bz - z);
            if (left < bestLeft) { bestLeft = left; best = at; }
            if (left <= STEP * 0.75) { goal = at; break; }
            for (int di = -1; di <= 1; di++)
                for (int dj = -1; dj <= 1; dj++) {
                    if (di == 0 && dj == 0) continue;
                    int i2 = i + di, j2 = j + dj;
                    if (i2 < 0 || j2 < 0 || i2 >= ni || j2 >= nj) continue;
                    int to = i2 * nj + j2;
                    if (done[to]) continue;
                    int x2 = x0 + (i2 - oi) * STEP, z2 = z0 + (j2 - oj) * STEP;
                    if (ground[to] == Integer.MAX_VALUE) ground[to] = way.ground(x2, z2);
                    if (ground[to] == Integer.MIN_VALUE) continue;
                    int climb = Math.abs(ground[to] - ground[at]);
                    if (climb > MAX_CLIMB || !between(x, z, x2, z2, way)) continue;
                    double step = (di != 0 && dj != 0 ? 1.4142 : 1.0) * STEP;
                    double c = cost[at] + step + climbCost(climb);
                    if (c >= cost[to]) continue;
                    cost[to] = c;
                    from[to] = at;
                    open.add(new double[]{c + Math.hypot(bx - x2, bz - z2), to});
                }
        }
        int end = goal >= 0 ? goal : best;
        List<int[]> pts = new ArrayList<>();
        for (int at = end; at >= 0; at = from[at]) {
            int i = at / nj, j = at % nj;
            pts.add(new int[]{x0 + (i - oi) * STEP, z0 + (j - oj) * STEP});
        }
        java.util.Collections.reverse(pts);
        if (goal >= 0 && way.ground(bx, bz) != Integer.MIN_VALUE) {
            int[] last = pts.get(pts.size() - 1);
            if (last[0] != bx || last[1] != bz) pts.add(new int[]{bx, bz});
        }
        return pts;
    }

    /** Whether the land between two neighbouring lattice points takes a road too (a lake's edge can cut the line between two dry points). */
    static boolean between(int ax, int az, int bx, int bz, Way way) {
        for (int q = 1; q <= 3; q++) {
            double t = q / 4.0;
            if (way.ground((int) Math.round(ax + (bx - ax) * t), (int) Math.round(az + (bz - az) * t)) == Integer.MIN_VALUE) return false;
        }
        return true;
    }

    /** What a climb over one lattice step adds to its cost. */
    static double climbCost(int climb) {
        return switch (climb) {
            case 0, 1 -> 0;
            case 2 -> 2;
            case 3 -> 6;
            default -> 14;
        };
    }

    /**
     * The route straightened: from each point on, the furthest point (up to {@code longest} blocks on) that a straight
     * line reaches over ground a road may take, climbing no more than a block in two.
     */
    public static List<int[]> straighten(List<int[]> pts, Way way, int longest) {
        if (pts.size() <= 2) return pts;
        List<int[]> out = new ArrayList<>();
        int i = 0;
        out.add(pts.get(0));
        while (i < pts.size() - 1) {
            int j = i + 1;
            for (int k = pts.size() - 1; k > i + 1; k--) {
                int[] a = pts.get(i), b = pts.get(k);
                if (Math.hypot(b[0] - a[0], b[1] - a[1]) > longest) continue;
                if (straight(a, b, way)) { j = k; break; }
            }
            out.add(pts.get(j));
            i = j;
        }
        return out;
    }

    /** Whether a straight line between two points runs over ground a road may take (asked at every block), nowhere climbing more than a block in two. */
    public static boolean straight(int[] a, int[] b, Way way) {
        double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
        int steps = Math.max(1, (int) Math.ceil(len));
        int prev = way.ground(a[0], a[1]), last = prev;
        if (prev == Integer.MIN_VALUE) return false;
        for (int s = 1; s <= steps; s++) {
            double t = s / (double) steps;
            int x = (int) Math.round(a[0] + (b[0] - a[0]) * t), z = (int) Math.round(a[1] + (b[1] - a[1]) * t);
            int g = way.ground(x, z);
            if (g == Integer.MIN_VALUE) return false;
            // no more than a block in two: checked over each two blocks
            if (s % 2 == 0) {
                if (Math.abs(g - last) > 1) return false;
                last = g;
            }
            if (Math.abs(g - prev) > 1) return false;
            prev = g;
        }
        return true;
    }

    /**
     * The straightened route cut into pieces of about {@link #PIECE} blocks, its inner points swayed up to
     * {@code sway} blocks to the side by a smooth noise along it, where the land lets them; the two ends stay put.
     */
    public static List<int[]> sway(List<int[]> pts, long seed, double sway, Way way) {
        if (pts.size() < 2) return pts;
        List<int[]> out = new ArrayList<>();
        out.add(pts.get(0));
        Random r = new Random(seed);
        double phase = r.nextDouble() * 100;
        // the cut points along the line first, then each swayed where the way to it and on to the next cut point is clear
        List<int[]> cuts = new ArrayList<>();
        List<Double> at = new ArrayList<>();
        cuts.add(pts.get(0));
        at.add(0.0);
        double walked = 0;
        for (int s = 0; s + 1 < pts.size(); s++) {
            int[] a = pts.get(s), b = pts.get(s + 1);
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            int n = Math.max(1, (int) Math.round(len / PIECE));
            for (int c = 1; c <= n; c++) {
                double t = c / (double) n;
                cuts.add(c == n ? b : new int[]{(int) Math.round(a[0] + (b[0] - a[0]) * t), (int) Math.round(a[1] + (b[1] - a[1]) * t)});
                at.add(walked + len * t);
            }
            walked += len;
        }
        for (int i = 1; i < cuts.size(); i++) {
            int[] c = cuts.get(i);
            if (i == cuts.size() - 1) {
                out.add(c);
                break;
            }
            int[] prev = out.get(out.size() - 1), next = cuts.get(i + 1);
            double dx = next[0] - prev[0], dz = next[1] - prev[1], len = Math.hypot(dx, dz);
            double off = (smooth(at.get(i) / 37.0 + phase) - 0.5) * 2 * sway;
            int[] q = len > 0 ? new int[]{(int) Math.round(c[0] - dz / len * off), (int) Math.round(c[1] + dx / len * off)} : c;
            out.add(way.ground(q[0], q[1]) != Integer.MIN_VALUE && straight(prev, q, way) && straight(q, next, way) ? q : c);
        }
        return out;
    }

    /** A smooth value noise along a line, 0 to 1. */
    static double smooth(double t) {
        int i = (int) Math.floor(t);
        double f = t - i;
        f = f * f * (3 - 2 * f);
        double a = Hashing.unit(Hashing.mix(0x5357415954L, i, 0, 0)), b = Hashing.unit(Hashing.mix(0x5357415954L, i + 1, 0, 0));
        return a + (b - a) * f;
    }

    /** The length of a line of points. */
    public static double length(List<int[]> pts) {
        double len = 0;
        for (int i = 0; i + 1 < pts.size(); i++) len += Math.hypot(pts.get(i + 1)[0] - pts.get(i)[0], pts.get(i + 1)[1] - pts.get(i)[1]);
        return len;
    }

    /** The point {@code t} blocks along a line of points, and the way it runs there (dx, dz). */
    public static double[] along(List<int[]> pts, double t) {
        for (int i = 0; i + 1 < pts.size(); i++) {
            int[] a = pts.get(i), b = pts.get(i + 1);
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            if (t <= len || i + 2 == pts.size()) {
                double f = len <= 0 ? 0 : Math.min(1, t / len);
                return new double[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, len <= 0 ? 1 : (b[0] - a[0]) / len, len <= 0 ? 0 : (b[1] - a[1]) / len};
            }
            t -= len;
        }
        int[] p = pts.get(pts.size() - 1);
        return new double[]{p[0], p[1], 1, 0};
    }
}
