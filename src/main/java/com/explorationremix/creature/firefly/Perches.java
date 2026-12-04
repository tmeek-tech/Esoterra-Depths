package com.explorationremix.creature.firefly;

import java.util.List;

/**
 * Where a landed swarm's fireflies sit: on the real block faces round the swarm's landing anchor, spread out over the
 * patch instead of heaped on one spot. The client lists the faces near the anchor (floor, wall or ceiling, any that
 * face open air), {@link #face} turns each into a few points on it, and {@link #pick} chooses one point per firefly:
 * the one nearest the anchor first, then each next one as far from those already taken as it can be (up to
 * {@link #APART}), while staying near the anchor, so the swarm settles as a loose patch several blocks across: a bigger
 * swarm spreads wider ({@link #reach}), its fireflies as far apart as a small swarm's, not thicker.
 *
 * <p>Since 0.37.5 they sit {@link Flock#SPREAD} times as far apart as they did (about a block, where they sat half a
 * block apart), over a patch as much wider, as they fly (Taran: "Make firefly swarms more spread out"): a landed
 * swarm glimmers over the rock round its anchor rather than lying on it in one bright mat.
 *
 * <p>Plain numbers, no game classes, so it can be tested on its own.
 */
public final class Perches {
    /**
     * No firefly settles further from the anchor than {@link #reach}: at least this, and at most {@link #MAX_REACH}
     * (2.5 and 6 before 0.37.5, wider by {@link Flock#SPREAD}).
     */
    public static final double REACH = 2.5 * Flock.SPREAD, MAX_REACH = 6.0 * Flock.SPREAD;
    /**
     * A bigger swarm covers more faces: {@link #reach} leaves room for about this many fireflies to a block face, a
     * little thinner than they sit (about {@link #APART} apart), so a big patch is never cramped by its reach (2 to a
     * face before 0.37.5, when they sat half a block apart; fewer by the square of {@link Flock#SPREAD}).
     */
    static final double DENSITY = 2.0 / (Flock.SPREAD * Flock.SPREAD);
    /** How far a firefly sits off its face, into the air (its glow then never sinks into the rock). */
    public static final double LIFT = 0.03;
    /**
     * Once fireflies are this far apart, spreading them further counts for nothing: nearness to the anchor wins (0.55
     * before 0.37.5, wider by {@link Flock#SPREAD}).
     */
    public static final double APART = 0.55 * Flock.SPREAD;
    /**
     * How much each block of distance from the anchor counts against a point, for a swarm of up to {@link #PULL_COUNT};
     * a bigger swarm's pull is weaker by the square root of how many more, so it spreads out as loosely as a small one
     * rather than packing in round the anchor.
     */
    static final double PULL = 0.18;
    static final int PULL_COUNT = 16;
    /** A little seeded noise in the choice, so the patch never looks like a grid (in blocks, as {@link #APART} is). */
    static final double JITTER = 0.06 * Flock.SPREAD;
    /** The points on a face: a two by two grid this far in from its edges, each nudged up to {@link #NUDGE}. */
    static final double INSET = 0.27, NUDGE = 0.08;

    private Perches() {}

    /**
     * How far from the anchor a swarm of {@code n} may settle: wide enough for a patch of about {@link #DENSITY} to a
     * block face round it, from {@link #REACH} to {@link #MAX_REACH}.
     */
    public static double reach(int n) {
        return Math.min(MAX_REACH, Math.max(REACH, 0.8 * Flock.SPREAD + Math.sqrt(Math.max(0, n) / (Math.PI * DENSITY))));
    }

    /** A point a firefly can sit on, and the way its face looks (out of the rock, into the air). */
    public record Spot(double x, double y, double z, double nx, double ny, double nz) {
        double dist2(double ox, double oy, double oz) {
            double dx = x - ox, dy = y - oy, dz = z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    /**
     * Adds to {@code out} the points on the face between the open block (bx, by, bz) and its neighbour in direction
     * (dx, dy, dz), the rock: four points spread over the face, each lifted {@link #LIFT} off it into the open block.
     */
    public static void face(int bx, int by, int bz, int dx, int dy, int dz, long seed, List<Spot> out) {
        // the face's plane, half a block from the open block's middle towards the rock
        double cx = bx + 0.5 + dx * (0.5 - LIFT), cy = by + 0.5 + dy * (0.5 - LIFT), cz = bz + 0.5 + dz * (0.5 - LIFT);
        long key = seed ^ (bx * 73856093L) ^ (by * 19349663L) ^ (bz * 83492791L) ^ ((dx + 2) * 3L + (dy + 2) * 7L + (dz + 2) * 11L);
        int k = 0;
        for (double a : new double[]{INSET, 1.0 - INSET})
            for (double b : new double[]{INSET, 1.0 - INSET}) {
                double ja = a + (Pulse.unit(key, k, 7) * 2.0 - 1.0) * NUDGE - 0.5;
                double jb = b + (Pulse.unit(key, k, 8) * 2.0 - 1.0) * NUDGE - 0.5;
                k++;
                // a and b run along the two axes that lie in the face
                double x = cx, y = cy, z = cz;
                if (dx != 0) { y += ja; z += jb; }
                else if (dy != 0) { x += ja; z += jb; }
                else { x += ja; y += jb; }
                out.add(new Spot(x, y, z, -dx, -dy, -dz));
            }
    }

    /**
     * Chooses {@code n} of the candidates for n fireflies, spread out round the anchor (ax, ay, az); returns their
     * indices in the order chosen. Candidates further than {@link #reach} of n from the anchor are never chosen. With fewer
     * usable candidates than fireflies the choice goes round again (two fireflies then share a point); with none it is
     * empty.
     */
    public static int[] pick(List<Spot> candidates, double ax, double ay, double az, int n, long seed) {
        return pick(candidates, ax, ay, az, n, seed, List.of());
    }

    /**
     * As {@link #pick(List, double, double, double, int, long)}, with fireflies of other swarms already sitting near
     * the anchor at {@code others} (points: x, y, z): these fireflies keep {@link #APART} from those as from each other,
     * so a swarm landing beside another spreads into the gaps between its fireflies, and two patches that meet make one
     * evenly spread field rather than a mat twice as thick where they overlap. Its first firefly then takes the point
     * nearest the anchor that is clear of them.
     */
    public static int[] pick(List<Spot> candidates, double ax, double ay, double az, int n, long seed, List<double[]> others) {
        int m = candidates.size();
        double reach = reach(n), pull = PULL * Math.sqrt(Math.min(1.0, PULL_COUNT / (double) Math.max(1, n)));
        double[] anchor = new double[m];
        double[] nearest = new double[m];         // distance to the nearest point already taken, by these or by others
        boolean[] taken = new boolean[m];
        int usable = 0;
        for (int i = 0; i < m; i++) {
            Spot c = candidates.get(i);
            anchor[i] = Math.sqrt(c.dist2(ax, ay, az));
            nearest[i] = Double.MAX_VALUE;
            for (double[] o : others) nearest[i] = Math.min(nearest[i], Math.sqrt(c.dist2(o[0], o[1], o[2])));
            if (anchor[i] <= reach) usable++;
            else taken[i] = true;                 // out of reach: never offered
        }
        if (usable == 0 || n <= 0) return new int[0];
        int[] out = new int[n];
        int got = 0;
        while (got < Math.min(n, usable)) {
            int best = -1;
            double bestScore = -Double.MAX_VALUE;
            for (int i = 0; i < m; i++) {
                if (taken[i]) continue;
                double spread = got == 0 && others.isEmpty() ? 0.0 : Math.min(nearest[i], APART);
                double score = spread - pull * anchor[i] + JITTER * Pulse.unit(seed, i, 9);
                if (score > bestScore) { bestScore = score; best = i; }
            }
            taken[best] = true;
            out[got++] = best;
            Spot s = candidates.get(best);
            for (int i = 0; i < m; i++)
                if (!taken[i]) nearest[i] = Math.min(nearest[i], Math.sqrt(candidates.get(i).dist2(s.x, s.y, s.z)));
        }
        for (int i = got; i < n; i++) out[i] = out[i % got];
        return out;
    }
}
