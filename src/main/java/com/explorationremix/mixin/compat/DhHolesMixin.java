package com.explorationremix.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Distant Horizons 3.3 looks once for the pieces of far land that are missing, and does not look again until it has asked
 * for every one of them, waiting whenever its queue is full. In a new place that takes many minutes. All the while the
 * pieces that could not be drawn at the first look stay square holes in the land, and when the player moves on, the land
 * round the place they left still comes first. Now it stops where it would wait, and looks again in its next tick, from
 * where the player is by then (0.49.6), as 3.4.1 does itself. Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and does nothing where it no longer waits.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree", remap = false)
public abstract class DhHolesMixin {
    /** An interrupted wait ends its round. */
    @Redirect(method = "lambda$updateAllRenderSections$6", at = @At(value = "INVOKE", target = "Ljava/lang/Thread;sleep(J)V"), remap = false, require = 0)
    private void er$lookAgain(long ms) throws InterruptedException {
        throw new InterruptedException();
    }
}
