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
 * {@code radius} (a ragged dome, grass on top), an old tree stands on its crown ({@code tree}), and its roots come out of
 * the knoll's sides, arch over the ground a block or three clear of it and dive back in {@code reach} blocks past the
 * knoll's foot, so a walk through the wood goes over and under them. Roots replace only air, plants and soil.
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
        // the roots: out of the knoll's sides, over the ground in an arch, and down into it past the foot
        int n = c.roots().sample(r);
        double turn = r.nextDouble() * 6.283;
        for (int k = 0; k < n; k++) {
            double a = turn + k * 6.283 / Math.max(1, n) + (r.nextDouble() - 0.5) * 0.8;
            double ca = Math.cos(a), sa = Math.sin(a);
            double from = radius * 0.35, to = radius + c.reach().sample(r);
            double arch = 1.5 + r.nextDouble() * 2.0;
            int thick = r.nextInt(3) == 0 ? 2 : 1;
            for (double s = from; s <= to; s += 0.35) {
                double t = (s - from) / (to - from);
                int x = o.getX() + (int) Math.floor(s * ca + 0.5), z = o.getZ() + (int) Math.floor(s * sa + 0.5);
                int gy = LandBlocks.ground(level, x, z).getY();
                // just under the knoll's skin at first, arching clear of the ground, then a block into it at the end
                double over = -1.0 + (arch + 1.0) * Math.sin(Math.PI * Math.min(1, t * 1.15)) - (t > 0.85 ? (t - 0.85) * 12 : 0);
                int y = gy + (int) Math.round(over);
                for (int tx = 0; tx < thick; tx++) {
                    for (int ty = 0; ty < thick; ty++) {
                        BlockPos p = new BlockPos(x + (Math.abs(ca) < Math.abs(sa) ? tx : 0), y - ty, z + (Math.abs(ca) >= Math.abs(sa) ? tx : 0));
                        BlockState here = level.getBlockState(p);
                        if (!(LandBlocks.open(here) || LandBlocks.soil(here))) continue;
                        BlockState log = c.root().getState(r, p);
                        if (log.hasProperty(RotatedPillarBlock.AXIS))
                            log = log.setValue(RotatedPillarBlock.AXIS, Math.abs(ca) >= Math.abs(sa) ? Direction.Axis.X : Direction.Axis.Z);
                        level.setBlock(p, log, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        // the old tree on the crown
        c.tree().ifPresent(t -> t.value().place(level, ctx.chunkGenerator(), r, new BlockPos(o.getX(), topY + 1, o.getZ())));
        return true;
    }
}
