package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.LandPlan;
import com.explorationremix.world.gen.SurfaceOracle;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:near_land} (biome overhaul, Phase 6, 0.45.0): only where one of {@code biomes} lies within
 * {@code reach} blocks. A beach is one biome all round the world; with this, palms stand on it by warm seas and hot lands
 * only. The lands are looked up in the world's own plan, so ground that isn't made yet can be asked for.
 *
 * <p>With {@code lands} (0.46.0) it asks for the lands alone, whichever of its sub-biomes lies there: a parent land or one that
 * the layout places. That needs no look at the ground, and costs a small part of the other.
 */
public final class NearLandFilter extends PlacementFilter {
    public static final Codec<NearLandFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(f -> f.biomes),
            Codec.intRange(8, 256).fieldOf("reach").forGetter(f -> f.reach),
            Codec.BOOL.optionalFieldOf("lands", false).forGetter(f -> f.lands)
    ).apply(i, NearLandFilter::new));

    private final HolderSet<Biome> biomes;
    private final int reach;
    private final boolean lands;

    public NearLandFilter(HolderSet<Biome> biomes, int reach, boolean lands) {
        this.biomes = biomes;
        this.reach = reach;
        this.lands = lands;
    }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.generator().getBiomeSource())) return false;
        LandPlan plan = LandPlan.of(ctx.getLevel(), oracle);
        for (int k = 0; k < 16; k++) {
            double a = Math.PI * k / 8, r = k % 2 == 0 ? reach : reach * 0.55;
            int x = pos.getX() + (int) (r * Math.cos(a)), z = pos.getZ() + (int) (r * Math.sin(a));
            if (biomes.contains(lands ? plan.land(x, z) : plan.biome(x, z))) return true;
        }
        return false;
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.NEAR_LAND.get(); }
}
