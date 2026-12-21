package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A floating reed mat (biome overhaul, Phase 4, 0.42.0): a raft of dead reeds on the Savanna Wetland's pools. It floats,
 * bears a walker and breaks under a boat as vanilla's lily pad does, but covers its whole block of water, so mats lying
 * side by side make one raft.
 */
public class ReedMatBlock extends WaterlilyBlock {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1.5, 16);

    public ReedMatBlock(Properties properties) { super(properties); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
}
