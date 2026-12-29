package com.explorationremix.block;

import com.explorationremix.registry.ERBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/**
 * Glowworm threads, which hang from a ceiling or from the glowworms that spin them ({@link GlowwormsBlock}, 0.48.2), so
 * that a light can sit at the top of a thread.
 */
public class GlowwormThreadsBlock extends HangingVinesBlock {
    public GlowwormThreadsBlock(Properties properties, Supplier<? extends Block> body) { super(properties, body); }

    private static boolean spun(LevelReader level, BlockPos pos) { return level.getBlockState(pos.above()).is(ERBlocks.GLOWWORMS.get()); }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) { return spun(level, pos) || super.canSurvive(state, level, pos); }

    /** The length of a thread above its end. */
    public static class Plant extends HangingVinesPlantBlock {
        public Plant(Properties properties, Supplier<? extends Block> head) { super(properties, head); }

        @Override
        public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) { return spun(level, pos) || super.canSurvive(state, level, pos); }
    }
}
