package com.explorationremix.mixin.compat;

import com.explorationremix.client.dh.DhColumns;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Hands each far column Distant Horizons turns into what it draws to DhColumns first, so a camera deep in a layer gets
 * only that layer's points and every slab goes to its caves (client.dh.DeepView). The column is the method's one
 * {@code LongArrayList} argument in Distant Horizons 3.3.0 and 3.4.1. Optional: applied only when Distant Horizons is
 * installed (CompatMixinPlugin), and skipped if the method changes.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.transformers.FullDataToRenderDataTransformer", remap = false)
public abstract class DhColumnsMixin {
    @ModifyVariable(method = "setRenderColumnView", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private static LongArrayList er$layerOnly(LongArrayList column) {
        return DhColumns.trim(column);
    }
}
