package com.explorationremix.mixin.accessor;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 0.46.0: which of the badlands' clays lies at a place, so that the red cliffs' faces carry the bands of the land behind them. */
@Mixin(SurfaceSystem.class)
public interface SurfaceSystemBands {
    @Invoker("getBand")
    BlockState er$band(int x, int y, int z);
}
