package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Supplier;

/**
 * The rolled-up heads of a clump of tall sculk feelers, which stands on the ground (0.51.1). Under them it is made of
 * {@link TallFeelersPlantBlock}, one to a block. It doesn't spread by itself; bone meal draws it out to {@link #TALLEST}.
 * All the blocks of a clump are drawn in the same look and turn, which go by its column ({@link #columnSeed}).
 */
public class TallFeelersBlock extends GrowingPlantHeadBlock {
    /** How tall bone meal makes one, in blocks. */
    public static final int TALLEST = 8;
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 14, 13);
    private final Supplier<? extends Block> body;

    public TallFeelersBlock(Properties properties, Supplier<? extends Block> body) {
        super(properties, Direction.UP, SHAPE, false, 0.0);
        this.body = body;
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) { return false; }

    @Override
    protected int getBlocksToGrowWhenBonemealed(RandomSource random) { return 1; }

    @Override
    protected boolean canGrowInto(BlockState state) { return state.isAir(); }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, boolean client) {
        return super.isValidBonemealTarget(level, pos, state, client) && !level.getBlockState(pos.below(TALLEST - 1)).is(body.get());
    }

    @Override
    protected Block getBodyBlock() { return body.get(); }

    /** Grown over, the head turns into a length of stalk: the lowest, if it stood on the ground. */
    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return TallFeelersPlantBlock.footed(super.updateShape(state, dir, other, level, pos, otherPos), level, pos);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Vec3 off = state.getOffset(level, pos);
        return shape.move(off.x, off.y, off.z);
    }

    @Override
    public long getSeed(BlockState state, BlockPos pos) { return columnSeed(pos); }

    /** The same for a whole column, so that the lengths of a stalk meet. */
    static long columnSeed(BlockPos pos) { return Mth.getSeed(pos.getX(), 0, pos.getZ()); }
}
