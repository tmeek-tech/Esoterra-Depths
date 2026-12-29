package com.explorationremix.block;

import com.explorationremix.registry.ERElements;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The Deep Gardens' mushroom that gives off ultraviolet (0.47.0). It is a plant like the caves' others, on any floor with a
 * solid top; what its light does to the minerals and the gardens round it is Esoterra: Core's to show (the block tag
 * {@code esoterra_core:gives_ultraviolet}). One to three to a block ({@link #CAPS}, 0.48.2): another placed on them joins
 * them, and each drops again. Bone meal spreads them: one or two more come up on the floor beside them, so a few carried
 * home become a garden. Now and then a violet spore drifts up off them, as off the neon mushrooms.
 */
public class BlacklightCapBlock extends CavePlantBlock implements BonemealableBlock {
    /** How many caps a block holds, on the floor and on a wall ({@link WallBlacklightCapBlock}). */
    public static final IntegerProperty CAPS = IntegerProperty.create("caps", 1, 3);
    private static final VoxelShape ONE = Block.box(3, 0, 3, 13, 12, 13), MORE = Block.box(1, 0, 1, 15, 13, 15);
    /** How far off new ones come up, in blocks each way, and how many spots are tried; one spore in this many ticks. */
    private static final int SPREAD = 2, TRIES = 24, SPORES = 120;

    public BlacklightCapBlock(Properties properties) {
        super(properties, ONE);
        registerDefaultState(stateDefinition.any().setValue(CAPS, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CAPS);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return state.getValue(CAPS) == 1 ? ONE : MORE; }

    // ------------------------------------------------------------------------------------------------ one more to them

    /** Whether the item in hand adds a cap to those at the block looked at (the same item, fewer than three there). */
    static boolean joins(BlockState state, BlockPlaceContext ctx) {
        return !ctx.isSecondaryUseActive() && ctx.getItemInHand().is(state.getBlock().asItem()) && state.getValue(CAPS) < 3;
    }

    /** The caps already at the place, on the floor or on a wall, with one more; null if there are none. */
    @Nullable
    static BlockState joined(BlockPlaceContext ctx) {
        BlockState there = ctx.getLevel().getBlockState(ctx.getClickedPos());
        boolean caps = there.is(ERElements.BLACKLIGHT_CAP.get()) || there.is(ERElements.WALL_BLACKLIGHT_CAP.get());
        return caps ? there.setValue(CAPS, Math.min(3, there.getValue(CAPS) + 1)) : null;
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) { return joins(state, ctx) || super.canBeReplaced(state, ctx); }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState there = joined(ctx);
        return there != null ? there : super.getStateForPlacement(ctx);
    }

    // ------------------------------------------------------------------------------------------------ growing

    private boolean fits(LevelReader level, BlockPos pos) {
        return level.getBlockState(pos).isAir() && canSurvive(defaultBlockState(), level, pos);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, boolean client) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-SPREAD, -1, -SPREAD), pos.offset(SPREAD, 1, SPREAD))) if (fits(level, p)) return true;
        return false;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) { return true; }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        int more = 1 + random.nextInt(2);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < TRIES && more > 0; i++) {
            p.setWithOffset(pos, random.nextInt(2 * SPREAD + 1) - SPREAD, random.nextInt(3) - 1, random.nextInt(2 * SPREAD + 1) - SPREAD);
            if (!fits(level, p)) continue;
            level.setBlockAndUpdate(p, defaultBlockState());
            more--;
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(SPORES) == 0) NeonPlantBlock.spore(level, pos, Neon.VIOLET, 0.6, random);
    }
}
