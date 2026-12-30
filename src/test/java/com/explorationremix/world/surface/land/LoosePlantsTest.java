package com.explorationremix.world.surface.land;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pass that takes away the plants that hang on nothing ({@link LoosePlants}) comes to an end, also where a finished chunk
 * takes no change (0.49.2): the game had stopped before the chunk beside it was saved, that one was made again, and two sheets of moss
 * on a trunk no longer there had each other asked again for ever.
 */
class LoosePlantsTest {
    private static final ChunkPos HERE = new ChunkPos(0, 0);

    @BeforeAll
    static void vanillasBlocks() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
    }

    /** A world of a few blocks in the air, which either takes changes or, as a finished chunk does, only says it did. */
    private static WorldGenLevel world(Map<BlockPos, BlockState> blocks, boolean takes) {
        return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, (self, method, args) -> {
            if (method.getReturnType() == BlockState.class && args.length == 1) return blocks.getOrDefault((BlockPos) args[0], Blocks.AIR.defaultBlockState());
            if (method.getReturnType() == boolean.class && args.length == 3 && args[1] instanceof BlockState to) {
                if (takes) blocks.put(((BlockPos) args[0]).immutable(), to);
                return true;
            }
            if (method.isDefault()) return InvocationHandler.invokeDefault(self, method, args);
            throw new UnsupportedOperationException(method.toString());
        });
    }

    private static int follow(Map<BlockPos, BlockState> blocks, boolean takes) {
        WorldGenLevel level = world(blocks, takes);
        LongArrayFIFOQueue again = new LongArrayFIFOQueue();
        for (BlockPos p : blocks.keySet()) again.enqueue(p.asLong());
        return assertTimeoutPreemptively(Duration.ofSeconds(10), () -> LoosePlants.follow(level, HERE, again), "the pass never ends");
    }

    /** Four sheets one over the other on the east side of a trunk that is gone, and a strand of vines beside them. */
    private static Map<BlockPos, BlockState> hanging() {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (int y = 64; y < 68; y++) {
            blocks.put(new BlockPos(3, y, 3), Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.WEST), true));
            blocks.put(new BlockPos(9, y, 3), Blocks.VINE.defaultBlockState().setValue(VineBlock.WEST, true));
        }
        return blocks;
    }

    @Test
    void whatHangsOnNothingGoes() {
        Map<BlockPos, BlockState> blocks = hanging();
        assertEquals(8, follow(blocks, true));
        assertTrue(blocks.values().stream().allMatch(BlockState::isAir));
    }

    @Test
    void itEndsWhereAFinishedChunkTakesNoChange() {
        Map<BlockPos, BlockState> blocks = hanging();
        assertEquals(0, follow(blocks, false), "nothing went");
        assertEquals(hanging(), blocks);
    }

    @Test
    void whatHasItsWallStays() {
        Map<BlockPos, BlockState> blocks = hanging();
        for (int y = 64; y < 68; y++) {
            blocks.put(new BlockPos(2, y, 3), Blocks.OAK_LOG.defaultBlockState());
            blocks.put(new BlockPos(8, y, 3), Blocks.OAK_LOG.defaultBlockState());
        }
        assertEquals(0, follow(blocks, true));
    }
}
