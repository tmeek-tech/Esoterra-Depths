package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:grove} (biome overhaul, 0.40.0): keeps a try with a chance read from one of the lands' noise
 * fields of the world's seed, so what it places gathers into groves with glades between them, flowers into drifts with
 * plain grass between, in place of the even scatter of 0.39.9 (Taran: "the flowers and trees are distributed
 * uniformly").
 *
 * <p>The field is {@code salt}'s noise (8 to 31; {@link LandBlocks#noise}, two octaves, its blobs about {@code size}
 * blocks across). The chance rises smoothly from nothing where the field reads {@code low} to every try where it
 * reads {@code high} ({@code invert}: the other way round, falling), never under {@code floor}, so a lone tree may
 * still stand in a glade. Several features reading the same field line up: tall trees in a grove's heart, the common
 * ones through it, bushes on its fringe, flowers in the glade. Two of these in a row keep a band of the field.
 */
public final class GroveFilter extends PlacementFilter {
    public static final Codec<GroveFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(8, 31).fieldOf("salt").forGetter(f -> f.salt),
            Codec.doubleRange(2, 4096).fieldOf("size").forGetter(f -> f.size),
            Codec.DOUBLE.fieldOf("low").forGetter(f -> f.low),
            Codec.DOUBLE.fieldOf("high").forGetter(f -> f.high),
            Codec.BOOL.optionalFieldOf("invert", false).forGetter(f -> f.invert),
            Codec.doubleRange(0, 1).optionalFieldOf("floor", 0.0).forGetter(f -> f.floor)
    ).apply(i, GroveFilter::new));

    private final int salt;
    private final double size, low, high, floor;
    private final boolean invert;

    public GroveFilter(int salt, double size, double low, double high, boolean invert, double floor) {
        this.salt = salt;
        this.size = size;
        this.low = low;
        this.high = high;
        this.invert = invert;
        this.floor = floor;
    }

    /** The chance a try at x z is kept (0 to 1). */
    public double keep(long seed, int x, int z) {
        double v = LandBlocks.noise(seed, salt).fbm2(x / size, z / size, 2);
        double t = high > low ? Mth.clamp((v - low) / (high - low), 0.0, 1.0) : v >= low ? 1.0 : 0.0;
        t = t * t * (3 - 2 * t);
        if (invert) t = 1 - t;
        return floor + (1 - floor) * t;
    }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        double k = keep(ctx.getLevel().getSeed(), pos.getX(), pos.getZ());
        return k >= 1.0 || random.nextDouble() < k;
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.GROVE.get(); }
}
