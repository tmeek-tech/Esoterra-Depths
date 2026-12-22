package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/** Hanging moss and wisteria can start on leaves, even though leaves have no sturdy underside. */
public class CanopyVineBlock extends HangingVinesBlock {
    public CanopyVineBlock(Properties properties, Supplier<? extends Block> body) { super(properties, body); }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return hangs(level, pos) || super.canSurvive(state, level, pos);
    }

    private static boolean hangs(LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.above()).is(BlockTags.LEAVES);
    }

    /** As a strand lengthens, its top becomes a body block with the same attachment. */
    public static class Plant extends HangingVinesPlantBlock {
        public Plant(Properties properties, Supplier<? extends Block> head) { super(properties, head); }

        @Override
        public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return hangs(level, pos) || super.canSurvive(state, level, pos);
        }
    }
}
