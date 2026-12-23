package com.explorationremix.mixin.accessor;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Marks a function as one the game works out for a whole cell of a chunk at once. */
@Mixin(DensityFunctions.class)
public interface DensityFunctionsAccessor {
    @Invoker("cacheAllInCell")
    static DensityFunction er$cacheAllInCell(DensityFunction f) { throw new AssertionError(); }
}
