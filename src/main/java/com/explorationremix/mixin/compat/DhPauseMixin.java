package com.explorationremix.mixin.compat;

import com.explorationremix.world.gen.FarLand;
import com.explorationremix.world.gen.FarLand.Pace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Distant Horizons stops all making of far land while the player moves faster than 20 blocks a second or the game's own
 * server is behind. Rough land weighs little and asks nothing of the server, so it goes on being made, while the making of
 * chunks still waits ({@link FarLand.Pace#ROUGH_ONLY}, 0.49.9). Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it far land stops as it does by itself.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.util.threading.ThreadPoolUtil", remap = false)
public abstract class DhPauseMixin {
    /** Too many chunks wait to be turned into far land: that pause stays. */
    @Shadow(remap = false)
    private static boolean chunkBuilderOverloaded() { throw new AssertionError(); }

    @Inject(method = "worldGenThreadsCanRun", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private static void er$roughLandGoesOn(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && FarLand.pace() == Pace.ROUGH_ONLY && !chunkBuilderOverloaded()) cir.setReturnValue(true);
    }
}
