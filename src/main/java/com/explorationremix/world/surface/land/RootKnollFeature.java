package com.explorationremix.world.surface.land;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.List;
import java.util.Optional;

/**
 * {@code esoterra_depths:root_knoll} (biome overhaul, Phase 2, 0.39.9): the Rootheave Wood's ground, heaved into a knoll
 * by a giant's roots (Taran's card: knolls with arching oak-wood roots). The soil swells {@code height} blocks over
 * {@code radius} (a ragged dome, grass on top), an old tree stands on its crown ({@code tree}), and its roots run out
 * from under it down the knoll's flanks, then arch over the old ground past the knoll's foot (two or three blocks clear
 * at the top) and dive back in {@code reach} blocks out, so a walk through the wood goes over and under them. Roots
 * replace only air, plants and soil. (The first build laid the roots over the knoll's own top: they followed the risen
 * ground, so the arches stood on the dome and hid it under wood.)
 */
public final class RootKnollFeature extends Feature<RootKnollFeature.Config> {
    public record Config(BlockStateProvider top, BlockStateProvider soil, BlockStateProvider root, IntProvider radius, IntProvider height,
                         IntProvider roots, IntProvider reach, Optional<Holder<ConfiguredFeature<?, ?>>> tree) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockStateProvider.CODEC.fieldOf("top").forGetter(Config::top),
                BlockStateProvider.CODEC.fieldOf("soil").forGetter(Config::soil),
                BlockStateProvider.CODEC.fieldOf("root").forGetter(Config::root),
                IntProvider.codec(3, 12).fieldOf("radius").forGetter(Config::radius),
                IntProvider.codec(1, 8).fieldOf("height").forGetter(Config::height),
                IntProvider.codec(0, 10).fieldOf("roots").forGetter(Config::roots),
                IntProvider.codec(1, 8).fieldOf("reach").forGetter(Config::reach),
                ConfiguredFeature.CODEC.optionalFieldOf("tree").forGetter(Config::tree)
        ).apply(i, Config::new));
    }

    public RootKnollFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        BlockPos base = LandBlocks.ground(level, o.getX(), o.getZ());
        if (!LandBlocks.soil(level.getBlockState(base))) return false;
        int radius = c.radius().sample(r), height = c.height().sample(r);
        double wob = r.nextDouble() * 6.283, wob2 = r.nextDouble() * 6.283;
        // Check the whole footing before moving any soil. A tree next door can already reach over it.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos g = LandBlocks.ground(level, base.getX() + dx, base.getZ() + dz);
                int slope = g.getY() - base.getY();
                if (Math.abs(slope) > 2 || slope >= height || !LandBlocks.soil(level.getBlockState(g))
                        || !room(level, g, height - slope + 3)) return false;
            }
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double rr = radiusAt(radius, Math.atan2(dz, dx), wob, wob2);
                if (dx * dx + dz * dz >= rr * rr) continue;
                BlockPos g = LandBlocks.ground(level, base.getX() + dx, base.getZ() + dz);
                int slope = g.getY() - base.getY();
                if (Math.abs(slope) > 3 || !LandBlocks.soil(level.getBlockState(g))) continue;
                int up = KnollShape.rise(dx, dz, rr, height, slope);
                if (up <= 0 || !room(level, g, up)) continue;
                for (int k = 0; k < up; k++) level.setBlock(g.above(k), c.soil().getState(r, g.above(k)), Block.UPDATE_CLIENTS);
                level.setBlock(g.above(up), c.top().getState(r, g.above(up)), Block.UPDATE_CLIENTS);
                LandBlocks.checkPlants(level, g.above(up));
            }
        }
        // If the trunk cannot grow, leave the grassy hill without orphaned roots.
        if (c.tree().isPresent() && !c.tree().get().value().place(level, ctx.chunkGenerator(), r, base.above(height + 1))) return true;
        int n = c.roots().sample(r);
        double turn = r.nextDouble() * 2 * Math.PI;
        for (int k = 0; k < n; k++) {
            double a = turn + k * 2 * Math.PI / n + (r.nextDouble() - 0.5) * 0.8;
            double ca = Math.cos(a), sa = Math.sin(a);
            double foot = radiusAt(radius, a, wob, wob2);
            int span = c.reach().sample(r);
            double arch = 2.6 + r.nextDouble() * 1.4;
            // Keep the entire root in the neighbourhood where a feature can write.
            double to = Math.min(15, foot + span);
            if (to - foot < 1) continue;
            BlockPos anchor = LandBlocks.ground(level, base.getX() + (int) Math.round(to * ca),
                    base.getZ() + (int) Math.round(to * sa));
            if (!LandBlocks.soil(level.getBlockState(anchor))) continue;
            var path = KnollShape.root(base, height, anchor, to - foot, arch);
            if (path.isEmpty() || !clearPath(level, path)) continue;
            BlockPos last = path.get(0);
            for (BlockPos p : path) {
                root(level, r, c, p, ca, sa, p.getY() != last.getY());
                last = p;
            }
        }
        return true;
    }

    private static double radiusAt(int radius, double angle, double wob, double wob2) {
        return radius * (1 + 0.15 * Math.sin(3 * angle + wob) + 0.08 * Math.sin(5 * angle + wob2));
    }

    private static boolean room(WorldGenLevel level, BlockPos ground, int height) {
        if (ground.getY() + height >= level.getMaxBuildHeight()) return false;
        for (int i = 1; i <= height; i++) if (!LandBlocks.open(level.getBlockState(ground.above(i)))) return false;
        return true;
    }

    /** A root may meet the trunk or another root. Never cut a gap in one to skip a rock or a stream. */
    private static boolean clearPath(WorldGenLevel level, List<BlockPos> path) {
        for (BlockPos p : path) {
            BlockState s = level.getBlockState(p);
            if (!s.is(BlockTags.LOGS) && !LandBlocks.open(s) && !LandBlocks.soil(s)) return false;
        }
        return true;
    }

    /** One block of a root, along its run (or upright where it climbs or falls), on air, plants or soil only. */
    private static void root(WorldGenLevel level, RandomSource r, Config c, BlockPos p, double ca, double sa, boolean upright) {
        BlockState here = level.getBlockState(p);
        if (!(LandBlocks.open(here) || LandBlocks.soil(here))) return;
        BlockState log = c.root().getState(r, p);
        if (log.hasProperty(RotatedPillarBlock.AXIS))
            log = log.setValue(RotatedPillarBlock.AXIS, upright ? Direction.Axis.Y : Math.abs(ca) >= Math.abs(sa) ? Direction.Axis.X : Direction.Axis.Z);
        level.setBlock(p, log, Block.UPDATE_CLIENTS);
        LandBlocks.checkPlants(level, p);
    }
}
