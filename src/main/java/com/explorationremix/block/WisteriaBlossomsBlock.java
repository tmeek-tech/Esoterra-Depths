package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/**
 * The tip of a strand of wisteria's hanging blossoms (biome overhaul, Phase 2, 0.39.9): a hanging vine as the caves'
 * are (it never grows by itself, bone meal lengthens it), dropping a petal now and then. Unlike vanilla's vines it hangs
 * from leaves too, as the blossoms hang from the crowns they grow in (leaves give no sturdy face to hang from).
 */
public class WisteriaBlossomsBlock extends HangingVinesBlock {
    private final Supplier<? extends ParticleOptions> petals;

    public WisteriaBlossomsBlock(Properties properties, Supplier<? extends Block> body, Supplier<? extends ParticleOptions> petals) {
        super(properties, body);
        this.petals = petals;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        WisteriaLeavesBlock.dropPetals(level, pos, random, petals.get(), 14);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) { return hangs(level, pos) || super.canSurvive(state, level, pos); }

    /** Leaves above: the blossoms hang from a crown. */
    static boolean hangs(LevelReader level, BlockPos pos) { return level.getBlockState(pos.above()).is(BlockTags.LEAVES); }

    // burns as vanilla's vines do (15 and 100)
    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 100; }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 15; }

    /** The length of a strand above its tip. */
    public static class Plant extends HangingVinesPlantBlock {
        private final Supplier<? extends ParticleOptions> petals;

        public Plant(Properties properties, Supplier<? extends Block> head, Supplier<? extends ParticleOptions> petals) {
            super(properties, head);
            this.petals = petals;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            WisteriaLeavesBlock.dropPetals(level, pos, random, petals.get(), 30);
        }

        @Override
        public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) { return hangs(level, pos) || super.canSurvive(state, level, pos); }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 100; }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) { return 15; }
    }
}
