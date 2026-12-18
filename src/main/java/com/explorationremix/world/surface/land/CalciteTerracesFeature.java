package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/**
 * {@code esoterra_depths:calcite_terraces} (biome overhaul, Phase 2, 0.39.9): the Calcite Terraces' white terraces
 * stepping down a slope into clear pools (the doc: like the Ivory Root Cavern's, after WWOO's Pamukkale). Over a ragged
 * disc of {@code radius} the ground is cut into steps {@code step} blocks high along its own contours; each step is a
 * shallow pool held in by a calcite lip along its downhill edge, so the pools brim one over the next. Only on a slope:
 * where the ground over the disc falls less than {@code least_fall} blocks, nothing.
 */
public final class CalciteTerracesFeature extends Feature<CalciteTerracesFeature.Config> {
    public record Config(BlockStateProvider stone, IntProvider radius, int step, int leastFall) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockStateProvider.CODEC.fieldOf("stone").forGetter(Config::stone),
                IntProvider.codec(4, 15).fieldOf("radius").forGetter(Config::radius),
                Codec.intRange(1, 3).optionalFieldOf("step", 1).forGetter(Config::step),
                Codec.intRange(0, 16).optionalFieldOf("least_fall", 3).forGetter(Config::leastFall)
        ).apply(i, Config::new));
    }

    public CalciteTerracesFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        int rad = c.radius().sample(r), w = 2 * rad + 1;
        Perlin n = LandBlocks.noise(level.getSeed(), 4);
        double wob = r.nextDouble() * 6.283;
        int[][] g = new int[w][w];
        boolean[][] in = new boolean[w][w];
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                double a = Math.atan2(dz, dx);
                double rr = rad * (1 + 0.18 * Math.sin(3 * a + wob) + 0.1 * Math.sin(7 * a + wob * 2));
                if (dx * dx + dz * dz > rr * rr) continue;
                BlockPos top = LandBlocks.ground(level, o.getX() + dx, o.getZ() + dz);
                BlockState s = level.getBlockState(top);
                if (!(LandBlocks.soil(s) || s.is(Blocks.STONE) || s.is(Blocks.CALCITE) || s.is(Blocks.DIORITE))) continue;
                if (!level.getFluidState(top.above()).isEmpty()) continue;
                in[dx + rad][dz + rad] = true;
                g[dx + rad][dz + rad] = top.getY();
                lo = Math.min(lo, top.getY());
                hi = Math.max(hi, top.getY());
            }
        }
        if (lo == Integer.MAX_VALUE || hi - lo < c.leastFall()) return false;
        // each column's step: its ground rounded down to the steps, the contours wavering so the lips curve
        int[][] level0 = new int[w][w];
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < w; j++) {
                if (!in[i][j]) continue;
                double jitter = 0.7 * n.noise2((o.getX() + i) / 5.0, (o.getZ() + j) / 5.0);
                level0[i][j] = c.step() * (int) Math.floor((g[i][j] + jitter) / c.step());
            }
        }
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < w; j++) {
                if (!in[i][j]) continue;
                int L = level0[i][j];
                boolean lip = false;
                int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] d : dirs) {
                    int a = i + d[0], b = j + d[1];
                    if (a < 0 || b < 0 || a >= w || b >= w || !in[a][b] || level0[a][b] < L) {
                        lip = true;
                        break;
                    }
                }
                int x = o.getX() + i - rad, z = o.getZ() + j - rad;
                int surface = lip ? L : L - 1;
                // calcite from the old ground (or the new surface, whichever is lower) to the surface, air over it
                for (int y = Math.min(g[i][j], surface) - 2; y <= surface; y++) setStone(level, r, c, new BlockPos(x, y, z));
                for (int y = surface + 1; y <= Math.max(g[i][j], L) + 1; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!lip && y == L) level.setBlock(p, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
                    else if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        return true;
    }

    private static void setStone(WorldGenLevel level, RandomSource r, Config c, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || LandBlocks.soil(s) || s.is(Blocks.STONE) || s.is(Blocks.DIORITE) || s.is(Blocks.GRAVEL) || s.canBeReplaced())
            level.setBlock(p, c.stone().getState(r, p), Block.UPDATE_CLIENTS);
    }
}
