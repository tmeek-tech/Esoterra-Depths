package com.explorationremix.world.surface;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:edge_depth}: trees thicken from open land into the woods. Invert for grass on the
 * open side, or combine two ramps to keep shrubs between them. Outside an edge neither ramp places anything.
 */
public final class EdgeDepthFilter extends PlacementFilter {
    public static final Codec<EdgeDepthFilter> CODEC = Ramp.CODEC.xmap(EdgeDepthFilter::new, f -> f.ramp).codec();
    private final Ramp ramp;

    private EdgeDepthFilter(Ramp ramp) { this.ramp = ramp; }

    record Ramp(double low, double high, boolean invert, double floor) {
        static final MapCodec<Ramp> CODEC = RecordCodecBuilder.<Ramp>mapCodec(i -> i.group(
                Codec.doubleRange(0, 1).fieldOf("low").forGetter(Ramp::low),
                Codec.doubleRange(0, 1).fieldOf("high").forGetter(Ramp::high),
                Codec.BOOL.optionalFieldOf("invert", false).forGetter(Ramp::invert),
                Codec.doubleRange(0, 1).optionalFieldOf("floor", 0.0).forGetter(Ramp::floor)
        ).apply(i, Ramp::new)).flatXmap(Ramp::validate, Ramp::validate);

        private DataResult<Ramp> validate() {
            return low <= high ? DataResult.success(this) : DataResult.error(() -> "edge_depth needs low <= high");
        }

        double keep(double depth) {
            if (depth < 0) return 0;
            double t = depth >= high ? 1 : depth <= low ? 0 : (depth - low) / (high - low);
            t = t * t * (3 - 2 * t);
            return floor + (1 - floor) * (invert ? 1 - t : t);
        }
    }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.generator().getBiomeSource())) return false;
        SubBiomes subs = oracle.subBiomes();
        if (subs == null) return false;
        int x = (pos.getX() & ~3) + 2, z = (pos.getZ() & ~3) + 2;
        double chance = ramp.keep(subs.edgeDepth(oracle.parent(x, z), oracle.biome(x, z), x, z));
        return chance >= 1 || chance > 0 && random.nextDouble() < chance;
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.EDGE_DEPTH.get(); }
}
