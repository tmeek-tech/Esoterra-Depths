package com.explorationremix.block;

import com.explorationremix.registry.ERParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A film of water running down the walls of a wet cave (0.49.3), on any of the four sides of its block, in the colour of the
 * land's water. It is only wet: it is walked and reached through, puts out what burns, and goes from a side whose wall is dug
 * away. There is no item of it.
 */
public class TrickleBlock extends Block {
    /** The sides whose wall it runs down. */
    public static final BooleanProperty NORTH = PipeBlock.NORTH, EAST = PipeBlock.EAST, SOUTH = PipeBlock.SOUTH, WEST = PipeBlock.WEST;

    public TrickleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false).setValue(WEST, false));
    }

    public static BooleanProperty side(Direction d) { return PipeBlock.PROPERTY_BY_DIRECTION.get(d); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(NORTH, EAST, SOUTH, WEST); }

    /** Like water it is not in the way of a hand: the wall behind it is what is dug, or lit. */
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return Shapes.empty(); }

    private static boolean wall(LevelReader level, BlockPos pos, Direction d) {
        BlockPos on = pos.relative(d);
        return level.getBlockState(on).isFaceSturdy(level, on, d.getOpposite());
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (state.getValue(side(d)) && wall(level, pos, d)) return true;
        return false;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (!dir.getAxis().isHorizontal() || !state.getValue(side(dir)) || wall(level, pos, dir)) return state;
        BlockState left = state.setValue(side(dir), false);
        for (Direction d : Direction.Plane.HORIZONTAL) if (left.getValue(side(d))) return left;
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide && entity.isOnFire()) entity.clearFire();
    }

    /** Rings where it runs into still water. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        BlockPos under = pos.below();
        FluidState water = level.getFluidState(under);
        Direction d = Direction.from2DDataValue(random.nextInt(4));
        if (!state.getValue(side(d)) || !water.is(FluidTags.WATER) || !water.isSource()) return;
        double along = 0.6 * (random.nextDouble() - 0.5), off = 0.3;
        level.addParticle(ERParticles.DRIP_RING.get(), pos.getX() + 0.5 + off * d.getStepX() + along * d.getStepZ(), under.getY() + water.getHeight(level, under),
                pos.getZ() + 0.5 + off * d.getStepZ() + along * d.getStepX(), 0, 0, 0);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        BlockState out = state;
        for (Direction d : Direction.Plane.HORIZONTAL) out = out.setValue(side(rotation.rotate(d)), state.getValue(side(d)));
        return out;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        BlockState out = state;
        for (Direction d : Direction.Plane.HORIZONTAL) out = out.setValue(side(mirror.mirror(d)), state.getValue(side(d)));
        return out;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }
}
