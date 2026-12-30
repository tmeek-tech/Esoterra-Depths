package com.explorationremix.mixin;

import com.explorationremix.world.surface.land.CaveMouths;
import com.explorationremix.world.surface.land.OwnLands;
import com.explorationremix.world.surface.land.Plots;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.stream.Stream;

/**
 * Every feature's spots, once its own placement has picked them and before it is placed at each: a land that keeps to
 * itself takes only the features it lists ({@link OwnLands}, 0.42.0), whether or not the feature has a biome filter of
 * its own; no tree stands in a way into the caves ({@link CaveMouths}, 0.45.8), and no boulder in a village's street
 * ({@link Plots}, 0.49.4).
 */
@Mixin(PlacedFeature.class)
public abstract class PlacedFeatureMixin {
    // the spots are final once the feature itself is looked up, just ahead of the loop that places it at each
    @ModifyVariable(method = "placeWithContext", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder;value()Ljava/lang/Object;"), ordinal = 0)
    private Stream<BlockPos> er$spots(Stream<BlockPos> spots, PlacementContext ctx, RandomSource random, BlockPos origin) {
        return Plots.clear(CaveMouths.clear(OwnLands.listed(spots, ctx), ctx), ctx);
    }
}
