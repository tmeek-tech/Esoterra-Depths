package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * The gap that whatever people built keeps from the ways into the caves (0.45.9): houses, temples and ruins stop at least
 * {@link #GAP} blocks short of an opening, the slopes of its rim counted in ({@link UpperShapes#openingOut}).
 */
public final class RimGap {
    private RimGap() {}

    /** How many blocks at least stay free between a building and an opening. */
    public static final int GAP = 3;
    /** How wide the squares are that {@link #openings} is made up of. */
    private static final int SQUARE = 4;

    /** How far a column lies from the nearest opening. From one block to the next that changes by about one. */
    @FunctionalInterface
    public interface Out {
        double at(int x, int z);
    }

    /** Whether no block from (x0, z0) to (x1, z1) comes nearer than {@link #GAP} to an opening: every third one is asked, and those round it where it could be close. */
    public static boolean clear(Out out, int x0, int z0, int x1, int z1) {
        for (int x = Math.min(x0 + 1, x1); ; x = Math.min(x + 3, x1)) {
            for (int z = Math.min(z0 + 1, z1); ; z = Math.min(z + 3, z1)) {
                double d = out.at(x, z);
                if (d < GAP || d < GAP + 2 && any(out, Math.max(x0, x - 1), Math.max(z0, z - 1), Math.min(x1, x + 1), Math.min(z1, z + 1))) return false;
                if (z == z1) break;
            }
            if (x == x1) return true;
        }
    }

    private static boolean any(Out out, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (out.at(x, z) < GAP) return true;
        return false;
    }

    /** The openings in an area with the gap round them, as rectangles from (x0, z0) up to but without (x1, z1). */
    public static List<int[]> openings(Out out, int x0, int z0, int x1, int z1) {
        List<int[]> all = new ArrayList<>(), row = new ArrayList<>();
        for (int z = z0; z < z1; z += SQUARE) {
            List<int[]> next = new ArrayList<>();
            int from = Integer.MIN_VALUE;
            for (int x = x0; x < x1 + SQUARE; x += SQUARE) {
                boolean on = x < x1 && square(out, x, z);
                if (on && from == Integer.MIN_VALUE) from = x;
                if (on || from == Integer.MIN_VALUE) continue;
                // a run as wide as the one in the row before goes on with it
                int[] run = null;
                for (int[] b : row) if (b[0] == from && b[2] == x) run = b;
                if (run == null) all.add(run = new int[]{from, z, x, z + SQUARE});
                run[3] = z + SQUARE;
                next.add(run);
                from = Integer.MIN_VALUE;
            }
            row = next;
        }
        return all;
    }

    private static boolean square(Out out, int x, int z) {
        double d = out.at(x + SQUARE / 2, z + SQUARE / 2);
        return d < GAP || d < GAP + SQUARE && any(out, x, z, x + SQUARE - 1, z + SQUARE - 1);
    }
}
