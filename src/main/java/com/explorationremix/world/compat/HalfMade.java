package com.explorationremix.world.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.ChunkStatus;

/** Tells a saved chunk of which only the bare ground is made, or less, from one whose land is on it too (0.49.8). */
public final class HalfMade {
    private HalfMade() {}

    /**
     * Whether the features of the chunk's lands (trees, plants, slabs, cliffs) have yet to be placed. One that doesn't say
     * counts as finished, and so does one from before 1.18 that only waits for the ground under it.
     */
    public static boolean is(CompoundTag saved) {
        return saved.contains("Status", Tag.TAG_STRING) && !saved.contains("below_zero_retrogen")
                && !ChunkStatus.byName(saved.getString("Status")).isOrAfter(ChunkStatus.FEATURES);
    }
}
