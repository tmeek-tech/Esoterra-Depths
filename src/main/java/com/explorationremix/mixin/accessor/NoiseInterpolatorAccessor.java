package com.explorationremix.mixin.accessor;

import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The values at the corners of a chunk's cells, on both sides of the row of cells being filled: by z, then by height. */
@Mixin(NoiseChunk.NoiseInterpolator.class)
public interface NoiseInterpolatorAccessor {
    @Accessor("slice0") double[][] er$near();
    @Accessor("slice1") double[][] er$far();
}
