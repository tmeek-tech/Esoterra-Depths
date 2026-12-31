package com.explorationremix.mixin.accessor;

import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Gives a section's blocks as they are kept: its list of block states, and each block's number in it (world.gen.SectionReader, 0.51.0). */
@Mixin(PalettedContainer.class)
public interface PalettedContainerAccessor {
    @Accessor("data")
    PalettedContainer.Data<?> er$data();
}
