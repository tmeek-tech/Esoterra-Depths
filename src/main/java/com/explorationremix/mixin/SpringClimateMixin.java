package com.explorationremix.mixin;

import com.explorationremix.registry.ERBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hot pools have a living mat on their bed, at most four water blocks down. Only water directly
 * over a mat stays liquid. Natural lakes and rivers crossing a spring biome still freeze normally. */
@Mixin(Biome.class)
public abstract class SpringClimateMixin {
    @Inject(method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At("RETURN"), cancellable = true)
    private void er$hotWater(LevelReader level, BlockPos pos, boolean edges, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        for (int i = 1; i <= 4 && pos.getY() - i >= level.getMinBuildHeight(); i++) {
            BlockState bed = level.getBlockState(pos.below(i));
            if (bed.is(Blocks.WATER)) continue;
            if (bed.is(ERBlocks.GOLDEN_SPRING_MAT.get()) || bed.is(ERBlocks.AMBER_SPRING_MAT.get()))
                cir.setReturnValue(false);
            break;
        }
    }

    @Inject(method = "shouldSnow", at = @At("RETURN"), cancellable = true)
    private void er$warmGround(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        BlockState ground = level.getBlockState(pos.below());
        if (ground.is(ERBlocks.STEAM_VENT.get()) || ground.is(ERBlocks.GOLDEN_SPRING_MAT.get())
                || ground.is(ERBlocks.AMBER_SPRING_MAT.get())) cir.setReturnValue(false);
    }
}
