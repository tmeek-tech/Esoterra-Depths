package com.explorationremix.creature.bat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * A startled colony's way out through its cave, planned as it goes up (0.25.3), as plain numbers so it can be tested
 * without a world.
 *
 * <p>Most colonies hang at the high edge of their cave, where the ceiling meets a wall, and a Mossback comes at them
 * across the floor from the middle of the cave: straight away from it is rock, and a colony that only ever flew away
 * hop by hop went a few blocks into the nearest pocket and circled there. So the way is searched for through the open
 * air, on a lattice of {@link #STEP} blocks, the most promising point first: the furthest from where the colony went
 * up and from the threat, across the floor, and not much lower than it set off ({@link #FROM_THREAT}, {@link #LOWER}).
 * The search ends at the first point {@code goal} blocks from where it went up. It keeps to a band round the height it
 * set off at, never nearer the threat across the floor than {@link #KEEP_OFF} (or than it was, less a block), only
 * through air with room for a stream of bats (at most three of a point's six faces shut), and takes up at most
 * {@link #LOOKS} points. When no point is that far, the way goes to the furthest it can get; there is none at all when
 * that is under {@link #SHORTEST}.
 */
public final class FleeRoute {
    private FleeRoute() {}

    /** The cave as the search sees it: is this block open (loaded, no collision, no fluid)? */
    @FunctionalInterface
    public interface Air {
        boolean open(int x, int y, int z);
    }

    public record Point(double x, double y, double z) {}

    /** The lattice's step (blocks): a passage narrower than this may be missed, which suits a stream of forty bats. */
    public static final int STEP = 2;
    /** The band it keeps to: this many blocks under the height it set off at, and over. */
    public static final int BELOW = 12, ABOVE = 6;
    /** Never further than this from where it went up, across the floor (a little past the longest flight). */
    public static final double REACH = 46.0;
    /** Never nearer the threat across the floor than this (or than it was when it set off, less a block). */
    public static final double KEEP_OFF = 8.0;
    /** Points taken up, at most (each looks at its six neighbours). */
    public static final int LOOKS = 3000;
    /** A way out that ends nearer than this to where it went up is none: the colony circles where it is. */
    public static final double SHORTEST = 6.0;
    /** How much getting further from the threat counts beside getting further from where it went up; what a block lower costs. */
    static final double FROM_THREAT = 0.5, LOWER = 0.25;

    private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};

    private record Node(int x, int y, int z, Node parent, double far, double score) {}

    /**
     * The way out from {@code start}, for a colony that went up at {@code wentUp}, away from {@code threat}: the
     * centres of the lattice points to fly through, the first a step from where it is, the last the end of its flight.
     * Empty when there is no way out worth flying.
     */
    public static List<Point> plan(Air air, Point start, Point wentUp, Point threat, double goal) {
        Map<Long, Boolean> opens = new HashMap<>();
        int[] s = startCell(air, opens, start);
        if (s == null) return List.of();
        double keep = Math.min(KEEP_OFF, flat(s[0] + 0.5, s[2] + 0.5, threat) - 1.0);
        int top = s[1] + ABOVE, bottom = s[1] - BELOW;
        PriorityQueue<Node> queue = new PriorityQueue<>((a, b) -> Double.compare(b.score, a.score));
        Map<Long, Node> seen = new HashMap<>();
        Node first = node(s[0], s[1], s[2], null, s[1], wentUp, threat);
        queue.add(first);
        seen.put(key(s[0], s[1], s[2]), first);
        Node best = first;
        for (int looks = 0; looks < LOOKS && !queue.isEmpty(); looks++) {
            Node n = queue.poll();
            if (n.far >= goal) return way(n);
            if (n.far > best.far) best = n;
            for (int[] f : FACES) {
                int x = n.x + f[0] * STEP, y = n.y + f[1] * STEP, z = n.z + f[2] * STEP;
                if (y > top || y < bottom || !between(air, opens, n, f)) continue;   // rock between: it may yet be reached another way
                long k = key(x, y, z);
                if (seen.containsKey(k)) continue;
                Node m = flat(x + 0.5, z + 0.5, wentUp) <= REACH && flat(x + 0.5, z + 0.5, threat) >= keep && roomy(air, opens, x, y, z)
                        ? node(x, y, z, n, s[1], wentUp, threat) : null;
                seen.put(k, m);
                if (m != null) queue.add(m);
            }
        }
        return best.far >= SHORTEST ? way(best) : List.of();
    }

    private static Node node(int x, int y, int z, Node parent, int startY, Point wentUp, Point threat) {
        double far = flat(x + 0.5, z + 0.5, wentUp);
        return new Node(x, y, z, parent, far, far + FROM_THREAT * flat(x + 0.5, z + 0.5, threat) - LOWER * Math.max(0, startY - y));
    }

    /** The points from the first step to {@code end}. */
    private static List<Point> way(Node end) {
        List<Point> out = new ArrayList<>();
        for (Node n = end; n.parent != null; n = n.parent) out.add(new Point(n.x + 0.5, n.y + 0.5, n.z + 0.5));
        Collections.reverse(out);
        return out;
    }

    /** The block {@code start} is in if it has room round it, else the roomiest next to it; null when shut in. */
    private static int[] startCell(Air air, Map<Long, Boolean> opens, Point start) {
        int x0 = floor(start.x()), y0 = floor(start.y()), z0 = floor(start.z());
        if (roomy(air, opens, x0, y0, z0)) return new int[]{x0, y0, z0};
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (roomy(air, opens, x0 + dx, y0 + dy, z0 + dz)) return new int[]{x0 + dx, y0 + dy, z0 + dz};
        return null;
    }

    private static boolean between(Air air, Map<Long, Boolean> opens, Node n, int[] f) {
        for (int i = 1; i < STEP; i++) if (!open(air, opens, n.x + f[0] * i, n.y + f[1] * i, n.z + f[2] * i)) return false;
        return true;
    }

    /** Open, with at most three of its six faces shut (as the colony's own {@code roomy}). */
    static boolean roomy(Air air, Map<Long, Boolean> opens, int x, int y, int z) {
        if (!open(air, opens, x, y, z)) return false;
        int shut = 0;
        for (int[] f : FACES) if (!open(air, opens, x + f[0], y + f[1], z + f[2]) && ++shut > 3) return false;
        return true;
    }

    private static boolean open(Air air, Map<Long, Boolean> opens, int x, int y, int z) {
        return opens.computeIfAbsent(key(x, y, z), k -> air.open(x, y, z));
    }

    static double flat(double x, double z, Point p) {
        return Math.sqrt((x - p.x()) * (x - p.x()) + (z - p.z()) * (z - p.z()));
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }
}
