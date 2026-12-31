package com.explorationremix.world.surface;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.LandPlan;
import com.explorationremix.world.gen.SurfaceOracle;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

import java.util.List;

/**
 * {@code esoterra_depths:height_band} (biome overhaul, 0.39.8): keeps a feature to some of the land's height bands
 * ({@link HeightBands}), so a biome's trees can thin out toward its tree line, its flowers keep to its lowlands and
 * its rock come through near its tops. The band comes from the ground the pack's own noise makes under the column and
 * the climate there ({@code SurfaceOracle}), the same the sub-biomes go by; without the deep world, from the ground the
 * chunk has and a temperate climate.
 */
public final class HeightBandFilter extends PlacementFilter {
    public static final Codec<HeightBandFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            ExtraCodecs.nonEmptyList(HeightBands.Band.CODEC.listOf()).fieldOf("bands").forGetter(HeightBandFilter::bands)
    ).apply(i, HeightBandFilter::new));

    private final List<HeightBands.Band> bands;
    /** The bands for worlds without the deep world, by seed. */
    private static volatile HeightBands fallback;
    private static volatile long fallbackSeed;

    public HeightBandFilter(List<HeightBands.Band> bands) { this.bands = List.copyOf(bands); }

    public List<HeightBands.Band> bands() { return bands; }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        SurfaceOracle o = DeepWorld.installed() ? DeepWorld.oracle() : null;
        HeightBands hb = DeepWorld.bands();
        if (o != null && hb != null) return bands.contains(LandPlan.of(ctx.getLevel(), o).band(pos.getX(), pos.getZ(), hb));
        long seed = ctx.getLevel().getSeed();
        HeightBands f = fallback;
        if (f == null || fallbackSeed != seed) {
            f = new HeightBands(seed);
            fallbackSeed = seed;
            fallback = f;
        }
        int ground = ctx.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, pos.getX(), pos.getZ());
        return bands.contains(f.band(pos.getX(), pos.getZ(), ground - ctx.generator().getSeaLevel(), 0.0));
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.HEIGHT_BAND.get(); }
}
