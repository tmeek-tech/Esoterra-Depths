package com.explorationremix.client;

/**
 * Where a player is over a frozen lake, for {@link LakeIceSounds}: the pure part, on a view of the blocks as
 * {@link Kind}s, so it can be tested without a world.
 * <p>
 * Lake ice is a block of ice (ice, packed, blue or frosted ice, Immersive Weathering's thin ice) with water under it,
 * or under one more block of ice, or in it (thin ice is a plate in the water's top). A player is over a lake while such
 * ice lies under their feet with at most {@code above} blocks of air or snow between, and enough of it lies round that
 * spot to be a lake rather than a frozen puddle.
 */
final class LakeIce {
    private LakeIce() {}

    /** No lake ice under the player. */
    static final int NONE = Integer.MIN_VALUE;

    /** What a block is, as far as lake ice goes. */
    enum Kind {
        /** Rock, earth, wood: anything the player stands on that is not ice. */
        SOLID,
        /** Air, snow lying on the ice, plants: nothing to stand on. */
        PASS,
        /** Water (or a block standing in it). */
        WATER,
        /** A block of ice. */
        ICE,
        /** Ice with water in its own block: Immersive Weathering's thin ice. */
        WET_ICE
    }

    /** The blocks round the player. */
    interface Blocks {
        Kind kind(int x, int y, int z);
    }

    /** Whether the block at x y z is ice over water: the top of a frozen lake. */
    static boolean lakeIce(Blocks b, int x, int y, int z) {
        Kind k = b.kind(x, y, z);
        if (k == Kind.WET_ICE) return true;
        if (k != Kind.ICE) return false;
        Kind under = b.kind(x, y - 1, z);
        if (under == Kind.WATER || under == Kind.WET_ICE) return true;
        return under == Kind.ICE && b.kind(x, y - 2, z) == Kind.WATER;
    }

    /**
     * The height of the lake ice under a player whose feet are in the block at x feetY z, looking down through at most
     * {@code above} blocks of air or snow; {@link #NONE} if what lies under them first is not lake ice (rock, a shore,
     * an iceberg, open water they swim in) or nothing lies within reach.
     */
    static int iceUnder(Blocks b, int x, int feetY, int z, int above) {
        for (int y = feetY; y >= feetY - above - 1; y--) {
            Kind k = b.kind(x, y, z);
            if (k == Kind.PASS) continue;
            if (k == Kind.ICE || k == Kind.WET_ICE) return lakeIce(b, x, y, z) ? y : NONE;
            return NONE;
        }
        return NONE;
    }

    /**
     * Whether the lake ice at height y round x z is a lake: at least {@code need} blocks of lake ice within {@code reach}
     * blocks (a square), so a frozen puddle or a strip of ice along a stream stays quiet.
     */
    static boolean lake(Blocks b, int x, int y, int z, int reach, int need) {
        int found = 0;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (lakeIce(b, x + dx, y, z + dz) && ++found >= need) return true;
            }
        }
        return false;
    }

    /**
     * How fast the time to the next crack runs down, from how fast the player goes across the ice (blocks a tick, along
     * the ground): one a tick standing still, twice that walking or running on it (card pick "More when you run or
     * land"). In the air, flying over it or riding, the ice takes no weight and the time runs as standing.
     */
    static float pace(double speed, boolean onIce) {
        if (!onIce) return 1;
        return 1 + (float) Math.min(1.0, speed / 0.2);
    }
}
