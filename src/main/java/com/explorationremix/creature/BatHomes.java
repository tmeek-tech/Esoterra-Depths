package com.explorationremix.creature;

import com.explorationremix.world.terrain.Hashing;

import java.util.function.IntBinaryOperator;

/**
 * Where the Cave Bats' colonies live from the start (0.25.3): the rules of the world-gen feature that sets them down
 * as each chunk is made ({@code world.feature.CaveBatsFeature}) and of the spawner that brings a few out, slowly and out
 * of sight, in caves made before the bats were ({@link BatSpawner}), as plain numbers so they can be tested without a
 * world. All through the Upper Caves (Taran's card pick), one or two to a big cave (another pick): a colony hangs from
 * a high ceiling, a real roof of rock over a drop of open air, not from a crack or a ledge, and never near a Mossback
 * den (the den's lizards would keep it in the air).
 *
 * <p>Each chunk tries {@link #TRIES} columns inside it ({@link #EDGE} in from its sides, so what is read round a home
 * stays in reach of the chunk's making). Down each column from {@link #COVER} under the ground's surface to
 * {@link #FLOOR_CLEAR} over the pack's floor, every open block with a ceiling over it is looked at: one with at least
 * {@link #DROP_MIN} blocks of open air under it (no lava at the bottom), {@link #PATCH_MIN} faces of ceiling round it
 * ({@link BatColony#ceilingPatch}), and room round it under the roof, is a site. The tallest site of the chunk's tries
 * (a taller drop is a likelier home) becomes a home by a roll against {@link #chance}: so a chunk under a big hall is
 * often a home and one of narrow tunnels never is. At most one colony to a chunk.
 */
public final class BatHomes {
    private BatHomes() {}

    /** Columns tried in each chunk. */
    public static final int TRIES = 14;
    /** Tries keep this far inside the chunk. */
    public static final int EDGE = 3;
    /** A home lies at least this far under the ground's surface (a cave, not an overhang), and this far over the pack's floor. */
    public static final int COVER = 10, FLOOR_CLEAR = 4;
    /** Open air under a home's ceiling: at least this, and from this on it counts as a tall hall. */
    public static final int DROP_MIN = 5, DROP_TALL = 10, DROP_LOOK = 24;
    /** Faces of ceiling in the 5 by 5 round a home, at least (of 25). */
    public static final int PATCH_MIN = 9;
    /** The ground's surface this far round a home is at least {@link #COVER_ROUND} over it too (a roof all round). */
    public static final int ROUND = 6, COVER_ROUND = 6;
    /**
     * No home within this of a Mossback den gate's upper landing (blocks): its guard roams 14 blocks round the den, and
     * a colony out of its startling reach from there (16, since 0.26.8) is not sent up every few minutes.
     */
    public static final double DEN_CLEAR = 32.0;
    /** The chance a chunk's best site is a home: over a drop of {@link #DROP_MIN}, and over a tall hall's. */
    public static final double CHANCE = 0.22, CHANCE_TALL = 0.4;

    /** The chance a site over {@code drop} blocks of open air is a home: rising from {@link #CHANCE} to {@link #CHANCE_TALL}. */
    public static double chance(int drop) {
        if (drop < DROP_MIN) return 0.0;
        double k = Math.min(1.0, (drop - DROP_MIN) / (double) (DROP_TALL - DROP_MIN));
        return CHANCE + (CHANCE_TALL - CHANCE) * k;
    }

    /** The most any site's roll can be under: a chunk whose roll is over this is no home whatever its caves. */
    public static double maxChance() {
        return CHANCE_TALL;
    }

    /** The chunk's own seed for its tries, from the world's seed. */
    public static long chunkSeed(long worldSeed, int chunkX, int chunkZ) {
        return Hashing.mix(worldSeed ^ 0x6A7B61C5D3E2F1A9L, chunkX, chunkZ, 0x5BA7);
    }

    /**
     * Whether a ceiling over the open block (x, y, z) is a cave's (0.34.4, Taran: "Cave bats sometimes get stuck on the
     * surface"): the land's top ({@code top}: a column's first open block over its highest solid one) at least
     * {@link #COVER_ROUND} over it in its own column and {@link #ROUND} blocks off every way, as round the homes the world
     * sets down. A ceiling under an overhang, a tree's boughs or a roof out in the open is none: the land falls away to
     * one side of it.
     */
    public static boolean sheltered(IntBinaryOperator top, int x, int y, int z) {
        int want = y + COVER_ROUND;
        return top.applyAsInt(x, z) >= want && top.applyAsInt(x + ROUND, z) >= want && top.applyAsInt(x - ROUND, z) >= want
                && top.applyAsInt(x, z + ROUND) >= want && top.applyAsInt(x, z - ROUND) >= want;
    }
}
