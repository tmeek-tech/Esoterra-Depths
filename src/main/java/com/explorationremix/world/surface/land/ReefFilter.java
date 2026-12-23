package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.surface.land.SeaFloor.Sea;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:reef} (0.45.1): keeps a try over at least so much of a warm sea's reef ({@link SeaFloor#reef}). The
 * tall corals stand on the reefs with it, not out on the open sand.
 */
public final class ReefFilter extends PlacementFilter {
    public static final Codec<ReefFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(0, 1).fieldOf("least").forGetter(f -> f.least)
    ).apply(i, ReefFilter::new));

    private final double least;

    public ReefFilter(double least) { this.least = least; }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        return new SeaFloor(ctx.getLevel().getSeed()).reef(pos.getX(), pos.getZ(), Sea.WARM) >= least;
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.REEF.get(); }
}
