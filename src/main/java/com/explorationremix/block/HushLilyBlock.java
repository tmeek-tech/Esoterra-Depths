package com.explorationremix.block;

import com.explorationremix.registry.ERSculkPlants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The hush lily (0.51.1): bone petals round a small light, open while it is quiet. What a sculk sensor would hear within
 * {@link #HEARS} blocks folds it shut and puts its light out ({@link HushLilyBlockEntity} listens), the nearest first, so
 * that the dark runs out from a noise over a hall. After {@link #QUIET} ticks without another it opens again. A player who
 * sneaks past leaves them lit; where they go out far off, something else is walking.
 */
public class HushLilyBlock extends CavePlantBlock implements EntityBlock {
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    /** Its light while it is open. */
    public static final int LIGHT = 6;
    /** How many blocks a sound's ring of light runs through the sculk's plants in a tick (client.SculkRipples): the lilies fold as it comes. */
    public static final float SPEED = 0.7F;
    /** How far it hears, in blocks, and how long it stays shut after the last sound, in ticks, and up to how much longer. */
    public static final int HEARS = 12, QUIET = 160, AND_MORE = 60;

    public HushLilyBlock(Properties properties, VoxelShape shape) {
        super(properties.lightLevel(s -> s.getValue(OPEN) ? LIGHT : 0), shape);
        registerDefaultState(stateDefinition.any().setValue(OPEN, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(OPEN); }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new HushLilyBlockEntity(pos, state); }

    /** Set by hand it is shut, and opens once it has been left alone. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState state = super.getStateForPlacement(ctx);
        return state == null ? null : state.setValue(OPEN, false);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && !state.getValue(OPEN) && !old.is(this)) level.scheduleTick(pos, this, QUIET);
    }

    /** An open one's turn to fold has come, or a shut one's to look whether it has been quiet for long enough. */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(OPEN)) {
            level.setBlock(pos, state.setValue(OPEN, false), Block.UPDATE_CLIENTS);
            level.scheduleTick(pos, this, QUIET + random.nextInt(AND_MORE));
            return;
        }
        long wait = level.getBlockEntity(pos, ERSculkPlants.HUSH_LILY_TILE.get()).map(HushLilyBlockEntity::quietIn).orElse(0L);
        if (wait > 0) level.scheduleTick(pos, this, (int) wait + random.nextInt(AND_MORE));
        else level.setBlock(pos, state.setValue(OPEN, true), Block.UPDATE_CLIENTS);
    }
}
