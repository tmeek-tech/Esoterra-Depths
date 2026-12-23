package com.explorationremix.mixin.compat;

import com.explorationremix.world.gen.FarLand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells this mod when Distant Horizons makes chunks of its own for its far land, so they are made only in the rows that
 * will be seen (world.gen.FarLand, FarRows; 0.45.5). The method makes the event's chunks from start to end on the one
 * thread, in Distant Horizons 3.3.0 to 3.3.3 (the class is named with "_forge" in its jar for both loaders). Optional:
 * applied only when Distant Horizons is installed (CompatMixinPlugin); if the method changes, its chunks stay whole.
 */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.worldGeneration.DhChunkGenerator_forge",
        "com.seibel.distanthorizons.common.wrappers.worldGeneration.DhChunkGenerator"}, remap = false)
public abstract class DhFarChunksMixin {
    @Inject(method = "generateChunks", at = @At("HEAD"), remap = false, require = 0)
    private void er$farRows(@Coerce Object event, CallbackInfo ci) {
        FarLand.begin(event);
    }

    @Inject(method = "generateChunks", at = @At("RETURN"), remap = false, require = 0)
    private void er$farRowsDone(@Coerce Object event, CallbackInfo ci) {
        FarLand.end();
    }
}
