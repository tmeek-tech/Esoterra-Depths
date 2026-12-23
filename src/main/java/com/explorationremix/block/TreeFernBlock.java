package com.explorationremix.block;

import com.explorationremix.registry.ERBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The crown of a tree fern (biome overhaul, Phase 5, 0.44.0; the plan's "bamboo with a large fern on top"): long fronds that
 * arch out two blocks and droop, round young ones still rolled up. On the ground it is a young fern by itself; on a stem
 * ({@link TreeFernStemBlock}) it is the crown of a grown one, with a few dead fronds hanging under it. Bone meal lifts it a
 * block at a time. Only its foot is solid, so one walks through the fronds.
 */
public class TreeFernBlock extends BushBlock implements BonemealableBlock {
    /** On a stem, off the ground. */
    public static final BooleanProperty RAISED = BooleanProperty.create("raised");
    /** The most blocks of stem bone meal gives one: between LEAST and this, the same for a place every time. */
    public static final int LEAST = 3, MOST = 7;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 15, 15), FOOT = Block.box(5.5, 0, 5.5, 10.5, 9, 10.5);

    public TreeFernBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(RAISED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(RAISED); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Vec3 off = state.getOffset(level, pos);
        return SHAPE.move(off.x, off.y, off.z);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Vec3 off = state.getOffset(level, pos);
        return FOOT.move(off.x, off.y, off.z);
    }

    @Override
    protected boolean mayPlaceOn(BlockState below, BlockGetter level, BlockPos pos) { return rootsIn(below) || below.is(ERBlocks.TREE_FERN_STEM.get()); }

    /** The ground a tree fern grows in: soil, moss and mud. */
    static boolean rootsIn(BlockState ground) { return ground.is(BlockTags.DIRT); }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(RAISED, ctx.getLevel().getBlockState(ctx.getClickedPos().below()).is(ERBlocks.TREE_FERN_STEM.get()));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        BlockState now = super.updateShape(state, dir, other, level, pos, otherPos);
        return dir == Direction.DOWN && now.is(this) ? now.setValue(RAISED, other.is(ERBlocks.TREE_FERN_STEM.get())) : now;
    }

    /** How many blocks of stem stand under a crown. */
    static int stemUnder(BlockGetter level, BlockPos crown) {
        int n = 0;
        BlockPos.MutableBlockPos p = crown.mutable().move(Direction.DOWN);
        while (n <= MOST && level.getBlockState(p).is(ERBlocks.TREE_FERN_STEM.get())) {
            p.move(Direction.DOWN);
            n++;
        }
        return n;
    }

    /** How tall the fern of a column may grow. */
    static int mostAt(BlockPos pos) { return LEAST + Math.floorMod(net.minecraft.util.Mth.getSeed(pos.getX(), 0, pos.getZ()) >> 8, MOST - LEAST + 1); }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, boolean client) {
        return level.getBlockState(pos.above()).isAir() && stemUnder(level, pos) < mostAt(pos);
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) { return random.nextFloat() < 0.45F; }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        boolean foot = !level.getBlockState(pos.below()).is(ERBlocks.TREE_FERN_STEM.get());
        // the crown first, then the stem under it, so neither is ever left standing on air
        level.setBlock(pos.above(), state.setValue(RAISED, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlockAndUpdate(pos, ERBlocks.TREE_FERN_STEM.get().defaultBlockState().setValue(TreeFernStemBlock.FOOT, foot));
    }
}
