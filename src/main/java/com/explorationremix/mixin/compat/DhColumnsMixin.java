package com.explorationremix.mixin.compat;

import com.explorationremix.client.dh.DhColumns;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Hands each far column Distant Horizons turns into what it draws to DhColumns first, so a camera deep in a layer gets
 * only that layer's points, fitted into the slabs Distant Horizons has for them with the caves open (client.dh.DeepView,
 * ColumnSimplifier). The method takes one data source and one column (a {@code LongArrayList}) in Distant Horizons 3.3.0
 * to 3.4.1; the column handed on is the one it measures, draws and textures. The source is handed over first (the
 * handlers run in the order written), so DhColumns knows the column's blocks; without it the column is only trimmed.
 * Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and skipped if the method changes.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.transformers.FullDataToRenderDataTransformer", remap = false)
public abstract class DhColumnsMixin {
    @ModifyVariable(method = "updateOrReplaceRenderDataViewColumnWithFullDataColumn", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private static FullDataSourceV2 er$columnSource(FullDataSourceV2 source) {
        DhColumns.source(source);
        return source;
    }

    @ModifyVariable(method = "updateOrReplaceRenderDataViewColumnWithFullDataColumn", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private static LongArrayList er$layerOnly(LongArrayList column) {
        return DhColumns.trim(column);
    }
}
