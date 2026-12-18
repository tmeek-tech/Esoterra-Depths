package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:near_water} (biome overhaul, Phase 2, 0.39.9): only on a bank, where water lies at the
 * ground's level or a block under it within {@code radius} blocks, and the ground stands no more than {@code above}
 * blocks over the sea: the doc's wisteria along temperate rivers. Placed after a heightmap.
 */
public final class NearWaterFilter extends PlacementFilter {
    public static final Codec<NearWaterFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 16).fieldOf("radius").forGetter(f -> f.radius),
            Codec.intRange(0, 64).optionalFieldOf("above", 6).forGetter(f -> f.above)
    ).apply(i, NearWaterFilter::new));

    private final int radius, above;

    public NearWaterFilter(int radius, int above) {
        this.radius = radius;
        this.above = above;
    }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        int sea = ctx.generator().getSeaLevel();
        if (pos.getY() - sea > above || pos.getY() < sea - 1) return false;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                if (dx * dx + dz * dz > radius * radius) continue;
                for (int dy = -2; dy <= 0; dy++) {
                    if (ctx.getLevel().getFluidState(m.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz)).is(FluidTags.WATER)) return true;
                }
            }
        }
        return false;
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.NEAR_WATER.get(); }
}
