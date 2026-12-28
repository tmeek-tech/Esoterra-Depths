package com.explorationremix.block;

import com.explorationremix.world.lava.GalleryChanges;
import com.explorationremix.world.lava.LavaFlood;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * How warm a cobalt bloom is (0.47.0), which is its colour. Cobalt salts hold water while they are cool and are pink with
 * it; heat drives the water out and turns them violet and then blue, and they go back as they cool. So the Cobalt Gardens
 * tell the time of the Galleries' lava: pink through its calm, turning in the last minutes before the quakes begin, blue
 * as the lava climbs. Lava, fire or magma within a couple of blocks turns one blue anywhere.
 */
public final class CobaltHeat {
    private CobaltHeat() {}

    /** Cool and pink, then rose violet, then violet, then hot and blue. */
    public static final IntegerProperty HEAT = IntegerProperty.create("heat", 0, 3);
    /** How far off a heat source still warms a bloom, in blocks each way. */
    static final int NEAR = 2;

    /** How far a bloom's change of colour carries to the blooms round it, in blocks each way. */
    private static final int WAVE = 4;

    /**
     * A bloom's turn to look how warm it is. It goes one step toward it at a time, so that a garden turns through every
     * colour, and takes the blooms round it along: a bed turns together, in seconds, and the clients draw it again once
     * rather than once for each of its hundreds of blocks.
     */
    static void tick(BlockState state, ServerLevel level, BlockPos pos) {
        int warmth = GalleryChanges.inLayer(pos.getY()) ? LavaFlood.warmth(level) : 0;
        if (state.getValue(HEAT) == Math.max(beside(level, pos), warmth)) return;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-WAVE, -WAVE, -WAVE), pos.offset(WAVE, WAVE, WAVE))) {
            BlockState s = level.getBlockState(p);
            if (!s.hasProperty(HEAT)) continue;
            int now = s.getValue(HEAT), to = now == 3 && warmth == 3 ? 3 : Math.max(beside(level, p), warmth);
            if (now == to) continue;
            // the colour is no change to the terrain: the reset has nothing to put back
            GalleryChanges.setQuietly(level, p, s.setValue(HEAT, now < to ? now + 1 : now - 1), 2);
            level.updateNeighbourForOutputSignal(p, s.getBlock());
        }
    }

    /** The light a bloom gives, a little more the warmer it is. */
    static int light(BlockState state) { return 4 + 2 * state.getValue(HEAT); }

    /** What the blocks round it make of it: hot by lava, fire or magma, else cool. */
    private static int beside(BlockGetter level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-NEAR, -NEAR, -NEAR), pos.offset(NEAR, NEAR, NEAR))) {
            BlockState s = level.getBlockState(p);
            if (s.getFluidState().is(FluidTags.LAVA) || s.is(BlockTags.FIRE) || s.is(Blocks.MAGMA_BLOCK) || CampfireBlock.isLitCampfire(s)) return 3;
        }
        return 0;
    }
}
