package com.explorationremix.mixin.compat;

import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Distant Horizons looks for new beacon beams in its far view every two seconds, and up to 3.5.0 spends those two seconds
 * asleep on one of the few threads that make and load far land (six on a computer of twelve cores): two fifths of one
 * thread's time where there was the most to do, by the test rig. Now the look ends when it is done, and the next begins
 * two seconds after it (0.49.9). Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and
 * without it far land only comes later.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree", remap = false)
public abstract class DhNapMixin {
    /** In ns. */
    @Unique private static final long ER$BETWEEN = 2_000_000_000L;
    @Unique private long er$lookedForBeacons;

    @Inject(method = "tryRefreshRenderingBeaconsAsync", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$everyTwoSeconds(DhBlockPos2D around, CallbackInfo ci) {
        long now = System.nanoTime();
        if (er$lookedForBeacons != 0 && now - er$lookedForBeacons < ER$BETWEEN) ci.cancel();
        else er$lookedForBeacons = now;
    }

    @Redirect(method = "lambda$tryRefreshRenderingBeaconsAsync$0", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;sleep(J)V"), remap = false, require = 0)
    private void er$noNap(long ms) {}
}
