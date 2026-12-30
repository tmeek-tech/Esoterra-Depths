package com.explorationremix.world.surface.land;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.structure.BuildingLand;
import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;

import java.util.Map;
import java.util.stream.Stream;

/**
 * Where people build they clear the ground (0.49.4): the land's boulders, crags, pools and knolls keep off the houses and off the streets
 * between them. They are laid before anything is built, so boulders of granite stood in the middle of a village's streets and right before its
 * doors, and a house set down on one had the rest of it lean against its wall.
 */
public final class Plots {
    private Plots() {}

    /** How many blocks stay free between one of these and a building or a street. */
    private static final int GAP = 2;
    /** How far a placed feature reaches out from where it starts, -1 for one that lies wherever it likes. */
    private static final Map<PlacedFeature, Integer> WIDE = new MapMaker().weakKeys().makeMap();

    /** The spots a placed feature may start from: what is large and laid on the ground keeps off what is built there. */
    public static Stream<BlockPos> clear(Stream<BlockPos> spots, PlacementContext ctx) {
        PlacedFeature top = ctx.topFeature().orElse(null);
        if (top == null || !DeepWorld.installed()) return spots;
        int wide = WIDE.computeIfAbsent(top, f -> f.getFeatures().mapToInt(Plots::wide).max().orElse(-1));
        if (wide < 0) return spots;
        int r = wide + GAP;
        return spots.filter(p -> !BuildingLand.taken(ctx.getLevel(), p.getX() - r, p.getZ() - r, p.getX() + r, p.getZ() + r));
    }

    private static int wide(ConfiguredFeature<?, ?> f) {
        // (a boulder is up to a fifth longer than its radius)
        if (f.config() instanceof BoulderFeature.Config c) return (int) Math.ceil((c.radius().getMaxValue() + 0.6) * 1.2);
        if (f.config() instanceof RootKnollFeature.Config c) return c.radius().getMaxValue() + 1;
        if (f.config() instanceof CalciteTerracesFeature.Config c) return c.radius().getMaxValue() + 1;
        if (f.config() instanceof MountainRockFeature.Config) return 12;
        return f.config() instanceof MountainPoolFeature.Config ? BasinShape.REACH : -1;
    }
}
