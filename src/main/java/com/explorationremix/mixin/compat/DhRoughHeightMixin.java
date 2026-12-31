package com.explorationremix.mixin.compat;

import com.explorationremix.world.gen.FarGround;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Distant Horizons 3.5.0 finds the ground of its first rough far land in a class of its own (before that:
 * {@link DhRoughLandMixin}). In the deep world it is told the ground instead ({@link FarGround}, 0.49.6), and need not
 * make a copy of the world's noise for each section it makes. Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), skipped where the class is not there, and without it that land is only slower.
 */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.worldGeneration.roughSurface.height.DhRoughSurfaceHeightFinder_forge",
        "com.seibel.distanthorizons.common.wrappers.worldGeneration.roughSurface.height.DhRoughSurfaceHeightFinder"}, remap = false)
public abstract class DhRoughHeightMixin {
    @Unique private ServerLevel er$level;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void er$rememberTheLevel(ServerLevel level, RandomState random, int bottom, int top, CallbackInfo ci) { er$level = level; }

    @Inject(method = "findYAboveSurface(II)I", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$tellTheGround(int x, int z, CallbackInfoReturnable<Integer> cir) {
        FarGround ground = FarGround.of(er$level);
        if (ground != null) cir.setReturnValue(ground.above(x, z));
    }

    @Inject(method = "createThreadLocal", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$noCopy(CallbackInfo ci) {
        if (FarGround.of(er$level) != null) ci.cancel();
    }
}
