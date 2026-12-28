package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * A spray of cobalt bloom (erythrite), growing from any face as an amethyst cluster does, in the colour of its heat
 * ({@link CobaltHeat}). A comparator reads how warm it is.
 */
public class CobaltBloomBlock extends AmethystClusterBlock {
    public CobaltBloomBlock(int height, int offset, Properties properties) {
        super(height, offset, properties.randomTicks().lightLevel(CobaltHeat::light));
        registerDefaultState(defaultBlockState().setValue(CobaltHeat.HEAT, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CobaltHeat.HEAT);
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) { CobaltHeat.tick(state, level, pos); }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) { return state.getValue(CobaltHeat.HEAT) * 5; }
}
