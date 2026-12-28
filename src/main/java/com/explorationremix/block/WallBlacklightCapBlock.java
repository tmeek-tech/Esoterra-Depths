package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import javax.annotation.Nullable;

/**
 * Blacklight Caps growing in shelves out of a wall (0.48.2), up the Deep Gardens' dead chimneys, their black dripstone
 * and the giant caps' stems: one to three at different heights ({@link #CAPS}), {@code facing} away from the wall. The
 * item is the floor's ({@link BlacklightCapBlock}), which places these when it is used against a wall.
 */
public class WallBlacklightCapBlock extends ShelfFungusBlock {
    public static final IntegerProperty CAPS = BlacklightCapBlock.CAPS;
    private static final int SPORES = 160;

    public WallBlacklightCapBlock(Properties properties) {
        super(properties, Block.box(1, 2, 7, 15, 15, 16));
        registerDefaultState(defaultBlockState().setValue(CAPS, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CAPS);
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) { return BlacklightCapBlock.joins(state, ctx) || super.canBeReplaced(state, ctx); }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState there = BlacklightCapBlock.joined(ctx);
        return there != null ? there : super.getStateForPlacement(ctx);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(SPORES) == 0) NeonPlantBlock.spore(level, pos, Neon.VIOLET, 0.6, random);
    }
}
