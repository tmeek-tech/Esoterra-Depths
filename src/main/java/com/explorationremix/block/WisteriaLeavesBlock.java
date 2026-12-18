package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.ParticleUtils;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/**
 * Wisteria's flowering leaves (biome overhaul, Phase 2, 0.39.9), purple or white: leaves as vanilla's, that decay
 * away from a log as theirs do, with petals now and then drifting down from under them as a cherry's do (vanilla's
 * CherryLeavesBlock). Not a new wood (Taran's card: no new woods): wisteria trees are acacia logs under these.
 */
public class WisteriaLeavesBlock extends LeavesBlock {
    private final Supplier<? extends ParticleOptions> petals;

    public WisteriaLeavesBlock(Properties properties, Supplier<? extends ParticleOptions> petals) {
        super(properties);
        this.petals = petals;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        dropPetals(level, pos, random, petals.get(), 10);
    }

    // burns as vanilla's leaves do (its FireBlock sets 30 and 60 for every leaves block)
    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 60; }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 30; }

    /** A petal from under a block one tick in {@code oneIn}, where nothing solid lies under it. */
    public static void dropPetals(Level level, BlockPos pos, RandomSource random, ParticleOptions petal, int oneIn) {
        if (random.nextInt(oneIn) != 0) return;
        BlockPos below = pos.below();
        BlockState under = level.getBlockState(below);
        if (!isFaceFull(under.getCollisionShape(level, below), Direction.UP)) ParticleUtils.spawnParticleBelow(level, pos, random, petal);
    }
}
