package com.explorationremix.creature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The giant Skein's rounds about its rift (0.38.5, Taran's ask of 4 Dec 2026: "keep the giant Skein from turning 180
 * degrees so it moves around the whole cave"), as plain numbers the entity works with and the tests check.
 *
 * <p>A Deep Blue Rift winds down in switchbacks, and its legs run together into one great hall, so its rounds follow the
 * hall's own wall, not the rift's centre line: each leg goes on along the wall at about its height, the rock always on
 * the same side of it ({@link #alongWall}), so leg after leg it goes round the whole hall, along one wall, round the
 * bends, over to the far wall at an end and back along that. The side it keeps the rock on is chosen as it sets out, the
 * way round that goes on the way it already heads ({@link #onward}), and kept: each leg sets off from the wall on that
 * side of it ({@link #wallOnSide}), never from a rock on its other side, nor from a rock standing free in the hall
 * ({@link #island}: round that it would come back the way it went), so it never turns back. Where the wall ahead
 * comes back by itself across a narrow end (or a
 * pocket) it crosses over to the far side there ({@link #leg}), so it never turns round tighter than {@link #CROSS}
 * across; its head turns no tighter than a circle {@link #RADIUS} round as it goes ({@code GiantCrawl#step}), and a node
 * inside that circle is let pass ({@link #insideTurn}), so its thirty-block body follows in broad arcs and its head
 * never folds back alongside it.
 *
 * <p>The wall is seen at one height as open columns and rock ({@link Open}); no game classes, so it can be tested on
 * its own.
 */
public final class GiantRounds {
    private GiantRounds() {}

    /** The narrowest circle its head turns in on its rounds (radius, blocks): Taran's card, about 8 blocks across. */
    public static final double RADIUS = 4.0;
    /** How far from where it is (blocks, either way across) it looks for the wall at a leg's height. */
    public static final int REACH = 12;
    /** How far on along the wall it looks ahead (blocks along it) for where the wall comes back by itself. */
    public static final double AHEAD = 90.0;
    /**
     * Where the wall ahead comes back by itself closer than this (blocks, straight across open ground: a narrow end of
     * the hall, or a pocket in its wall), it crosses there to the far side rather than go round: its turns round at the
     * ends are never narrower than this.
     */
    public static final double CROSS = 20.0;

    /** One height of its rift as its rounds see it: whether column (x, z) is open there (no wall). */
    @FunctionalInterface
    public interface Open {
        boolean at(int x, int z);
    }

    /** The eight ways round a column, clockwise seen from above with north up: east, south-east, south, and so on. */
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1}, DZ = {0, 1, 1, 1, 0, -1, -1, -1};

    /** How far back the way it heads (blocks) a way over a bridge may take it at any point and still lead on. */
    public static final double BACK = 6.0;

    /**
     * Whether a way over a bridge (its points {x, z} in order) from (x, z) leads on the way it heads {@code (hx, hz)}:
     * none of it more than {@link #BACK} blocks back that way, so it crosses its rift's hall on its rounds, never back
     * along it (in a switchback rift a bridge, or the ledge path's crossing, may run any way). True with no heading.
     */
    public static boolean leadsOn(double[][] way, double x, double z, double hx, double hz) {
        double h = Math.sqrt(hx * hx + hz * hz);
        if (h < 1.0E-6) return true;
        for (double[] p : way) if (((p[0] - x) * hx + (p[1] - z) * hz) / h < -BACK) return false;
        return true;
    }

    /**
     * The wall on round from about (x, z): the open columns along the rock, one after the next round the open ground's
     * edge (its Moore-neighbour trace), the rock on {@code side} of the way it goes (1 its right, -1 its left, looking
     * along it from above), for {@code ahead} blocks along it or till it comes back round to where it began. With a
     * heading {@code (hx, hz)} it starts from the wall on that side of it ({@link #wallOnSide}): never a rock on its other
     * side (the far wall where the rift narrows, a fin), which kept on that side would take it back the way it came.
     * In rock at that height (its wall leans over it there), or with no heading, it starts from the open column by the
     * rock nearest (x, z), on the rock most on that side of it. A rock standing free in the open ({@link #island}) is
     * never its wall: it looks on past it. Each point is a column's middle {x, z}. Null where no wall is found near,
     * within {@link #REACH}.
     */
    public static double[][] alongWall(Open open, double x, double z, double hx, double hz, int side, double ahead) {
        // where it starts: the open column by the wall, and the rock it keeps on its side there. A rock standing free in
        // its rift's hall at that height (a pillar, the top of a ridge between two of its trenches) is no wall to it:
        // kept on its side, it would take it all the way round that and back the way it came; so it looks on past it, as
        // if open there, for the hall's own wall
        int[] c = start(open, x, z, hx, hz, side);
        for (int t = 0; c != null; t++) {
            Ring isl = island(open, c, side);
            if (isl == null) break;
            if (t == 3) return null;
            Open was = open;
            open = (px, pz) -> was.at(px, pz) || isl.holds(px, pz);
            c = start(open, x, z, hx, hz, side);
        }
        if (c == null) return null;
        int[] at = {c[0], c[1], dirOf(c[2] - c[0], c[3] - c[1])};
        List<double[]> out = new ArrayList<>();
        out.add(new double[]{at[0] + 0.5, at[1] + 0.5});
        int sx = at[0], sz = at[1], sbk = at[2];
        double walked = 0.0;
        int most = (int) Math.ceil(ahead * 1.5) + 16;
        for (int step = 0; step < most && walked < ahead; step++) {
            double d = step(open, at, side);
            if (d < 0.0) break;
            walked += d;
            out.add(new double[]{at[0] + 0.5, at[1] + 0.5});
            if (at[0] == sx && at[1] == sz && at[2] == sbk) break;
        }
        return out.toArray(new double[0][]);
    }

    /**
     * Where a trace along the wall from about (x, z) starts ({@link #alongWall}): {the open column by the wall, the rock
     * by it it keeps on its side}, as {x, z, rock x, rock z}; null with none near. With a heading, on the wall on that
     * side of it ({@link #wallOnSide}); in rock at that height (its wall leans over it there), or with no heading, by the
     * rock nearest (x, z), on the rock most on that side of it.
     */
    private static int[] start(Open open, double x, double z, double hx, double hz, int side) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        if (hx * hx + hz * hz > 1.0E-12 && open.at(x0, z0)) return wallOnSide(open, x, z, hx, hz, side);
        int[] c = edgeNear(open, x0, z0);
        if (c == null) return null;
        // the rock by it to start from: the one most on the side the rock should be (side * its right, (-hz, hx))
        double wx = -hz * side, wz = hx * side, best = -Double.MAX_VALUE;
        int bk = -1;
        for (int k = 0; k < 8; k++) {
            if (open.at(c[0] + DX[k], c[1] + DZ[k])) continue;
            double d = (DX[k] * wx + DZ[k] * wz) / ((k & 1) == 0 ? 1.0 : Math.sqrt(2.0));
            if (d > best) { best = d; bk = k; }
        }
        return bk < 0 ? null : new int[]{c[0], c[1], c[0] + DX[bk], c[1] + DZ[bk]};
    }

    /**
     * One step of a trace round the rock: from open column {at[0], at[1]} with the rock it keeps on its side the way
     * {@code at[2]} from it (one of the eight ways, {@link #DX}), on to the next open column round from the rock, turning
     * away from it (the rock on its right: anticlockwise), {@code at} set to that and the rock by it. The step's length,
     * or -1 where it is shut in.
     */
    private static double step(Open open, int[] at, int side) {
        int cx = at[0], cz = at[1], bk = at[2], i = 1;
        while (i < 8 && !open.at(cx + DX[Math.floorMod(bk - side * i, 8)], cz + DZ[Math.floorMod(bk - side * i, 8)])) i++;
        if (i == 8) return -1.0;
        int k = Math.floorMod(bk - side * i, 8), kb = Math.floorMod(bk - side * (i - 1), 8);
        int rx = cx + DX[kb], rz = cz + DZ[kb];
        at[0] = cx + DX[k];
        at[1] = cz + DZ[k];
        at[2] = dirOf(rx - at[0], rz - at[1]);
        return (k & 1) == 0 ? 1.0 : Math.sqrt(2.0);
    }

    /**
     * How far round (blocks along it) it goes about a rock on its side to see whether that stands free in its rift's hall
     * at that height (a pillar, the top of a ridge between two of its trenches): one it comes all the way round within
     * this is no wall to it. Bigger, it is as good as a wall: round it is a long way round its hall.
     */
    public static final double ISLAND = 360.0;

    /**
     * The way all round the rock at {c[2], c[3]} by open column {c[0], c[1]}, the rock on {@code side}, where that rock
     * stands free in the open: it comes all the way round it within {@link #ISLAND} blocks, the rock inside the round,
     * not the open (all the way round the inside of a small hall, or of a room shut in at that height, the open is).
     * Null where it is a wall.
     */
    static Ring island(Open open, int[] c, int side) {
        int[] at = {c[0], c[1], dirOf(c[2] - c[0], c[3] - c[1])};
        Map<Integer, Integer> seen = new HashMap<>();
        List<int[]> round = new ArrayList<>();
        int from = -1;
        for (double walked = 0.0; walked <= ISLAND; ) {
            int dx = at[0] - c[0], dz = at[1] - c[1];
            // (the same column and the rock the same way from it again: all the way round)
            Integer was = seen.putIfAbsent(((dx + 1024) * 2048 + dz + 1024) * 8 + at[2], round.size());
            if (was != null) { from = was; break; }
            round.add(new int[]{at[0], at[1]});
            double d = step(open, at, side);
            if (d < 0.0) return null;
            walked += d;
        }
        if (from < 0) return null;
        int n = round.size() - from;
        int[] xs = new int[n], zs = new int[n];
        long area2 = 0;
        for (int i = 0; i < n; i++) {
            int[] p = round.get(from + i), q = round.get(from + (i + 1) % n);
            xs[i] = p[0];
            zs[i] = p[1];
            area2 += (long) p[0] * q[1] - (long) q[0] * p[1];
        }
        // (seen from above with north up, round a rock on its right it goes clockwise, round the inside of a hall
        // anticlockwise: z runs south, so clockwise is the positive way round)
        return area2 * side > 0 ? new Ring(xs, zs) : null;
    }

    /** A round of open columns about a rock standing free ({@link #island}): which columns it holds inside. */
    static final class Ring {
        private final int[] xs, zs;
        private final int x0, x1, z0, z1;

        Ring(int[] xs, int[] zs) {
            this.xs = xs;
            this.zs = zs;
            int a = Integer.MAX_VALUE, b = Integer.MIN_VALUE, e = Integer.MAX_VALUE, f = Integer.MIN_VALUE;
            for (int i = 0; i < xs.length; i++) {
                a = Math.min(a, xs[i]);
                b = Math.max(b, xs[i]);
                e = Math.min(e, zs[i]);
                f = Math.max(f, zs[i]);
            }
            x0 = a;
            x1 = b;
            z0 = e;
            z1 = f;
        }

        /** Whether column (x, z) lies inside the round (its rock does; the round's own columns are open anyway). */
        boolean holds(int x, int z) {
            if (x <= x0 || x >= x1 || z <= z0 || z >= z1) return false;
            boolean in = false;
            for (int i = 0, j = xs.length - 1; i < xs.length; j = i++)
                if ((zs[i] > z) != (zs[j] > z)
                        && x < (double) (xs[j] - xs[i]) * (z - zs[i]) / (zs[j] - zs[i]) + xs[i]) in = !in;
            return in;
        }
    }

    /** The ways it looks out to its side for the wall there: straight out, and an eighth, a quarter, three eighths of a turn either way. */
    private static final double[] FAN = {0.0, Math.PI / 8, -Math.PI / 8, Math.PI / 4, -Math.PI / 4, 3 * Math.PI / 8, -3 * Math.PI / 8};

    /** How deep (blocks on past where it meets it) rock is a wall to it: shallower, a pillar or a thin fin, it looks on past. */
    static final double DEEP = 2.0;

    /**
     * The wall on {@code side} of a heading {@code (hx, hz)} from (x, z) (1 its right, -1 its left): the nearest rock
     * {@link #DEEP} or more deep looking out that side, straight out or up to three eighths of a turn either way, with the
     * open column before it within {@link #REACH}, as {x, z, rock x, rock z}. Null where there is none that side, or
     * where (x, z) is in rock.
     */
    public static int[] wallOnSide(Open open, double x, double z, double hx, double hz, int side) {
        double h = Math.sqrt(hx * hx + hz * hz);
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        if (h < 1.0E-6 || !open.at(x0, z0)) return null;
        double sx = -hz / h * side, sz = hx / h * side;
        int[] best = null;
        double bestT = Double.MAX_VALUE;
        for (double a : FAN) {
            double c = Math.cos(a), s = Math.sin(a), dx = sx * c - sz * s, dz = sx * s + sz * c;
            int px = x0, pz = z0;
            for (double t = 0.25; t <= REACH + 1.5 && t < bestT; t += 0.25) {
                int cx = (int) Math.floor(x + dx * t), cz = (int) Math.floor(z + dz * t);
                if (cx == px && cz == pz) continue;
                if (open.at(cx, cz)) { px = cx; pz = cz; continue; }
                if (!deep(open, x, z, dx, dz, t)) continue;
                double ox = px + 0.5 - x, oz = pz + 0.5 - z;
                if (ox * ox + oz * oz <= REACH * REACH) { best = new int[]{px, pz, cx, cz}; bestT = t; }
                break;
            }
        }
        return best;
    }

    /** Whether the rock met at {@code t} along the line from (x, z) the way (dx, dz) goes on {@link #DEEP} blocks past it. */
    private static boolean deep(Open open, double x, double z, double dx, double dz, double t) {
        for (double u = t + 0.25; u <= t + DEEP + 1.0E-9; u += 0.25)
            if (open.at((int) Math.floor(x + dx * u), (int) Math.floor(z + dz * u))) return false;
        return true;
    }

    /** The open column by the rock nearest (x, z) within {@link #REACH}; null with none. */
    private static int[] edgeNear(Open open, int x, int z) {
        int[] best = null;
        int bestD = Integer.MAX_VALUE;
        for (int r = 0; r <= REACH; r++) {
            if (best != null && bestD <= r * r) break;
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int d = dx * dx + dz * dz;
                    if (d >= bestD || d > REACH * REACH || !open.at(x + dx, z + dz)) continue;
                    for (int k = 0; k < 8; k++)
                        if (!open.at(x + dx + DX[k], z + dz + DZ[k])) {
                            best = new int[]{x + dx, z + dz};
                            bestD = d;
                            break;
                        }
                }
        }
        return best;
    }

    private static int dirOf(int dx, int dz) {
        for (int k = 0; k < 8; k++) if (DX[k] == dx && DZ[k] == dz) return k;
        return 0;
    }

    /**
     * Whether the wall {@code w} sets off back the way it heads {@code (hx, hz)} (its first few blocks against it). False
     * with no heading.
     */
    public static boolean goesBack(double[][] w, double hx, double hz) {
        return onward(w, hx, hz) < -0.3;
    }

    /**
     * How nearly the wall {@code w} sets off the way {@code (hx, hz)} (its first few blocks): 1 straight on, -1 straight
     * back, 0 square across it or with no heading.
     */
    public static double onward(double[][] w, double hx, double hz) {
        double h = Math.sqrt(hx * hx + hz * hz);
        if (w == null || w.length < 2 || h < 1.0E-6) return 0.0;
        int k = Math.min(w.length - 1, 5);
        double ex = w[k][0] - w[0][0], ez = w[k][1] - w[0][1], e = Math.sqrt(ex * ex + ez * ez);
        return e < 1.0E-6 ? 0.0 : (ex * hx + ez * hz) / (e * h);
    }

    /**
     * Where a leg {@code len} blocks long goes along the wall {@code w} (from {@link #alongWall}): {the point of w it
     * ends at, the point it crosses from, or -1}. It ends at the first point that far from the start, straight (or at the
     * wall's last point). But where the wall within the leg comes back by itself further on closer than {@link #CROSS}
     * across open ground ({@code open} all the way across), round a narrow end or a pocket, it crosses from there over
     * the way, to the point furthest on round that is that near (as wide a turn as a narrowing end allows, landing
     * towards its mouth, not by its tip), and the leg ends there.
     */
    public static int[] leg(double[][] w, double len, Open open) {
        int n = w.length, end = n - 1;
        for (int i = 1; i < n; i++)
            if (dist2(w[i], w[0]) >= len * len) { end = i; break; }
        double[] along = new double[n];
        for (int i = 1; i < n; i++) along[i] = along[i - 1] + Math.sqrt(dist2(w[i], w[i - 1]));
        // (along a straight wall, however rough, the way round between two points is never half as long again as the
        // straight line between them)
        double gap = 1.5 * CROSS;
        for (int i = 0; i <= end; i++) {
            int bestJ = -1;
            for (int j = n - 1; j > i && bestJ < 0; j--) {
                if (along[j] - along[i] < gap) break;
                if (dist2(w[i], w[j]) < CROSS * CROSS && clear(open, w[i], w[j])) bestJ = j;
            }
            if (bestJ >= 0) return new int[]{bestJ, i};
        }
        return new int[]{end, -1};
    }

    /**
     * Whether a crossing of the wall {@code w} from its point {@code i} to its point {@code j} (from {@link #leg}) turns
     * it round, over to the far wall of a narrow end: the wall runs on at j against the way it ran at i. Otherwise it
     * only cuts across the mouth of a pocket in its wall, and goes on the way it went.
     */
    public static boolean turnsRound(double[][] w, int i, int j) {
        double[] a = along(w, i), b = along(w, j);
        return a[0] * b[0] + a[1] * b[1] < -0.3;
    }

    /** The way the wall {@code w} runs at its point {@code k} (over a few points either side), unit or zero. */
    private static double[] along(double[][] w, int k) {
        int lo = Math.max(0, k - 3), hi = Math.min(w.length - 1, k + 3);
        double dx = w[hi][0] - w[lo][0], dz = w[hi][1] - w[lo][1], l = Math.sqrt(dx * dx + dz * dz);
        return l < 1.0E-9 ? new double[]{0.0, 0.0} : new double[]{dx / l, dz / l};
    }

    /** Whether the line from a to b runs over open columns all the way. */
    static boolean clear(Open open, double[] a, double[] b) {
        double dx = b[0] - a[0], dz = b[1] - a[1], l = Math.sqrt(dx * dx + dz * dz);
        int n = Math.max(1, (int) Math.ceil(l * 2.0));
        for (int k = 1; k < n; k++) {
            double t = (double) k / n;
            if (!open.at((int) Math.floor(a[0] + dx * t), (int) Math.floor(a[1] + dz * t))) return false;
        }
        return true;
    }

    private static double dist2(double[] a, double[] b) {
        return (a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]);
    }

    /**
     * Whether a node {@code d} blocks off at {@code sinBearing} (the sine of its angle from its heading, either side)
     * lies inside the circle it turns in ({@code radius}): it could only come to it by going round, so it lets it pass.
     */
    public static boolean insideTurn(double d, double sinBearing, double radius) {
        return radius > 0.0 && d < 2.0 * radius * Math.abs(sinBearing) - 0.25;
    }
}
