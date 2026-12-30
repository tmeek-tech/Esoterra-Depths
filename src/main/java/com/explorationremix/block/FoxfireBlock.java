package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Foxfire, the glow of rotting wood, in the peat under the swamps (0.49.3): shelves of small caps up a wall, bonnets on a
 * floor, buttons under a ceiling, each on a net of threads that shine by themselves. It {@link #FACING faces} away from what
 * it feeds on and goes when that does.
 */
public class FoxfireBlock extends DirectionalBlock {
    private static final VoxelShape[] SHAPES = {
            Block.box(1, 11, 1, 15, 16, 15), Block.box(1, 0, 1, 15, 8, 15), Block.box(1, 1, 10, 15, 15, 16),
            Block.box(1, 1, 0, 15, 15, 6), Block.box(10, 1, 1, 16, 15, 15), Block.box(0, 1, 1, 6, 15, 15)};

    public FoxfireBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(FACING).get3DDataValue()];
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction out = state.getValue(FACING);
        BlockPos on = pos.relative(out.getOpposite());
        return level.getBlockState(on).isFaceSturdy(level, on, out);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return dir == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    /** On the face that was clicked, or else on the nearest one that is looked at and holds it. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState clicked = defaultBlockState().setValue(FACING, ctx.getClickedFace());
        if (clicked.canSurvive(ctx.getLevel(), ctx.getClickedPos())) return clicked;
        for (Direction look : ctx.getNearestLookingDirections()) {
            BlockState state = defaultBlockState().setValue(FACING, look.getOpposite());
            if (state.canSurvive(ctx.getLevel(), ctx.getClickedPos())) return state;
        }
        return null;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) { return state.setValue(FACING, mirror.mirror(state.getValue(FACING))); }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }
}
