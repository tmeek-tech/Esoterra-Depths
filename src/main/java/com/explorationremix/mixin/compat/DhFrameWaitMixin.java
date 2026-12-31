package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.LodThreads;
import com.seibel.distanthorizons.core.util.threading.ThreadPoolUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.concurrent.CompletableFuture;

/**
 * A thread of Distant Horizons that has got a piece of its view ready waits for the next frame, in which the graphics card
 * is given it: most of the time that loading takes. Loads go before all else, so while new land was coming in most of its
 * few threads stood waiting, and one was left to make more. Now such a wait does not count as work (0.50.3), and another
 * thread makes land meanwhile. No more of them work at a time than its settings say, and how many pieces can be ready and
 * waiting has a limit of its own ({@link DhLoadsMixin}). Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it far land only comes later.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection", remap = false)
public abstract class DhFrameWaitMixin {
    @Redirect(method = "lambda$uploadRenderDataToGpuAsync$1", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"),
            remap = false, require = 0)
    private Object er$othersWorkMeanwhile(CompletableFuture<?> frame) {
        return ThreadPoolUtil.getRenderLoadingExecutor() instanceof LodThreads.Kind loads ? loads.er$waitFor(frame) : frame.join();
    }
}
