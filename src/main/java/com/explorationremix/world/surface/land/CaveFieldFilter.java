package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.surface.CaveFields;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * {@code esoterra_depths:cave_field} (biome overhaul, Phase 2, 0.39.9): only where one of the Upper Caves' own noise
 * fields ({@link CaveFields}) lies between {@code min} and {@code max} over the column: the Rootheave Wood's knolls
 * round the Root Vaults' mouths but not over them, so the ravine mouths open between the knolls.
 */
public final class CaveFieldFilter extends PlacementFilter {
    public static final Codec<CaveFieldFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            CaveFields.Field.CODEC.fieldOf("field").forGetter(f -> f.field),
            Codec.DOUBLE.fieldOf("min").forGetter(f -> f.min),
            Codec.DOUBLE.fieldOf("max").forGetter(f -> f.max)
    ).apply(i, CaveFieldFilter::new));

    private final CaveFields.Field field;
    private final double min, max;
    private static volatile CaveFields fields;
    private static volatile long fieldsSeed;

    public CaveFieldFilter(CaveFields.Field field, double min, double max) {
        this.field = field;
        this.min = min;
        this.max = max;
    }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        long seed = ctx.getLevel().getSeed();
        CaveFields f = fields;
        if (f == null || fieldsSeed != seed) {
            f = new CaveFields(seed);
            fieldsSeed = seed;
            fields = f;
        }
        double v = f.value(field, pos.getX(), pos.getZ());
        return v >= min && v < max;
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.CAVE_FIELD.get(); }
}
