package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.LandShown;
import com.explorationremix.world.compat.PieceLand;
import com.explorationremix.world.compat.WideFirst;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.level.IDhClientLevel;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree;
import com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

/**
 * Distant Horizons draws a wide piece of far land as long as one of the four finer ones over it is not loaded. One that has
 * been loaded and holds nothing, as its land is not made yet, counts as there: a hole in the land, whatever the wide piece
 * under it has to show. Now a piece with a hole where a wider one has land counts as not there yet ({@link WideFirst},
 * 0.49.9). Only in the player's own deep world. Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it the holes stay until they are filled.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection", remap = false)
public abstract class DhShowsWiderMixin implements LandShown {
    @Shadow(remap = false) @Final public long pos;
    @Shadow(remap = false) @Final private IDhClientLevel clientLevel;
    @Shadow(remap = false) @Final private LodQuadTree quadTree;
    @Unique @Nullable private volatile PieceLand er$land;

    @Override
    @Nullable
    public PieceLand er$land() { return er$land; }

    @ModifyArg(method = "getRenderSourceForPos", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/dataObjects/transformers/FullDataToRenderDataTransformer;transformFullDataToRenderSource(Lcom/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IClientLevelWrapper;)Lcom/seibel/distanthorizons/core/dataObjects/render/ColumnRenderSource;"),
            index = 0, remap = false, require = 0)
    private FullDataSourceV2 er$noteLand(FullDataSourceV2 loaded) {
        // it loads the four pieces round it as well
        if (loaded != null && loaded.getPos() == pos && clientLevel instanceof IDhServerLevel own && WideFirst.here(own)) er$land = PieceLand.of(loaded.columnGenerationSteps);
        return loaded;
    }

    @Inject(method = "canRender", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void er$notWhileAWiderOneShowsMore(CallbackInfoReturnable<Boolean> cir) {
        PieceLand land = er$land;
        if (!cir.getReturnValueZ() || land == null || land.whole()) return;
        long wide = pos;
        // the widest pieces are never drawn
        for (int up = 1; DhSectionPos.getDetailLevel(pos) + up < quadTree.treeRootDetailLevel; up++) {
            wide = DhSectionPos.getParentPos(wide);
            LodRenderSection piece = quadTree.tryGetValue(wide);
            if (piece == null || piece.renderBufferContainer == null) continue;
            PieceLand there = ((LandShown) piece).er$land();
            if (there != null && land.lacks(there, up, DhSectionPos.getX(pos) - (DhSectionPos.getX(wide) << up), DhSectionPos.getZ(pos) - (DhSectionPos.getZ(wide) << up))) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}
