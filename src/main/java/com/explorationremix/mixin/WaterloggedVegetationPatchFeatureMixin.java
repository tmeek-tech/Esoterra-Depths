package com.explorationremix.mixin;

import com.explorationremix.world.feature.WetCavePoolsFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.WaterloggedVegetationPatchFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * The lush caves' own pools, clay with dripleaves, along the rivers leave the shore along one wall of a passage dry (0.51.3;
 * Taran: "give the river caves some shores to walk on"). They come after those of {@link WetCavePoolsFeature} and would fill
 * narrow passages from wall to wall, shores and all. Anywhere else they are as ever.
 */
@Mixin(WaterloggedVegetationPatchFeature.class)
public abstract class WaterloggedVegetationPatchFeatureMixin {
    @Inject(method = "isExposed", at = @At("HEAD"), cancellable = true)
    private static void er$shoresStayDry(WorldGenLevel level, Set<BlockPos> patch, BlockPos pos, BlockPos.MutableBlockPos at, CallbackInfoReturnable<Boolean> cir) {
        if (WetCavePoolsFeature.keepsShore(level, pos)) cir.setReturnValue(true);
    }
}
