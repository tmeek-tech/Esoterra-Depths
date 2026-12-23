package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * A cypress knee (0.43.3): one of the woody spires that a swamp cypress sends up from its roots, out of the mud and the
 * still water round it. Knees stack into one that tapers: the lowest block flares at its foot, the highest rounds off,
 * and those between run on, so a knee rooted in deep water still ends just over it. It stands on firm ground or
 * on another knee, holds the water it stands in, and the knees on it go with it.
 */
public class CypressKneeBlock extends Block implements SimpleWaterloggedBlock {
    /** Which part of a stack of knees a block is, by whether one stands under it and over it. */
    public enum Part implements StringRepresentable {
        ALONE("alone"), FOOT("foot"), MIDDLE("middle"), TIP("tip");

        private final String id;

        Part(String id) { this.id = id; }

        @Override
        public String getSerializedName() { return id; }

        public static Part of(boolean under, boolean over) { return under ? over ? MIDDLE : TIP : over ? FOOT : ALONE; }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    private static final VoxelShape ALONE = Shapes.or(Block.box(3, 0, 3, 13, 4, 13), Block.box(5, 4, 5, 11, 11, 11)),
            FOOT = Shapes.or(Block.box(3, 0, 3, 13, 6, 13), Block.box(4.5, 6, 4.5, 11.5, 16, 11.5)),
            MIDDLE = Block.box(4.5, 0, 4.5, 11.5, 16, 11.5), TIP = Shapes.or(Block.box(4.5, 0, 4.5, 11.5, 5, 11.5), Block.box(5.5, 5, 5.5, 10.5, 11, 10.5));

    public CypressKneeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.ALONE).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, WATERLOGGED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(PART)) {
            case ALONE -> ALONE;
            case FOOT -> FOOT;
            case MIDDLE -> MIDDLE;
            case TIP -> TIP;
        };
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos under = pos.below();
        BlockState s = level.getBlockState(under);
        return s.is(this) || s.isFaceSturdy(level, under, Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        if (dir.getAxis() != Direction.Axis.Y) return state;
        // broken as air, which drops it and leaves the water it stood in
        if (dir == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
        return state.setValue(PART, partAt(level, pos));
    }

    private Part partAt(LevelReader level, BlockPos pos) {
        return Part.of(level.getBlockState(pos.below()).is(this), level.getBlockState(pos.above()).is(this));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        BlockState state = defaultBlockState().setValue(PART, partAt(ctx.getLevel(), pos))
                .setValue(WATERLOGGED, ctx.getLevel().getFluidState(pos).getType() == Fluids.WATER);
        return state.canSurvive(ctx.getLevel(), pos) ? state : null;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) { return false; }
}
