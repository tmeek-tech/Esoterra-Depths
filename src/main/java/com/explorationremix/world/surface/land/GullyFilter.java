package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:gully} (0.44.0): keeps a try whose column lies between {@code from} and {@code to} blocks from
 * the middle of the Fern Gullies' nearest stream ({@link GullyField}). The tree ferns stand along the water with it and the
 * tall trees back from the rim, so a ravine lies open from end to end.
 */
public final class GullyFilter extends PlacementFilter {
    public static final Codec<GullyFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(0, 64).optionalFieldOf("from", 0.0).forGetter(f -> f.from),
            Codec.doubleRange(0, 1 << 20).optionalFieldOf("to", (double) (1 << 20)).forGetter(f -> f.to)
    ).apply(i, GullyFilter::new));

    private final double from, to;

    public GullyFilter(double from, double to) {
        this.from = from;
        this.to = to;
    }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        GullyField.Stream s = FernGullyFeature.stream(ctx.getLevel().getSeed(), pos.getX() + 0.5, pos.getZ() + 0.5, Math.max(from, Math.min(to, 40)));
        double d = s == null ? Double.MAX_VALUE : s.distance();
        return d >= from && (d <= to || to >= 1 << 20);
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.GULLY.get(); }
}
