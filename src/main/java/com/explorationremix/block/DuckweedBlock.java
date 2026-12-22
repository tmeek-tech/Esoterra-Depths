package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Floating fronds on still water. Losing their water breaks them, passing boats leave them in place. */
public class DuckweedBlock extends BushBlock {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

    public DuckweedBlock(Properties properties) { super(properties); }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        // Forge's default survival check for bushes also accepts ordinary dirt.
        BlockPos support = pos.below();
        return mayPlaceOn(level.getBlockState(support), level, support);
    }

    @Override
    protected boolean mayPlaceOn(BlockState below, BlockGetter world, BlockPos pos) {
        // Seagrass can grow in an adjacent chunk's water after the fronds are in place.
        return (below.is(Blocks.WATER) || below.is(Blocks.SEAGRASS) || below.is(Blocks.TALL_SEAGRASS))
                && below.getFluidState().isSource();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
