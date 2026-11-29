package com.explorationremix.creature.bat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Where a roosting colony's bats hang: from the real ceiling faces round the colony's anchor, packed close as bats
 * hang, in a patch rather than a line. The client lists the ceiling faces near the anchor (the undersides of rock over
 * open air that open air joins to the anchor), {@link #face} turns each into a three by three grid of points on it,
 * and {@link #pick} chooses one per bat: those nearest the anchor first, each at least {@link #SPACING} from the
 * others where it can be, so a colony of thirty hangs as a cluster about two blocks across.
 *
 * <p>Plain numbers, no game classes, so it can be tested on its own.
 */
public final class Roosts {
    private Roosts() {}

    /**
     * How far apart two hanging bats keep, about (blocks): wingtip to wingtip, folded (0.34 since 0.25.6, when they took
     * vanilla's chunkier bat, wings wrapped in front of it).
     */
    public static final double SPACING = 0.34;
    /** A second pass, when there is too little ceiling, lets them hang this close. */
    static final double CRAMPED = 0.24;
    /** No bat hangs further from the anchor than this. */
    public static final double REACH = 3.2;
    /** The points on a face: a three by three grid, each nudged up to {@link #NUDGE}. */
    static final double NUDGE = 0.07;
    /** How far under the face a bat's feet hang (they grip it). */
    public static final double LIFT = 0.01;
    /** A little seeded noise in the order, so the patch never looks like a grid. */
    static final double JITTER = 0.35;

    /** A point a bat hangs from: its feet, and which way it faces as it hangs (radians about the vertical). */
    public record Spot(double x, double y, double z, double yaw) {
        double dist2(double ox, double oy, double oz) {
            double dx = x - ox, dy = y - oy, dz = z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    /** Adds the nine points under the ceiling face over the open block (bx, by, bz) to {@code out}. */
    public static void face(int bx, int by, int bz, long seed, List<Spot> out) {
        long key = seed ^ (bx * 73856093L) ^ (by * 19349663L) ^ (bz * 83492791L);
        double y = by + 1.0 - LIFT;
        int k = 0;
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++) {
                double x = bx + (i + 0.5) / 3.0 + (unit(key, k, 1) * 2.0 - 1.0) * NUDGE;
                double z = bz + (j + 0.5) / 3.0 + (unit(key, k, 2) * 2.0 - 1.0) * NUDGE;
                double yaw = unit(key, k, 3) * Math.PI * 2.0;
                out.add(new Spot(x, y, z, yaw));
                k++;
            }
    }

    /**
     * Chooses {@code n} of the candidates for n bats, packed round the anchor (ax, ay, az); returns their indices in
     * the order chosen (nearest the anchor first). Points further than {@link #REACH} from it are never chosen. With
     * too few points for {@link #SPACING} they are packed closer ({@link #CRAMPED}), then shared; with none it is empty.
     */
    public static int[] pick(List<Spot> candidates, double ax, double ay, double az, int n, long seed) {
        int m = candidates.size();
        if (n <= 0 || m == 0) return new int[0];
        Integer[] order = new Integer[m];
        double[] score = new double[m];
        int usable = 0;
        for (int i = 0; i < m; i++) {
            order[i] = i;
            double d = Math.sqrt(candidates.get(i).dist2(ax, ay, az));
            // up and down count double: a cluster hangs on one level of ceiling where it can
            double dy = Math.abs(candidates.get(i).y - ay);
            score[i] = d > REACH ? Double.MAX_VALUE : d + dy + JITTER * unit(seed, i, 9) * 0.5;
            if (d <= REACH) usable++;
        }
        if (usable == 0) return new int[0];
        Arrays.sort(order, (a, b) -> Double.compare(score[a], score[b]));
        List<Integer> took = new ArrayList<>(n);
        boolean[] used = new boolean[m];
        for (double gap : new double[]{SPACING, CRAMPED}) {
            for (int k = 0; k < usable && took.size() < n; k++) {
                int i = order[k];
                if (used[i]) continue;
                Spot s = candidates.get(i);
                boolean clear = true;
                for (int j : took) if (candidates.get(j).dist2(s.x, s.y, s.z) < gap * gap) { clear = false; break; }
                if (!clear) continue;
                used[i] = true;
                took.add(i);
            }
            if (took.size() >= n) break;
        }
        int got = took.size();
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = took.get(i % got);
        return out;
    }

    /** A seeded number in [0, 1) for (seed, i, salt). */
    public static double unit(long seed, int i, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L + i * 0xBF58476D1CE4E5B9L + salt * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        h *= 0x7FB5D329728EA185L;
        h ^= h >>> 27;
        h *= 0x81DADEF4BC2DD44DL;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
