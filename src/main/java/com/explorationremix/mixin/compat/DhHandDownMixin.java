package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.WideFirst;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Distant Horizons copies each wide, rough piece of far land into all the finer ones under it, step by step down to those
 * of 64 blocks, and does so while it makes new land: 340 pieces to write for one of 1024 blocks. All of it is only of use
 * once these are made of chunks, so it waits until no new land is missing in view ({@link WideFirst}, 0.49.9). Only in the
 * player's own deep world. Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and without it
 * new land only comes later.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataUpdatePropagatorV2", remap = false)
public abstract class DhHandDownMixin {
    @Shadow(remap = false) @Final private IDhLevel dhLevel;

    @Inject(method = "runChildUpdates", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$newLandFirst(CallbackInfo ci) {
        if (WideFirst.handDownLater() && dhLevel instanceof IDhServerLevel own && WideFirst.here(own)) ci.cancel();
    }
}
