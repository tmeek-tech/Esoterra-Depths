package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Deep Gardens' mushroom that gives off ultraviolet (0.47.0). It is a plant like the caves' others, on any floor with a
 * solid top; what its light does to the minerals round it is Esoterra: Core's to show (the block tag
 * {@code esoterra_core:gives_ultraviolet}). Bone meal spreads it: one or two more come up on the floor beside it, so a few
 * carried home become a garden.
 */
public class BlacklightCapBlock extends CavePlantBlock implements BonemealableBlock {
    /** How far off new ones come up, in blocks each way, and how many spots are tried. */
    private static final int SPREAD = 2, TRIES = 24;

    public BlacklightCapBlock(Properties properties, VoxelShape shape) { super(properties, shape); }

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
}
