package com.explorationremix.mixin;

import com.explorationremix.block.NetherGravelBlock;
import com.explorationremix.world.DeepWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.SpringFeature;
import net.minecraft.world.level.levelgen.feature.configurations.SpringConfiguration;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No lava in the Upper Caves: a lava spring in a cave above the old floor runs with water instead. Lava springs that
 * open onto the surface, the Nether's, and water springs are untouched. 0.34.6: a spring that may sit in gravel (the
 * Nether's lava springs and the basalt deltas') may sit in nether gravel too, so the Nether's gravel turning red leaves
 * its springs where they were.
 */
@Mixin(SpringFeature.class)
public abstract class SpringFeatureMixin {
    /** A spring this far under the surface counts as being in a cave. */
    private static final int CAVE_DEPTH = 6;

    @Redirect(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/core/HolderSet;)Z"))
    private boolean er$netherGravelAsGravel(BlockState state, HolderSet<Block> valid) {
        return state.is(valid) || (state.getBlock() instanceof NetherGravelBlock && Blocks.GRAVEL.defaultBlockState().is(valid));
    }

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void er$waterInUpperCaves(FeaturePlaceContext<SpringConfiguration> ctx, CallbackInfoReturnable<Boolean> cir) {
        SpringConfiguration c = ctx.config();
        if (!c.state.is(FluidTags.LAVA) || !DeepWorld.installed()) return;
        WorldGenLevel level = ctx.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return;
        BlockPos p = ctx.origin();
        if (p.getY() < DeepWorld.packFloor()) return;
        if (p.getY() >= level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, p.getX(), p.getZ()) - CAVE_DEPTH) return;
        SpringConfiguration water = new SpringConfiguration(Fluids.WATER.defaultFluidState(), c.requiresBlockBelow, c.rockCount, c.holeCount, c.validBlocks);
        cir.setReturnValue(((SpringFeature) (Object) this).place(
                new FeaturePlaceContext<>(ctx.topFeature(), level, ctx.chunkGenerator(), ctx.random(), p, water)));
    }
}
