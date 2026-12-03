package com.explorationremix.creature.bat;

import com.explorationremix.creature.bat.FleeRoute.Air;
import com.explorationremix.creature.bat.FleeRoute.Point;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/**
 * A colony's way out to the evening sky (0.25.7, Taran's card: "roosts near a mouth stream out into the evening sky and
 * come home by morning: a stream of bats shows you a way in"), planned from its home roost, as plain numbers so it can
 * be tested without a world.
 *
 * <p>The way is searched for through the cave's open air on a lattice of {@link #STEP} blocks (as {@link FleeRoute}'s,
 * through air with room for a stream: at most three of a point's six faces shut), the point least far flown plus least
 * deep under the ground's surface first, so the search climbs toward the sky; the way found is flown along the middle
 * of the passage, between its floor and its roof. It ends at the first point with nothing
 * over it but sky (at or over the ground's top there: the cave's mouth) and is at most {@link #REACH} blocks long; a
 * roost further than that from a mouth has none, and its colony stays in at night. From the mouth the way goes on up
 * into the open sky, out across the land to {@link #OUT}'s last distance, the way the bats came out of the mouth or the
 * nearest way round to it that keeps lowest over the land: each point and the straight way between it and the next never
 * nearer the land's top (trees and all) than {@link #CLEAR}, climbing straight up out of the mouth first where the way
 * across cannot start from it.
 */
public final class MouthRoute {
    private MouthRoute() {}

    /** The land: the height of the first open block over a column's highest solid block (the world's heightmap). */
    @FunctionalInterface
    public interface Ground {
        int top(int x, int z);
    }

    /** The lattice's step (blocks). */
    public static final int STEP = FleeRoute.STEP;
    /** The way through the cave to its mouth is at most this long (blocks flown): "roosts near a mouth". */
    public static final double REACH = 64.0;
    /** Points taken up at most (each looks at its 26 neighbours). */
    public static final int LOOKS = 4000;
    /** What a block under the ground's surface counts for beside a block flown, in the order the search takes points up. */
    static final double DEPTH = 1.0;
    /** Across the sky: points this far out from the mouth (across the land), this far over it to begin with and rising this much a block. */
    static final double[] OUT = {5.0, 12.0, 20.0, 30.0, 42.0, 56.0};
    static final double LIFT = 3.0, RISE = 0.45;
    /** Points across the sky keep at least this far over the land's top under them. */
    static final double CLEAR = 5.0;
    /** The ways round tried across the sky (degrees off the way the bats came out), and what each degree off costs. */
    static final int[] TURNS = {0, 45, -45, 90, -90, 135, -135, 180};
    static final double TURN_COST = 0.05, SHORT_COST = 12.0;
    /** What climbing straight up out of the mouth first costs (where the way across cannot start from the mouth itself). */
    static final double CLIMB_COST = 4.0;
    /** Through the cave the way keeps to the middle of the open air between floor and roof, looked at this far down and up. */
    static final int SPAN = 8;

    /**
     * A way from a roost to the sky: {@code points} from the first step off the roost, out through the cave's mouth
     * (index {@code mouth}: the first with open sky over it), and on up across the sky (the last its end); {@code cave}
     * the blocks flown from the roost to the mouth.
     */
    public record Way(List<Point> points, int mouth, double cave) {
        public Point exit() { return points.get(mouth); }
        public Point end() { return points.get(points.size() - 1); }
    }

    private record Node(int x, int y, int z, @Nullable Node parent, double flown, double order) {}

    /**
     * Where a colony home from the night starts back along its way {@code points} (its mouth at {@code mouth}): the
     * furthest point out from the mouth across the sky up to which every point {@code runs} (the world is running there:
     * past every player's simulation distance a colony put there would wait frozen in the sky, its bats milling, 0.34.4);
     * -1 when not even its mouth does.
     */
    public static <T> int furthestRunning(List<T> points, int mouth, Predicate<T> runs) {
        if (mouth < 0 || mouth >= points.size() || !runs.test(points.get(mouth))) return -1;
        int k = mouth;
        while (k + 1 < points.size() && runs.test(points.get(k + 1))) k++;
        return k;
    }

    /** The way from {@code roost} out to the sky, or null when no mouth is within {@link #REACH} of it through the cave. */
    @Nullable
    public static Way plan(Air air, Ground ground, Point roost) {
        Map<Long, Boolean> opens = new HashMap<>();
        Map<Long, Integer> tops = new HashMap<>();
        int[] s = FleeRoute.startCell(air, opens, roost);
        if (s == null) return null;
        PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(Node::order));
        Map<Long, Double> flown = new HashMap<>();
        queue.add(new Node(s[0], s[1], s[2], null, 0.0, DEPTH * depth(ground, tops, s[0], s[1], s[2])));
        flown.put(FleeRoute.key(s[0], s[1], s[2]), 0.0);
        int looks = 0;
        while (!queue.isEmpty() && looks < LOOKS) {
            Node n = queue.poll();
            Double best = flown.get(FleeRoute.key(n.x, n.y, n.z));
            if (best != null && best < n.flown - 1.0E-9) continue;          // reached a shorter way since
            looks++;
            if (depth(ground, tops, n.x, n.y, n.z) <= 0) return way(air, ground, tops, n);
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        double g = n.flown + STEP * Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (g > REACH) continue;
                        int x = n.x + dx * STEP, y = n.y + dy * STEP, z = n.z + dz * STEP;
                        long k = FleeRoute.key(x, y, z);
                        Double old = flown.get(k);
                        if (old != null && old <= g + 1.0E-9) continue;
                        // the block between open (a corner cut only through open air), and room round the point for a stream
                        if (!FleeRoute.open(air, opens, n.x + dx, n.y + dy, n.z + dz)) continue;
                        if ((dx != 0 ? 1 : 0) + (dy != 0 ? 1 : 0) + (dz != 0 ? 1 : 0) > 1 && !cornersOpen(air, opens, n, dx, dy, dz)) continue;
                        if (!FleeRoute.roomy(air, opens, x, y, z)) continue;
                        flown.put(k, g);
                        queue.add(new Node(x, y, z, n, g, g + DEPTH * depth(ground, tops, x, y, z)));
                    }
        }
        return null;
    }

    /** A diagonal step: of the blocks beside the one it passes through (one axis back each), at least one open. */
    private static boolean cornersOpen(Air air, Map<Long, Boolean> opens, Node n, int dx, int dy, int dz) {
        int mx = n.x + dx, my = n.y + dy, mz = n.z + dz;
        return (dx != 0 && FleeRoute.open(air, opens, mx - dx, my, mz)) || (dy != 0 && FleeRoute.open(air, opens, mx, my - dy, mz))
                || (dz != 0 && FleeRoute.open(air, opens, mx, my, mz - dz));
    }

    /** How far under the land's top a block lies (0 or less: open sky over it). */
    private static int depth(Ground ground, Map<Long, Integer> tops, int x, int y, int z) {
        return tops.computeIfAbsent(FleeRoute.key(x, 0, z), k -> ground.top(x, z)) - y;
    }

    /** The points from the first step to the mouth {@code exit}, then on across the sky. */
    private static Way way(Air air, Ground ground, Map<Long, Integer> tops, Node exit) {
        List<Point> cave = new ArrayList<>();
        for (Node n = exit; n.parent != null; n = n.parent) cave.add(centre(n));
        Collections.reverse(cave);
        Point e = centre(exit);
        if (cave.isEmpty()) cave.add(e);           // the roost's own block is under open sky
        midway(air, centre(root(exit)), cave);
        // the way the bats came out: from a few points back to the mouth, across the land
        Point back = cave.size() > 3 ? cave.get(cave.size() - 4) : exit.parent != null ? centre(root(exit)) : e;
        double hx = e.x() - back.x(), hz = e.z() - back.z();
        boolean known = hx * hx + hz * hz > 0.25;
        double base = known ? Math.atan2(hz, hx) : 0.0;
        List<Point> bestSky = List.of();
        double bestScore = Double.MAX_VALUE;
        for (int turn : TURNS) {
            double a = base + Math.toRadians(turn), cx = Math.cos(a), cz = Math.sin(a);
            // each point over the land's top (and its trees) all the way to the points before and after it, so the straight
            // way between two points keeps clear of it as well (the first from half way out of the mouth: the mouth's own
            // lip is under it); never lower than the point before
            double[] y = new double[OUT.length];
            double raised = 0.0;
            for (int i = 0; i < OUT.length; i++) {
                double from = i == 0 ? OUT[0] * 0.5 : OUT[i - 1], to = i + 1 < OUT.length ? OUT[i + 1] : OUT[i];
                double over = topAlong(ground, tops, e, cx, cz, from, to) + CLEAR;
                double want = Math.max(e.y() + LIFT + OUT[i] * RISE, i == 0 ? e.y() : y[i - 1]);
                y[i] = Math.max(want, over);
                raised += Math.max(0.0, over - want);
            }
            List<Point> sky = new ArrayList<>();
            boolean climbed = false;
            Point last = e;
            for (int i = 0; i < OUT.length; i++) {
                Point p = new Point(e.x() + cx * OUT[i], y[i], e.z() + cz * OUT[i]);
                if (!clearBetween(air, last, p)) {
                    // out of the mouth: straight up first (open sky over it all the way), then across
                    Point up = new Point(e.x(), y[i], e.z());
                    if (i > 0 || !clearBetween(air, e, up) || !clearBetween(air, up, p)) break;
                    sky.add(up);
                    climbed = true;
                }
                sky.add(p);
                last = p;
            }
            int across = sky.size() - (climbed ? 1 : 0);
            double score = raised + (climbed ? CLIMB_COST : 0.0) + (known ? Math.abs(turn) * TURN_COST : 0.0) + (OUT.length - across) * SHORT_COST;
            if (score < bestScore) { bestScore = score; bestSky = sky; }
        }
        List<Point> points = new ArrayList<>(cave);
        int mouth = points.size() - 1;
        points.addAll(bestSky);
        return new Way(points, mouth, exit.flown);
    }

    /**
     * Each point of the way through the cave (not its mouth) moved down or up to the middle of the open air between the
     * floor and the roof under and over it ({@link #SPAN} each way at most), as a stream flies: the search climbs to the
     * roof, but a stream skimming it is out of reach of all below. A point is left where it was where the straight way
     * to the point before or after it would cut through rock.
     */
    private static void midway(Air air, Point start, List<Point> cave) {
        for (int i = 0; i < cave.size() - 1; i++) {
            Point p = cave.get(i);
            int x = (int) Math.floor(p.x()), y = (int) Math.floor(p.y()), z = (int) Math.floor(p.z());
            int down = 0, up = 0;
            while (down < SPAN && air.open(x, y - down - 1, z)) down++;
            while (up < SPAN && air.open(x, y + up + 1, z)) up++;
            Point m = new Point(p.x(), (y - down + y + up + 1) / 2.0, p.z());
            if (clearBetween(air, i == 0 ? start : cave.get(i - 1), m) && clearBetween(air, m, cave.get(i + 1))) cave.set(i, m);
        }
    }

    /**
     * The highest top of the land (trees and all) under the way across the sky from {@code from} to {@code to} blocks
     * out of the mouth {@code e} in the direction ({@code cx}, {@code cz}), and a block either side of it.
     */
    private static int topAlong(Ground ground, Map<Long, Integer> tops, Point e, double cx, double cz, double from, double to) {
        int top = Integer.MIN_VALUE;
        for (double d = from; d <= to + 1.0E-9; d += 0.5)
            for (int side = -1; side <= 1; side++) {
                int fx = (int) Math.floor(e.x() + cx * d - cz * side), fz = (int) Math.floor(e.z() + cz * d + cx * side);
                top = Math.max(top, tops.computeIfAbsent(FleeRoute.key(fx, 0, fz), k -> ground.top(fx, fz)));
            }
        return top;
    }

    /** Open air all the way along the straight line from {@code a} to {@code b} (looked at every half block). */
    static boolean clearBetween(Air air, Point a, Point b) {
        double dx = b.x() - a.x(), dy = b.y() - a.y(), dz = b.z() - a.z();
        int n = Math.max(1, (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / 0.5));
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n;
            if (!air.open((int) Math.floor(a.x() + dx * t), (int) Math.floor(a.y() + dy * t), (int) Math.floor(a.z() + dz * t))) return false;
        }
        return true;
    }

    private static Node root(Node n) {
        while (n.parent != null) n = n.parent;
        return n;
    }

    private static Point centre(Node n) {
        return new Point(n.x + 0.5, n.y + 0.5, n.z + 0.5);
    }
}
