package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GrowingPlantBodyBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Supplier;

/** The stalks of tall sculk feelers under their heads ({@link TallFeelersBlock}). The lowest ({@code foot}) has short feelers round it. */
public class TallFeelersPlantBlock extends GrowingPlantBodyBlock {
    public static final BooleanProperty FOOT = BooleanProperty.create("foot");
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 16, 13);
    private final Supplier<? extends Block> head;

    public TallFeelersPlantBlock(Properties properties, Supplier<? extends Block> head) {
        super(properties, Direction.UP, SHAPE, false);
        this.head = head;
        registerDefaultState(stateDefinition.any().setValue(FOOT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FOOT); }

    @Override
    protected GrowingPlantHeadBlock getHeadBlock() { return (GrowingPlantHeadBlock) head.get(); }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return footed(super.updateShape(state, dir, other, level, pos, otherPos), level, pos);
    }

    /** A length of stalk as it should be at a place: a foot on anything but more stalk. Any other state is left as it is. */
    static BlockState footed(BlockState state, BlockGetter level, BlockPos pos) {
        if (!state.hasProperty(FOOT)) return state;
        return state.setValue(FOOT, !level.getBlockState(pos.below()).is(state.getBlock()));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Vec3 off = state.getOffset(level, pos);
        return shape.move(off.x, off.y, off.z);
    }

    @Override
    public long getSeed(BlockState state, BlockPos pos) { return TallFeelersBlock.columnSeed(pos); }
}
