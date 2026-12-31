package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.WideFirst;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.util.threading.PriorityTaskPicker;
import com.seibel.distanthorizons.core.util.threading.ThreadPoolUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Distant Horizons loads land that is there before all else, and shares its threads evenly among its other work: making
 * new land, taking over the game's own chunks, and passing changes on to the wider pieces. While there are places in view
 * that show nothing yet, making land goes before the other two ({@link WideFirst}, 0.49.9), and while there is other rough
 * land to make it does so on all threads but one (0.50.1): the others had so much time to catch up on after the first view
 * that no more land came for most of a minute. Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it that land only comes later.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.util.threading.PriorityTaskPicker", remap = false)
public abstract class DhThreadsMixin {
    @Inject(method = "lambda$getExecutorIteratorSortedByShortestTotalRunTime$0", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void er$newLandFirst(PriorityTaskPicker.Executor a, PriorityTaskPicker.Executor b, CallbackInfoReturnable<Integer> cir) {
        PriorityTaskPicker.Executor makes = ThreadPoolUtil.getWorldGenExecutor(), loads = ThreadPoolUtil.getRenderLoadingExecutor();
        if (a == b || a != makes && b != makes || a == loads || b == loads) return;
        if (WideFirst.isComing() || WideFirst.isRoughComing() && makes.getRunningTaskCount() < Config.Common.MultiThreading.numberOfThreads.get() - 1) cir.setReturnValue(a == makes ? -1 : 1);
    }
}
