package com.explorationremix.mixin;

import com.explorationremix.world.gen.ColumnFloors;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.placement.CountOnEveryLayerPlacement;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.Stream;

/**
 * 0.45.7: features that go on every floor of a column (Immersive Weathering's moss, frost and icicles) look for those
 * floors block by block from the ground to the bottom of the world, once for each floor there is and again to find that
 * there are no more: thousands of rows a try in a deep world. The same search, sixteen blocks at a time since 0.51.0
 * ({@link ColumnFloors}); no block changes while the game looks for one feature's places.
 */
@Mixin(CountOnEveryLayerPlacement.class)
public abstract class CountOnEveryLayerPlacementMixin {
    @Shadow
    private static boolean isEmpty(BlockState state) { throw new AssertionError(); }

    @Inject(method = "getPositions", at = {@At("HEAD"), @At("RETURN")})
    private void er$eachSearchAnew(PlacementContext ctx, RandomSource random, BlockPos origin, CallbackInfoReturnable<Stream<BlockPos>> cir) {
        ColumnFloors.begin();
    }

    @Inject(method = "findOnGroundYPosition", at = @At("HEAD"), cancellable = true)
    private static void er$bySections(PlacementContext ctx, int x, int top, int z, int floor, CallbackInfoReturnable<Integer> cir) {
        int now = ColumnFloors.find(ctx.getLevel().getChunk(x >> 4, z >> 4), x, top, z, floor, ctx.getMinBuildHeight(),
                state -> isEmpty(state));
        cir.setReturnValue(now);
    }
}
