package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.WideFirst;
import com.explorationremix.world.gen.FarLand;
import com.explorationremix.world.gen.FarLand.Pace;
import com.seibel.distanthorizons.core.generation.tasks.DataSourceRetrievalResult;
import com.seibel.distanthorizons.core.generation.tasks.DataSourceRetrievalTask;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Of the pieces of far land waiting to be made, Distant Horizons takes the nearest; here the nearest of those that bring
 * land to a place that shows none, then the other rough ones, then those that get their buildings, and last those that only chunks can add to, none of them while
 * nothing is made of chunks ({@link WideFirst#turn}, 0.49.9). Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and
 * without it the order is its own.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.generation.queues.WorldGenerationQueue", remap = false)
public abstract class DhWideQueueMixin {
    /** Added to a distance in blocks, it puts a piece after all others. */
    @Unique private static final int ER$AFTER = 1 << 28;
    /** The waiting pieces that only chunks can add to. */
    @Unique private static final Set<DataSourceRetrievalTask> er$forChunks = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    @Shadow(remap = false) @Final private IDhServerLevel level;
    @Shadow(remap = false) @Final private ConcurrentHashMap<Long, DataSourceRetrievalTask> waitingTaskByPos;
    @Shadow(remap = false) @Final private ConcurrentHashMap<Long, DataSourceRetrievalTask> inProgressGenTasksByLodPos;

    @Inject(method = "submitRetrievalTask", at = @At("RETURN"), remap = false, require = 0)
    private void er$noteTask(long piece, byte detail, CallbackInfoReturnable<CompletableFuture<DataSourceRetrievalResult>> cir) {
        DataSourceRetrievalTask task = waitingTaskByPos.get(piece);
        if (task == null) return;
        if (DhSectionPos.getDetailLevel(piece) <= WideFirst.FINEST && !WideFirst.isBuilding(piece) && WideFirst.isWhole(level, piece)) er$forChunks.add(task);
        task.future.thenRun(() -> WideFirst.made(piece));
    }

    /** The finer pieces under one wide one are drawn once all of them are there, so they are made one after another: as near as that is. */
    @Redirect(method = "lambda$tryStartNextWorldGenTask$0", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/pos/blockPos/DhBlockPos2D;chebyshevDist(Lcom/seibel/distanthorizons/core/pos/blockPos/DhBlockPos2D;)I"),
            remap = false, require = 0)
    private static int er$oneWidePieceAfterAnother(DhBlockPos2D middle, DhBlockPos2D player, DhBlockPos2D around, Map.Entry<Long, DataSourceRetrievalTask> waiting) {
        return (WideFirst.on() ? DhSectionPos.getCenterBlockPos(WideFirst.over(waiting.getKey())) : middle).chebyshevDist(player);
    }

    @ModifyArg(method = "lambda$tryStartNextWorldGenTask$0", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/generation/queues/WorldGenerationQueue$TaskDistancePair;<init>(Lcom/seibel/distanthorizons/core/generation/tasks/DataSourceRetrievalTask;I)V"),
            index = 1, remap = false, require = 0)
    private static int er$wideOnesFirst(DataSourceRetrievalTask task, int distance) {
        if (!WideFirst.on() || WideFirst.isFirst(task.pos)) return distance;
        return distance + (er$forChunks.contains(task) ? 3 : WideFirst.isBuilding(task.pos) ? 2 : 1) * ER$AFTER;
    }

    /** Land has come to a piece while it waited, of chunks that the game itself has made: it waits on, among those that only chunks can add to. */
    @Inject(method = "startWorldGenTaskGroup", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$lookAgain(DataSourceRetrievalTask task, CallbackInfo ci) {
        if (!WideFirst.on() || DhSectionPos.getDetailLevel(task.pos) > WideFirst.FINEST || er$forChunks.contains(task) || WideFirst.isBuilding(task.pos) || !WideFirst.isWhole(level, task.pos)) return;
        er$forChunks.add(task);
        waitingTaskByPos.put(task.pos, task);
        ci.cancel();
    }

    /** While Distant Horizons would make nothing, no chunks are made, or no more than there are idle cores for... */
    @Inject(method = "tryStartNextWorldGenTask", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$fewChunksNow(DhBlockPos2D around, CallbackInfoReturnable<Boolean> cir) {
        Pace pace = FarLand.pace();
        int rough = pace == Pace.NEAR_FIRST ? 0 : er$canBeRough();
        if (WideFirst.here(level)) WideFirst.rough(rough);
        if (!pace.isPause() || rough > 0) return;
        int making = (int) inProgressGenTasksByLodPos.values().stream().filter(er$forChunks::contains).count();
        if (pace == Pace.ROUGH_ONLY || making >= FarLand.atOnce(making)) cir.setReturnValue(false);
    }

    /** ...nor is a second pass asked for, which makes rough land again of chunks... */
    @Inject(method = "getCanRegenerate", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$noSecondPass(CallbackInfoReturnable<Boolean> cir) {
        if (FarLand.pace().isPause()) cir.setReturnValue(false);
    }

    /** ...and the pieces that wait for that to be over take no room from the others (the second pass, which asks while there is room, is off). */
    @Inject(method = "getWaitingTaskCount", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$roomForRoughLand(CallbackInfoReturnable<Integer> cir) {
        if (FarLand.pace().isPause()) cir.setReturnValue(er$canBeRough());
    }

    @Unique
    private int er$canBeRough() {
        int n = 0;
        for (DataSourceRetrievalTask task : waitingTaskByPos.values()) if (!er$forChunks.contains(task)) n++;
        return n;
    }
}
