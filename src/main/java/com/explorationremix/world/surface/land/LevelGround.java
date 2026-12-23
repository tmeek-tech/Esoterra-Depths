package com.explorationremix.world.surface.land;

/**
 * How a site that is made level meets the land round it (0.45.4): the Salt Flats' floor and an Oasis' basin in
 * {@link DryGroundFeature}. What lies within {@link #NEAR} blocks of the site's floor comes right to it, what lies
 * {@link #FAR} blocks from it or more keeps its own height, and the ground between climbs evenly from the one to the
 * other, a third steeper than it lay. So a flat ends in a slope where the land climbs or falls away. Before, ground seven
 * blocks over the floor was cut down to it and the block next to it was not, which left walls of sand round every flat on
 * a slope.
 */
final class LevelGround {
    private LevelGround() {}

    static final int NEAR = 3, FAR = 12;

    /** How much of its height over (or under) the floor ground keeps that lies {@code off} blocks from it: 0 to 1. */
    static double climb(double off) {
        double a = Math.abs(off);
        return a <= NEAR ? 0 : a >= FAR ? 1 : (a - NEAR) * FAR / ((FAR - NEAR) * a);
    }

    /** The height ground at {@code y} takes at {@code share} of a site's levelling: 0 at the site's rim, 1 well inside. */
    static int settled(int y, int floor, double share) {
        double off = y - floor;
        return (int) Math.round(y - off * (1 - climb(off)) * share);
    }
}
