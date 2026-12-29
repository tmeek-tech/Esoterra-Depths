package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * The cap of a giant glow cap, in one of the four neon colours. Since 0.48.3 it is made as a giant Blacklight Cap's is
 * ({@link GiantBlacklightCapBlock}, whose gills and rim it shares): glowing gills that run outward from the stem under a
 * soft skin, whose lowest blocks end in the lit edges of the gills. Taran, 2026-12-28: "I think the giant glow caps could
 * get an overhaul to look more like the giant blacklight caps, as long as the blacklight caps are still distinct."
 * A cap grown before has neither gills nor a rim, so it is all skin, as it was.
 */
public class GlowCapBlock extends NeonBlock {
    public static final IntegerProperty GILLS = GiantBlacklightCapBlock.GILLS;
    public static final BooleanProperty RIM = GiantBlacklightCapBlock.RIM;
    /** What light a cap gives. */
    public static final int LIGHT = 13;

    public GlowCapBlock(Properties properties) {
        super(properties.lightLevel(s -> LIGHT));
        registerDefaultState(defaultBlockState().setValue(GILLS, 0).setValue(RIM, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(GILLS, RIM);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) { return GiantBlacklightCapBlock.placed(defaultBlockState(), ctx); }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return GiantBlacklightCapBlock.edged(state, dir, other);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) { return GiantBlacklightCapBlock.turned(state, rot); }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) { return GiantBlacklightCapBlock.mirrored(state, mirror); }
}
