package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.LandLayout;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:air} (0.46.0): keeps a try the more often the farther one of the {@link LandLayout}'s measures has
 * come from {@code from} (none, or {@code floor}) to {@code to} (every one). So a land's trees change on the way through it:
 * the golden grass has oaks where it leaves the green lands and acacias where it reaches the savanna. {@code from} may be the
 * greater of the two. Where the lands lie as the pack has them, everything is kept.
 */
public final class AirFilter extends PlacementFilter {
    public static final Codec<AirFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            LandLayout.Measure.CODEC.fieldOf("measure").forGetter(f -> f.measure),
            Codec.DOUBLE.fieldOf("from").forGetter(f -> f.from),
            Codec.DOUBLE.fieldOf("to").forGetter(f -> f.to),
            Codec.doubleRange(0, 1).optionalFieldOf("floor", 0.0).forGetter(f -> f.floor)
    ).apply(i, AirFilter::new));

    private final LandLayout.Measure measure;
    private final double from, to, floor;

    public AirFilter(LandLayout.Measure measure, double from, double to, double floor) {
        this.measure = measure;
        this.from = from;
        this.to = to;
        this.floor = floor;
    }

    /** The chance a try under this air is kept. */
    double keep(LandLayout.Air air) { return floor + (1 - floor) * measure.way(air, from, to); }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.generator().getBiomeSource())) return true;
        LandLayout.Air air = oracle.air(pos.getX(), pos.getZ());
        return air == null || random.nextDouble() < keep(air);
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.AIR.get(); }
}
