package com.explorationremix.client;

import com.explorationremix.world.terrain.Hashing;

/**
 * Where a cave's ceiling drips and when (0.49.3): a pure function of the block, so that the same places drip each time one
 * comes back, and every player sees them drip there. Water gathers where the ceiling hangs lowest and at the ends of roots
 * and moss, so most of the drops come from those.
 */
final class DripSpots {
    private DripSpots() {}

    /** What a drop comes off: a level ceiling, a bump or lip of it, the end of something that hangs or runs. */
    static final int LEVEL = 0, LOW = 1, TIP = 2;
    /** The share of each that drips, at the usual amount. */
    private static final double[] SHARE = {0.045, 0.16, 0.24};
    /** The least and the most ticks between two drops of one spot, which mostly drips rather slowly. */
    static final int LEAST = 36, MOST = 200;

    private static long mix(int x, int y, int z) { return Hashing.mix(0x44726970L, x, y, z); }

    /** Whether the open block under a ceiling drips, at an amount of the usual share. */
    static boolean drips(int x, int y, int z, int from, double amount) { return Hashing.unit(mix(x, y, z), 1) < SHARE[from] * amount; }

    /** The most any spot's share can be at an amount: a block over it is left out before anything round it is read. */
    static boolean may(int x, int y, int z, double amount) { return Hashing.unit(mix(x, y, z), 1) < SHARE[TIP] * amount; }

    /** Ticks between a spot's drops: a few drip fast, most every four to nine seconds. */
    static int period(int x, int y, int z) { return LEAST + (int) ((MOST - LEAST) * Math.sqrt(Hashing.unit(mix(x, y, z), 2))); }

    /** How long until its first drop, so that they do not all fall together when one comes in. */
    static int phase(int x, int y, int z) { return (int) (period(x, y, z) * Hashing.unit(mix(x, y, z), 3)); }

    /** Where in its block the drop hangs, off the middle, along x ({@code k} 0) and z (1): whole sixteenths. */
    static double at(int x, int y, int z, int k) { return (3.5 + (int) (10 * Hashing.unit(mix(x, y, z), 4 + k))) / 16; }

    /** Ticks a drop gathers for before it falls, at least and more by {@code roll}, and never all of its period. */
    static int gathers(int period, double roll) { return Math.min(period - 8, 16 + (int) (16 * roll)); }
}
