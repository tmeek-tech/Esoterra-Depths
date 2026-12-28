package com.explorationremix.block;

import com.explorationremix.registry.ERSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * The ore of a natural nuclear reactor (0.47.0), as the one at Oklo in Gabon was some two billion years ago: uranium rich
 * enough that the water soaking through it set it going. The water slowed the neutrons and kept it running, until its own
 * heat boiled the water off and it stopped; then it cooled, the water came back and it woke again. Oklo ran half an hour
 * and rested two and a half, over and over for some hundred and fifty thousand years. Here a turn takes five minutes, and
 * it is awake for the same share of it: fifty seconds, its cracks burning blue under the water, and asleep the rest.
 *
 * <p>It only wakes with water beside it. Every reactor in a world keeps the same time ({@link Rhythm}), so all of one hall
 * wakes together; each block starts a moment after its neighbours, so the light runs through the ore.
 */
public class ReactorPitchblendeBlock extends Block {
    public static final BooleanProperty AWAKE = BooleanProperty.create("awake");
    /** The light it gives awake. */
    public static final int LIGHT = 15;

    /** The reactors' clock: a pure function of the game time. */
    public static final class Rhythm {
        private Rhythm() {}

        /** Five minutes from one waking to the next, fifty seconds of it awake: Oklo's one part in six. */
        public static final int TURN = 6000, AWAKE_FOR = 1000;

        public static boolean awake(long time) { return Math.floorMod(time, (long) TURN) < AWAKE_FOR; }

        /** Ticks until it next wakes or falls asleep, at least 1. */
        public static int untilChange(long time) {
            int t = (int) Math.floorMod(time, (long) TURN);
            return t < AWAKE_FOR ? AWAKE_FOR - t : TURN - t;
        }

        /** How far awake it is, 0 to 1, for its light to come up and die down by: a few seconds at each end. */
        public static float glow(double time) {
            double t = time - Math.floor(time / TURN) * TURN;
            double up = t / 60, down = (AWAKE_FOR + 80 - t) / 80;
            return (float) Math.max(0, Math.min(1, Math.min(up, down)));
        }
    }

    public ReactorPitchblendeBlock(Properties properties) {
        super(properties.randomTicks().lightLevel(s -> s.getValue(AWAKE) ? LIGHT : 0));
        registerDefaultState(stateDefinition.any().setValue(AWAKE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(AWAKE); }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this)) level.scheduleTick(pos, this, 20);
    }

    /** One that has lost its place in the clock (cut out and pasted by another mod, say) finds it again at a random tick. */
    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) tick(state, level, pos, random);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        long now = level.getGameTime();
        boolean awake = Rhythm.awake(now) && soaked(level, pos);
        if (awake != state.getValue(AWAKE)) {
            level.setBlock(pos, state.setValue(AWAKE, awake), 3);
            if (awake && random.nextInt(4) == 0)
                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.35F, 0.5F + 0.2F * random.nextFloat());
        }
        level.scheduleTick(pos, this, Rhythm.untilChange(now) + 1 + random.nextInt(50));
    }

    /** Whether water stands against any side of it. */
    static boolean soaked(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (var d : net.minecraft.core.Direction.values()) if (level.getFluidState(p.setWithOffset(pos, d)).is(FluidTags.WATER)) return true;
        return false;
    }

    /** Awake, it hums and boils the water on it: strings of bubbles, and steam where they break the surface. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(AWAKE)) return;
        if (random.nextInt(260) == 0)
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, ERSounds.REACTOR_HUM.get(), SoundSource.BLOCKS, 1.0F, 0.9F + 0.15F * random.nextFloat(), false);
        BlockPos.MutableBlockPos p = pos.above().mutable();
        if (!level.getFluidState(p).is(FluidTags.WATER)) return;
        for (int i = 0; i < 2; i++)
            level.addParticle(ParticleTypes.BUBBLE_COLUMN_UP, pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(), 0, 0.04, 0);
        if (random.nextInt(3) != 0) return;
        int up = 0;
        while (up < 12 && level.getFluidState(p).is(FluidTags.WATER)) { p.move(0, 1, 0); up++; }
        if (level.getBlockState(p).isAir())
            level.addParticle(ParticleTypes.CLOUD, p.getX() + random.nextDouble(), p.getY() + 0.1, p.getZ() + random.nextDouble(), 0, 0.03 + 0.03 * random.nextDouble(), 0);
    }

    /** A comparator reads whether it is awake. */
    @Override
    public boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) { return state.getValue(AWAKE) ? 15 : 0; }
}
