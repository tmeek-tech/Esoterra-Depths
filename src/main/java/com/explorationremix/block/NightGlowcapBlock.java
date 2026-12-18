package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The pale glowcaps of the darkest woods (biome overhaul, Phase 2, 0.39.9; the doc's "glowcaps lit at night"): small
 * pale mushrooms that glow a soft light blue at night and are plain by day (Taran's card: soft light blue, night only).
 * Each wakes or sleeps on its own random tick, so at dusk a wood lights up cap by cap over a minute or two, and goes out
 * the same way at dawn. Under the ground, where no day comes, they keep whichever look they had.
 */
public class NightGlowcapBlock extends CavePlantBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** Its light at night. */
    public static final int LIGHT = 6;

    public NightGlowcapBlock(Properties properties, VoxelShape shape) {
        super(properties.randomTicks().lightLevel(s -> s.getValue(LIT) ? LIGHT : 0), shape);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = super.getStateForPlacement(ctx);
        return s == null ? null : s.setValue(LIT, night(ctx.getLevel(), ctx.getClickedPos()));
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) return;
        boolean lit = night(level, pos);
        if (lit != state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, lit), Block.UPDATE_CLIENTS);
    }

    /** Night over the cap: the sky dark enough that vanilla counts it night. */
    static boolean night(Level level, BlockPos pos) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime() && level.isNight();
    }
}
