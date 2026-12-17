package com.explorationremix.mixin.compat;

import com.explorationremix.client.dh.LodFog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 0.39.5: no vanilla fade while the far land is left undrawn ({@link LodFog#hidden}, the camera wholly in cave fog).
 * Distant Horizons fades the vanilla world's farthest blocks into its own picture of the far land, and it does so
 * whether or not that picture was drawn this frame: with it skipped, the farthest walls of a Galleries or Deep Gardens
 * cave were blended into whatever it last drew (a frame from the surface, or from another spot), a patch of sky or
 * purple at the edge of the drawn world that followed the camera as it turned. Both passes, after the opaque blocks
 * and after the translucent ones, are skipped then; the blocks keep their own look and the cave fog over it.
 * Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and skipped if the methods change
 * (they are Distant Horizons 3.3's).
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
public abstract class DhFadeMixin {
    @Inject(method = "renderFadeOpaque", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$noFadeOpaque(CallbackInfo ci) {
        if (LodFog.hidden()) ci.cancel();
    }

    @Inject(method = "renderFadeTransparent", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$noFadeTransparent(CallbackInfo ci) {
        if (LodFog.hidden()) ci.cancel();
    }
}
