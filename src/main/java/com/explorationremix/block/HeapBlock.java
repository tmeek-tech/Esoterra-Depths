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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A heap piled in layers of two pixels, like vanilla's snow (0.28.6): the heaped moss round a Mossback's nest
 * (world.feature.DenLairFeature; the pile of bones beside it left in 0.32.3). Unlike snow it neither melts nor gives
 * under foot: its whole height is solid. It stands on a sturdy floor or on a full heap of its own kind, and a heap's own
 * item adds a layer.
 */
public class HeapBlock extends Block {
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    private static final VoxelShape[] SHAPES = new VoxelShape[9];

    static {
        for (int n = 1; n <= 8; n++) SHAPES[n] = Block.box(0, 0, 0, 16, 2 * n, 16);
    }

    public HeapBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAYERS, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LAYERS); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPES[state.getValue(LAYERS)]; }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(LAYERS)];
    }

    @Override
    public VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) { return SHAPES[state.getValue(LAYERS)]; }

    @Override
    public VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(LAYERS)];
    }

    /** Light passes over a low heap as over snow. */
    @Override
    public boolean useShapeForLightOcclusion(BlockState state) { return true; }

    /** Walked over while it is no higher than a slab, as snow is. */
    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return type == PathComputationType.LAND ? state.getValue(LAYERS) <= 4 : false;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        BlockState under = level.getBlockState(below);
        if (under.is(this)) return under.getValue(LAYERS) == 8;
        return under.isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (dir == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, dir, other, level, pos, otherPos);
    }

    /** Its own item piles another layer on, from above, as snow's does. */
    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        int n = state.getValue(LAYERS);
        if (!ctx.getItemInHand().is(asItem()) || n >= 8) return false;
        return !ctx.replacingClickedOnBlock() || ctx.getClickedFace() == Direction.UP;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState here = ctx.getLevel().getBlockState(ctx.getClickedPos());
        if (here.is(this)) return here.setValue(LAYERS, Math.min(8, here.getValue(LAYERS) + 1));
        return super.getStateForPlacement(ctx);
    }
}
