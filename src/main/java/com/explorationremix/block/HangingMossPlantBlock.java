package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.function.Supplier;

/**
 * A strand of hanging moss above its tip. It hangs deep green from the canopy and pales toward its end (0.43.3), so each
 * length of it knows how far over the tip it hangs, counted again from the tip up whenever the strand grows or is cut.
 */
public class HangingMossPlantBlock extends CanopyVineBlock.Plant {
    /** The lengths that differ. Any farther up look like the last (tools/wet_tiles.py, MOSS_LENGTHS). */
    public static final int MOST = 5;
    public static final IntegerProperty ABOVE = IntegerProperty.create("above", 1, MOST);

    public HangingMossPlantBlock(Properties properties, Supplier<? extends Block> head) {
        super(properties, head);
        registerDefaultState(defaultBlockState().setValue(ABOVE, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(ABOVE); }

    /** A length {@code blocks} over the tip. */
    public static BlockState over(BlockState moss, int blocks) { return moss.setValue(ABOVE, Math.max(1, Math.min(MOST, blocks))); }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        BlockState now = super.updateShape(state, side, next, level, pos, nextPos);
        if (side != Direction.DOWN || !now.is(this)) return now;
        return over(now, next.is(this) ? next.getValue(ABOVE) + 1 : 1);
    }
}
