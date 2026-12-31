package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.LodThreads;
import com.seibel.distanthorizons.core.util.threading.PriorityTaskPicker;
import com.seibel.distanthorizons.core.util.threading.RateLimitedThreadPoolExecutor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Each kind of Distant Horizons' work has threads of its own, as many as may be at work in all. Loads that wait for a frame
 * leave their place among those ({@link DhFrameWaitMixin}, 0.50.3), so they get more threads to wait on, and this keeps
 * count of what has begun and is not done, which the places no longer tell. Optional: applied only when Distant Horizons is
 * installed (CompatMixinPlugin).
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.util.threading.PriorityTaskPicker$Executor", remap = false)
public abstract class DhLoadsMixin implements LodThreads.Kind {
    /** So many pieces can be ready for a frame. With one for each thread at work, a computer that draws few frames shows new land long after it is made. */
    @Unique private static final int ER$READY = 12;
    /** What has begun so long ago and is not running any more counts no longer, in ns. */
    @Unique private static final long ER$LOST = 5_000_000_000L;

    @Shadow(remap = false) @Final private PriorityTaskPicker parentTaskPicker;
    @Shadow(remap = false) @Final private String name;
    @Shadow(remap = false) @Final private Queue<?> taskQueue;
    @Shadow(remap = false) @Final private AtomicInteger runningTasksRef;
    @Shadow(remap = false) @Final private AtomicInteger completedTasksRef;
    @Shadow(remap = false) private RateLimitedThreadPoolExecutor threadPoolExecutor;
    @Unique private final AtomicInteger er$begun = new AtomicInteger();
    @Unique private volatile long er$last;

    @ModifyArg(method = "createThreadPool", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/util/threading/RateLimitedThreadPoolExecutor;<init>(ILjava/util/concurrent/ThreadFactory;Ljava/util/concurrent/BlockingQueue;)V"),
            index = 0, remap = false, require = 0)
    private int er$moreToWaitOn(int threads) { return name.equals("Render Loader") ? Math.max(threads, ER$READY) : threads; }

    /** What the picker hands to a thread is wrapped in a class of its own, which counts it as done once it is; Distant Horizons' clouds and beacons go past it. */
    @Inject(method = "runTask", at = @At("RETURN"), remap = false, require = 0)
    private void er$begins(Runnable task, CallbackInfo ci) {
        if (task.getClass().getEnclosingClass() != PriorityTaskPicker.class) return;
        er$begun.getAndIncrement();
        er$last = System.nanoTime();
    }

    @Override
    public boolean er$canBegin(Queue<?> queue) {
        if (queue != taskQueue || er$hasThread()) return true;
        if (System.nanoTime() - er$last < ER$LOST) return false;
        er$begun.set(completedTasksRef.get() + runningTasksRef.get());
        return er$hasThread();
    }

    @Unique
    private boolean er$hasThread() { return er$begun.get() - completedTasksRef.get() < threadPoolExecutor.getMaximumPoolSize(); }

    @Override
    public Object er$waitFor(CompletableFuture<?> frame) {
        LodThreads.Shared threads = (LodThreads.Shared) (Object) parentTaskPicker;
        if (frame.isDone() || !threads.er$leaves()) return frame.join();
        try {
            return frame.join();
        } finally {
            threads.er$comesBack();
        }
    }
}
