package com.explorationremix.world.surface.land;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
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
        int g0 = LandBlocks.ground(level, o.getX(), o.getZ()).getY();
        if (!LandBlocks.soil(level.getBlockState(new BlockPos(o.getX(), g0, o.getZ())))) return false;
        int radius = c.radius().sample(r), height = c.height().sample(r);
        double wob = r.nextDouble() * 6.283, wob2 = r.nextDouble() * 6.283;
        // the knoll: the soil swells over the old ground, its top grass
        int[][] rise = new int[2 * radius + 1][2 * radius + 1];
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double a = Math.atan2(dz, dx);
                double rr = radius * (1 + 0.15 * Math.sin(3 * a + wob) + 0.08 * Math.sin(5 * a + wob2));
                double d = Math.sqrt(dx * dx + dz * dz) / rr;
                if (d >= 1) continue;
                int x = o.getX() + dx, z = o.getZ() + dz;
                BlockPos g = LandBlocks.ground(level, x, z);
                if (Math.abs(g.getY() - g0) > 3 || !LandBlocks.soil(level.getBlockState(g))) continue;
                int up = (int) Math.round(height * Math.pow(1 - d * d, 1.3));
                if (up <= 0) continue;
                if (!LandBlocks.open(level.getBlockState(g.above(up)))) continue;
                rise[dx + radius][dz + radius] = up;
                level.setBlock(g, c.soil().getState(r, g), Block.UPDATE_CLIENTS);
                for (int k = 1; k < up; k++) level.setBlock(g.above(k), c.soil().getState(r, g.above(k)), Block.UPDATE_CLIENTS);
                level.setBlock(g.above(up), c.top().getState(r, g.above(up)), Block.UPDATE_CLIENTS);
            }
        }
        int topY = g0 + rise[radius][radius];
        // the old tree on the crown first, so the roots come out from under it and never cover its foot
        c.tree().ifPresent(t -> t.value().place(level, ctx.chunkGenerator(), r, new BlockPos(o.getX(), topY + 1, o.getZ())));
        // the roots: out from under the tree, down the knoll's flank a little proud of the soil, then clear of the old
        // ground in an arch past the knoll's foot (high enough to walk under at its top), and down into it at the end
        int n = c.roots().sample(r);
        double turn = r.nextDouble() * 6.283;
        for (int k = 0; k < n; k++) {
            double a = turn + k * 6.283 / Math.max(1, n) + (r.nextDouble() - 0.5) * 0.8;
            double ca = Math.cos(a), sa = Math.sin(a);
            double rr = radius * (1 + 0.15 * Math.sin(3 * a + wob) + 0.08 * Math.sin(5 * a + wob2));
            double from = 1.6, foot = Math.max(from + 1, rr), to = foot + c.reach().sample(r);
            double arch = 2.6 + r.nextDouble() * 1.4;
            boolean thick = r.nextInt(4) == 0;
            int lastX = Integer.MIN_VALUE, lastZ = 0, lastY = 0;
            for (double d = from; d <= to; d += 0.35) {
                int dx = (int) Math.floor(d * ca + 0.5), dz = (int) Math.floor(d * sa + 0.5);
                int x = o.getX() + dx, z = o.getZ() + dz;
                int up = Math.abs(dx) <= radius && Math.abs(dz) <= radius ? rise[dx + radius][dz + radius] : 0;
                int now = LandBlocks.ground(level, x, z).getY();
                int y;
                if (d < foot && up > 0) {
                    // on the knoll: a ridge a block proud of the soil by the tree, sinking flush toward the foot
                    y = now + (d < from + 0.45 * (foot - from) ? 1 : 0);
                } else {
                    double u = Math.min(1, (d - foot) / Math.max(1, to - foot));
                    y = now - up + (int) Math.round(-0.6 + arch * Math.sin(Math.PI * Math.min(1, u * 1.1)));
                }
                if (x == lastX && z == lastZ && y == lastY) continue;
                // no gaps: a step up or down from the last block fills the column between
                int from0 = lastX == Integer.MIN_VALUE ? y : Math.min(y, lastY), to0 = lastX == Integer.MIN_VALUE ? y : Math.max(y, lastY);
                for (int yy = from0; yy <= to0; yy++) root(level, r, c, new BlockPos(x, yy, z), ca, sa, yy != y);
                if (thick) root(level, r, c, new BlockPos(x + (Math.abs(ca) < Math.abs(sa) ? 1 : 0), y, z + (Math.abs(ca) >= Math.abs(sa) ? 1 : 0)), ca, sa, false);
                lastX = x;
                lastZ = z;
                lastY = y;
            }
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
    }
}
