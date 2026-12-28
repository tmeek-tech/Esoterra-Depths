package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.Overhead.Paint;

/**
 * Which of the pack's ordinary caves take the look of the land they lie in (0.46.3), besides those that grow plants
 * ({@link PlantCaves}):
 * <ul>
 *     <li>the Painted Caves, wherever the rock is painted ({@link PaintedRock}), from {@link PlantCaves#MIN_DEPTH} blocks
 *     under the ground down to its contact with the deepslate, in place of the lush caves too, but for the hearts of
 *     those ({@link PlantCaves#heart}), which stay green as gardens in the painted rock;</li>
 *     <li>the Glowworm Caverns, in the dark rock under that contact in any land that is not cold: the wide, low halls
 *     over the pack's old floor, most of them with a lake in them. A broad noise leaves about one in six of them bare,
 *     and where the plants grow this deep the lush caves keep their places, but under the dry lands.</li>
 * </ul>
 * A pure function of the seed and the surface: safe on any thread.
 */
public final class LandCaves {
    public enum Kind { NONE, PAINTED, GLOWWORM }

    /** Under this the broad noise leaves the dark rock's caves bare. */
    private static final double BARE = -0.32;

    private final PaintedRock rock;
    private final boolean painted, glowworms;
    private final Perlin broad;

    /** @param painted whether the dry lands' rock is painted and their caves with it; {@code glowworms} likewise */
    public LandCaves(long seed, PaintedRock rock, boolean painted, boolean glowworms) {
        this.rock = rock;
        this.painted = painted;
        this.glowworms = glowworms;
        this.broad = new Perlin(Hashing.mix(seed ^ 0x4C616E6443617665L, 1, 0, 0));
    }

    /** The painted rock, or null where it is switched off. */
    public PaintedRock paintedRock() { return painted ? rock : null; }

    /** The layers of the dark rock round the glowworms' halls ({@link PaintedRock#dark}). */
    public PaintedRock layers() { return rock; }

    /** Whether the land over a column is a dry one whose rock is painted. */
    public boolean dry(int x, int z) { return painted && rock.land(x, z) != Paint.NONE; }

    /**
     * The look the land gives the biome cell centred at a block.
     *
     * @param cold whether the land over it is
     * @param low  the lowest ground over it ({@link Overhead#low})
     */
    public Kind at(int x, int y, int z, boolean cold, int low) {
        if (y >= rock.contact(x, z))
            return painted && low - (y + 1) >= PlantCaves.MIN_DEPTH && rock.paint(x, y, z) != Paint.NONE ? Kind.PAINTED : Kind.NONE;
        return glowworms && !cold && broad.noise2(x / 260.0, z / 260.0) > BARE ? Kind.GLOWWORM : Kind.NONE;
    }
}
