package com.explorationremix.world.surface.land;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.surface.tree.TreeBuilderFeature;
import com.explorationremix.world.terrain.UpperShapes;
import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.AbstractHugeMushroomFeature;
import net.minecraft.world.level.levelgen.feature.BambooFeature;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.IceSpikeFeature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.stream.Stream;

/**
 * The ways into the caves, as what shapes and plants the land sees them (0.45.8, Taran: "tune cave entrances to each biome
 * so that caves fit naturally into the landscape"). From 0.39.9 to 0.45.7 the rules that turn cliffs into bare rock took
 * every opening for a cliff and laid a collar of grey stone round it, two blocks wide in the temperate lands and six in
 * the cold ones. An opening is no cliff: its floor ({@link UpperShapes#sunken}) is left out of the slopes. And since the
 * land's grass runs down into the openings now, its trees would follow and hide them: they keep out ({@link #clear}).
 * Since 0.45.9 they stand in no way in at all, the level ones before the mountains' caves too, and spikes of ice, which are wide
 * at the foot, keep a few blocks further off.
 */
public final class CaveMouths {
    private CaveMouths() {}

    /** The least trunk that keeps out of the ways in: a bush may stand there, a tree not. */
    private static final int TRUNK = 3;
    /**
     * How far off an opening the spikes of ice stand, and the middles of Immersive Weathering's clusters of icicles, eight blocks
     * wide each way: they stand up from the ground in the open too, and in a row before an ice cave they looked put there (0.48.9).
     * The caves hang icicles of their own along the brow.
     */
    private static final double SPIKE = 3, CLUSTER = 9;
    private static final ResourceLocation ICICLES = new ResourceLocation("immersive_weathering", "icicle_cluster");
    /** How far a placed feature keeps off the openings: trees, bamboo and giant mushrooms out of them, NaN for what does not care. */
    private static final Map<PlacedFeature, Double> ROOM = new MapMaker().weakKeys().makeMap();

    /**
     * True where the ground at a column (its top block at {@code top}) is the floor of a way into the caves, which the land's own
     * rules for cliffs leave alone. Not in the hollow before a cave of the bare mountains, though: its sides are as steep and as bare
     * as all the slopes round it (0.48.9; until then grass lay on its ledges and on none of theirs).
     */
    static boolean sunken(WorldGenLevel level, int x, int z, int top) {
        UpperShapes sh = shapes(level);
        return sh != null && sh.sunken(x, z, top) && !sh.rockyHollow(x, z);
    }

    /** The deep overworld's shapes, or null in any other world. */
    static UpperShapes shapes(WorldGenLevel level) {
        return DeepWorld.installed() && level.getMinBuildHeight() == DeepWorld.floorY() ? DeepWorld.shapes() : null;
    }

    /** The spots a placed feature may start from: trees, bamboo, giant mushrooms and spikes of ice keep out of the ways in. */
    public static Stream<BlockPos> clear(Stream<BlockPos> spots, PlacementContext ctx) {
        PlacedFeature top = ctx.topFeature().orElse(null);
        if (top == null || !DeepWorld.installed()) return spots;
        double room = ROOM.computeIfAbsent(top, CaveMouths::room);
        if (room != room) return spots;
        UpperShapes sh = shapes(ctx.getLevel());
        return sh == null ? spots : spots.filter(p -> !sh.sunken(p.getX(), p.getZ(), p.getY() - 1) && sh.openingOut(p.getX(), p.getZ()) > room);
    }

    private static double room(PlacedFeature f) {
        if (f.getFeatures().anyMatch(c -> c.feature() instanceof IceSpikeFeature)) return SPIKE;
        if (f.getFeatures().anyMatch(c -> ICICLES.equals(ForgeRegistries.FEATURES.getKey(c.feature())))) return CLUSTER;
        return f.getFeatures().anyMatch(CaveMouths::tall) ? 0 : Double.NaN;
    }

    private static boolean tall(ConfiguredFeature<?, ?> f) {
        if (f.feature() instanceof TreeFeature && f.config() instanceof TreeConfiguration t)
            return t.trunkPlacer.getTreeHeight(RandomSource.create(0)) >= TRUNK;
        return f.feature() instanceof TreeBuilderFeature || f.feature() instanceof GiantMushroomFeature
                || f.feature() instanceof AbstractHugeMushroomFeature || f.feature() instanceof BambooFeature;
    }
}
