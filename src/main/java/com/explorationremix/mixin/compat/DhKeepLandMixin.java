package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.RoughBuildings;
import com.explorationremix.world.compat.WideFirst;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * When a finer piece of far land has changed, Distant Horizons writes the whole of it into its quarter of the wider one, and
 * so wipes out land the wider one has where the finer has none yet. Now those columns keep what they have
 * (world.compat.WideFirst, 0.49.9), and also where the finer piece only has a copy of the wider one's. And rough land is not
 * written over land that is there: it was handed on all the same up to the widest piece, five or six in all, which was a good
 * part of the work after the first view (0.50.1). And a piece that was looked through for buildings is stored even if it got none (0.50.9).
 * Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and without it holes come and go in new far land.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2", remap = false)
public abstract class DhKeepLandMixin {
    @Shadow(remap = false) @Final public ByteArrayList columnGenerationSteps;
    @Shadow(remap = false) @Final public ByteArrayList columnWorldCompressionMode;
    @Shadow(remap = false) @Final public LongArrayList[] dataPoints;

    @Shadow(remap = false)
    public static int relativePosToIndex(int x, int z) { throw new AssertionError(); }

    @Shadow(remap = false)
    public abstract long getPos();

    /** The columns to be put back, and what is in them. */
    @Unique private IntArrayList er$kept;
    @Unique private List<LongArrayList> er$keptLand;
    @Unique private ByteArrayList er$keptSteps;

    @Inject(method = "updateFromOneBelowDetailLevel", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$keepLand(FullDataSourceV2 finer, int[] ids, CallbackInfoReturnable<Boolean> cir) {
        er$kept = null;
        int half = FullDataSourceV2.WIDTH / 2;
        int x0 = (DhSectionPos.getX(finer.getPos()) & 1) * half, z0 = (DhSectionPos.getZ(finer.getPos()) & 1) * half;
        if (er$addsNothing(finer, x0, z0, half)) {
            // unchanged, so nothing is handed on from it
            cir.setReturnValue(false);
            return;
        }
        for (int x = 0; x < half; x++) for (int z = 0; z < half; z++) {
            int at = relativePosToIndex(x0 + x, z0 + z);
            if (columnGenerationSteps.getByte(at) <= EDhApiWorldGenerationStep.EMPTY.value || dataPoints[at] == null) continue;
            byte least = Byte.MAX_VALUE;
            for (int i = 0; i < 4; i++) least = (byte) Math.min(least, finer.columnGenerationSteps.getByte(relativePosToIndex(2 * x + (i & 1), 2 * z + (i >> 1))));
            if (least > EDhApiWorldGenerationStep.EMPTY.value) continue;
            if (er$kept == null) {
                er$kept = new IntArrayList();
                er$keptLand = new ArrayList<>();
                er$keptSteps = new ByteArrayList();
            }
            er$kept.add(at);
            er$keptLand.add(dataPoints[at]);
            er$keptSteps.add(columnGenerationSteps.getByte(at));
            er$keptSteps.add(columnWorldCompressionMode.getByte(at));
        }
    }

    /** Whether a finer piece is all rough, or has nothing, and its whole quarter of this one is land already. */
    @Unique
    private boolean er$addsNothing(FullDataSourceV2 finer, int x0, int z0, int half) {
        for (int i = 0; i < finer.columnGenerationSteps.size(); i++) if (finer.columnGenerationSteps.getByte(i) >= EDhApiWorldGenerationStep.FEATURES.value) return false;
        for (int x = 0; x < half; x++) for (int z = 0; z < half; z++) {
            int at = relativePosToIndex(x0 + x, z0 + z);
            if (columnGenerationSteps.getByte(at) <= EDhApiWorldGenerationStep.EMPTY.value || dataPoints[at] == null) return false;
        }
        return true;
    }

    @Inject(method = "updateFromOneBelowDetailLevel", at = @At("RETURN"), remap = false, require = 0)
    private void er$putBack(FullDataSourceV2 finer, int[] ids, CallbackInfoReturnable<Boolean> cir) {
        if (er$kept == null) return;
        for (int i = 0; i < er$kept.size(); i++) {
            int at = er$kept.getInt(i);
            dataPoints[at] = er$keptLand.get(i);
            columnGenerationSteps.set(at, er$keptSteps.getByte(2 * i));
            columnWorldCompressionMode.set(at, er$keptSteps.getByte(2 * i + 1));
        }
        er$kept = null;
        er$keptLand = null;
        er$keptSteps = null;
    }

    /**
     * Distant Horizons stores a piece only if a block in it changed. Where nothing is built only the mark is new that tells so ({@link RoughBuildings}), and
     * without that the piece would be looked through again whenever the world is loaded.
     */
    @Inject(method = "updateFromSameDetailLevel", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void er$keepTheMark(FullDataSourceV2 its, int[] ids, CallbackInfoReturnable<Boolean> cir) {
        if (WideFirst.changed(getPos()) != null) cir.setReturnValue(true);
    }
}
