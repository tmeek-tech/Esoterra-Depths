package com.explorationremix.world.compat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.gen.ColumnQuery;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

import javax.annotation.Nullable;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Where Alex's Mobs looks for its pupfish's one pond (0.50.5). As a new world starts it takes a chunk at random several
 * times a second, often more than a hundred of them, looks down its middle column to the first water, and keeps the chunk
 * if that water ends at y 32 to 62. Under dry land the look went on down through every deep layer, each of them planned
 * round a place nobody had been to: up to seconds of the server's time for one chunk, in which nothing else moved, no
 * chunk joined the world and Distant Horizons finished no far land. Water further down is turned away in any case, so
 * the look ends there now. And it is taken beside the server: until it is done the search turns to the same chunk
 * again. So it keeps the same pond after the same number of chunks.
 */
public final class PupfishPond {
    /** The lowest row whose water Alex's Mobs would take. */
    public static final int LOWEST = 31;

    /** A thread of its own while there are looks to take: those that make chunks have seconds of work waiting as a world starts, and the search gives up after some minutes. */
    private static final Executor ASIDE = new ThreadPoolExecutor(0, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), work -> {
        Thread t = new Thread(work, "Pupfish pond");
        t.setDaemon(true);
        return t;
    });

    private record Look(NoiseBasedChunkGenerator generator, int x, int z, CompletableFuture<OptionalInt> water) {}

    /** The look being taken, or taken last. */
    @Nullable private Look look;

    /** One over the first water at the middle of a chunk, or none where it lies too deep; null as long as that is being looked for. */
    @Nullable
    public OptionalInt look(NoiseBasedChunkGenerator generator, LevelHeightAccessor level, RandomState random, int x, int z, Predicate<BlockState> water) {
        if (look == null || look.generator != generator || look.x != x || look.z != z) {
            look = new Look(generator, x, z, CompletableFuture.supplyAsync(() -> ColumnQuery.downTo(LOWEST, generator, level, random, x, z, water), ASIDE)
                    .exceptionally(e -> {
                        ExplorationRemix.LOGGER.warn("Looking for a pupfish pond at {} {} failed", x, z, e);
                        return OptionalInt.empty();
                    }));
        }
        return look.water.getNow(null);
    }
}
