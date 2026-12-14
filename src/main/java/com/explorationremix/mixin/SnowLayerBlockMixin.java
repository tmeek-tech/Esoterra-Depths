package com.explorationremix.mixin;

import com.explorationremix.block.HoarfrostBlock;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Snow laid into hoarfrost settles round it instead of taking its place (0.38.8, Taran: "let it be in the same block
 * as snow"): a layer more each time, up to HoarfrostBlock.MOST_SNOW, and past that the frost is buried under plain snow.
 * Frost in water is left to vanilla.
 */
@Mixin(SnowLayerBlock.class)
public abstract class SnowLayerBlockMixin {
    @Inject(method = "getStateForPlacement", at = @At("HEAD"), cancellable = true)
    private void er$snowIntoFrost(BlockPlaceContext ctx, CallbackInfoReturnable<BlockState> cir) {
        BlockState here = ctx.getLevel().getBlockState(ctx.getClickedPos());
        if (!(here.getBlock() instanceof HoarfrostBlock) || here.getValue(BlockStateProperties.WATERLOGGED)) return;
        cir.setReturnValue(HoarfrostBlock.withSnow(here, here.getValue(HoarfrostBlock.SNOW) + 1));
    }
}
