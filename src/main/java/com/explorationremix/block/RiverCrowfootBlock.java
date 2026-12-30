package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * River water-crowfoot in the caves under the rivers (0.49.3): white stars lying on still water, lit from within, their
 * strands trailing under them. It grows as duckweed does, and boats glide over it.
 */
public class RiverCrowfootBlock extends DuckweedBlock {
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 2, 15);

    public RiverCrowfootBlock(Properties properties) { super(properties); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
}
