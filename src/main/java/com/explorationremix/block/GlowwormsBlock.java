package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Glowworms under a cave's ceiling (0.46.3): points of light blue light against the rock, with beaded threads of silk
 * hanging from them. One to three handfuls to a block ({@link #WORMS}), from a lone star or two to a crowd, and more
 * light the more there are, though never much. As with vanilla's sea pickles, another handful placed on them joins them,
 * and each drops again.
 */
public class GlowwormsBlock extends Block {
    public static final IntegerProperty WORMS = IntegerProperty.create("worms", 1, 3);
    private static final VoxelShape SHAPE = Block.box(1, 9, 1, 15, 16, 15);

    public GlowwormsBlock(Properties properties) {
        super(properties.lightLevel(s -> 3 + 2 * s.getValue(WORMS)));
        registerDefaultState(stateDefinition.any().setValue(WORMS, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(WORMS); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos rock = pos.above();
        return level.getBlockState(rock).isFaceSturdy(level, rock, Direction.DOWN);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return dir == Direction.UP && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        return !ctx.isSecondaryUseActive() && ctx.getItemInHand().is(asItem()) && state.getValue(WORMS) < 3 || super.canBeReplaced(state, ctx);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState there = ctx.getLevel().getBlockState(ctx.getClickedPos());
        if (there.is(this)) return there.setValue(WORMS, Math.min(3, there.getValue(WORMS) + 1));
        BlockState state = defaultBlockState();
        return state.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? state : null;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }
}
