package com.explorationremix.world.compat;

import java.util.Queue;
import java.util.concurrent.CompletableFuture;

/**
 * Distant Horizons' threads, as many as its settings say for all its kinds of work together, and what a load of finished
 * land does with one while it waits for the next frame, in which the graphics card is given the land (0.50.3,
 * mixin.compat.DhFrameWaitMixin): it lets other work have it meanwhile.
 */
public final class LodThreads {
    private LodThreads() {}

    /** What shares the threads out. */
    public interface Shared {
        /** One that works waits from now on, so that another can work; false where that is not kept count of. */
        boolean er$leaves();

        void er$comesBack();
    }

    /** One kind of work, which has threads of its own, though not all of them may work at the same time. */
    public interface Kind {
        /** Whether what waits in {@code queue} can begin at once: always, but where it is of this kind and all its threads have begun something. */
        boolean er$canBegin(Queue<?> queue);

        /** Waits for a frame. */
        Object er$waitFor(CompletableFuture<?> frame);
    }
}
