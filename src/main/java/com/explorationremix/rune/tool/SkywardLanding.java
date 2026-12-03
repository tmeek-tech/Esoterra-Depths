package com.explorationremix.rune.tool;

import javax.annotation.Nullable;

/**
 * Where Skyward sets its holder down on the surface (Taran's card answer, 3 Dec 2026: "Straight above you"): on the
 * ground at the top of the column they stand in; where that is no place to stand (the sea, a lake, lava, a tree's
 * trunk, a cactus), on the nearest dry ground round it, within {@link Skyward#REACH} blocks; over open sea with no dry
 * ground in reach, on the water's surface right above, to swim. Pure: the world is asked through {@link Ground}, so the
 * search can be checked away from the game.
 */
public final class SkywardLanding {
    private SkywardLanding() {}

    /** The world, as the search asks it. */
    public interface Ground {
        /** Whether the column's chunk is loaded (one that is not is never made to land in). */
        boolean loaded(int x, int z);

        /** The first free height over the column's top (its highest block that stops a body, leaves aside). */
        int top(int x, int z);

        /** Where a body can stand at the top of this column ({@code top} as {@link #top} gave it): its feet's height, or NaN for none. */
        double stand(int x, int top, int z);

        /** Whether the column's top is open water, a body free to float on it ({@code top} as {@link #top} gave it). */
        boolean water(int x, int top, int z);
    }

    /** Where to land: the middle of a column, at the feet's height; afloat on water when no dry ground was in reach. */
    public record Spot(double x, double y, double z, boolean afloat) {}

    /**
     * Where a body standing in column ({@code x}, {@code z}) comes up: the nearest column within {@code reach} (by straight
     * distance, its own first) whose top is ground to stand on; else afloat on the water over its own column; else
     * nowhere (null).
     */
    @Nullable
    public static Spot find(Ground g, int x, int z, int reach) {
        int bestX = 0, bestZ = 0, bestTop = 0;
        double bestY = Double.NaN;
        long bestD2 = Long.MAX_VALUE, most = (long) reach * reach;
        for (int r = 0; r <= reach; r++) {
            // every column of ring r lies at least r from the middle: none past the best so far can beat it
            if ((long) r * r > bestD2) break;
            for (int i = -r; i <= r; i++) {
                for (int j = -r; j <= r; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
                    long d2 = (long) i * i + (long) j * j;
                    if (d2 > most || d2 >= bestD2) continue;
                    int cx = x + i, cz = z + j;
                    if (!g.loaded(cx, cz)) continue;
                    int top = g.top(cx, cz);
                    double y = g.stand(cx, top, cz);
                    if (Double.isNaN(y)) continue;
                    bestX = cx;
                    bestZ = cz;
                    bestTop = top;
                    bestY = y;
                    bestD2 = d2;
                }
            }
        }
        if (!Double.isNaN(bestY)) return new Spot(bestX + 0.5, bestY, bestZ + 0.5, false);
        if (g.loaded(x, z)) {
            int top = g.top(x, z);
            // afloat: the feet a little under the surface, the head clear of it
            if (g.water(x, top, z)) return new Spot(x + 0.5, top - 0.9, z + 0.5, true);
        }
        return null;
    }
}
