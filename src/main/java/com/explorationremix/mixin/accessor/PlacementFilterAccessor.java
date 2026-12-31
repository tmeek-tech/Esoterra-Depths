package com.explorationremix.mixin.accessor;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Asks a placement rule that only lets places through or not for its answer, without the stream it packs it into (world.gen.FarTrees). */
@Mixin(PlacementFilter.class)
public interface PlacementFilterAccessor {
    @Invoker("shouldPlace") boolean er$shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos);
}
