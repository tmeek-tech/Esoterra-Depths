package com.explorationremix.world.surface.land;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.LandLayout.Air;
import com.explorationremix.world.surface.LandLayout.Measure;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/**
 * {@code esoterra_depths:land_blend} (0.46.0): the ground of one land running over into the next in patches, more of them the
 * nearer the line between the two, so that no two grounds meet along an edge: sand through the thorn scrub's grass toward the
 * desert, red sand among pale where a desert meets the badlands, and patches of snow in front of the snow line. How near a
 * column lies to the line is read from the measure of the {@link com.explorationremix.world.surface.LandLayout} that the line
 * itself goes by, so the patches follow it wherever it runs.
 *
 * <p>One run a chunk over its own columns, each worked out from the world's seed and its own place. Where the lands lie as the
 * pack has them there is nothing to go by, and nothing is laid.
 */
public final class LandBlendFeature extends Feature<LandBlendFeature.Config> {
    public enum Lay implements StringRepresentable {
        /** Sand in the place of turf. */
        SAND,
        /** Red sand for pale, and pale for red beyond the line. */
        RED,
        /** A thin cover of snow. */
        SNOW;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /**
     * One ground's way into the next.
     *
     * @param biomes  the lands it lies in (any this feature is given to when left out)
     * @param measure what it goes by: none of the ground where this reads {@code from}, all of it at {@code to}
     * @param size    how many blocks across its patches are
     */
    public record Blend(Optional<HolderSet<Biome>> biomes, Measure measure, double from, double to, double size, Lay lay) {
        static final Codec<Blend> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.optionalFieldOf("biomes").forGetter(Blend::biomes),
                Measure.CODEC.fieldOf("measure").forGetter(Blend::measure),
                Codec.DOUBLE.fieldOf("from").forGetter(Blend::from),
                Codec.DOUBLE.fieldOf("to").forGetter(Blend::to),
                Codec.doubleRange(2, 256).fieldOf("size").forGetter(Blend::size),
                StringRepresentable.fromEnum(Lay::values).fieldOf("lay").forGetter(Blend::lay)
        ).apply(i, Blend::new));

        /** The share of the ground it covers under this air, 0 to 1. */
        double share(Air air) { return Math.max(0, Math.min(1, (measure.of(air) - from) / (to - from))); }
    }

    public record Config(List<Blend> blends) implements FeatureConfiguration {
        static final Codec<Config> CODEC = Blend.CODEC.listOf().fieldOf("blends").xmap(Config::new, Config::blends).codec();
    }

    public LandBlendFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource())) return false;
        return blend(ctx.level(), ctx.config(), oracle::air, ctx.origin().getX() & ~15, ctx.origin().getZ() & ~15);
    }

    /** What the lands' measures are at a column, or null where the lands lie as the pack has them. */
    interface Measures {
        Air at(int x, int z);
    }

    /** The chunk's air on a lattice of the 4 by 4 columns the climate is read at, eased between them: no patch ends along a step. */
    private static final int Q = 4, W = 16 / Q + 2;

    static boolean blend(WorldGenLevel level, Config config, Measures air, int x0, int z0) {
        Air[][] lat = new Air[W][W];
        boolean[] near = new boolean[config.blends().size()];
        boolean any = false;
        for (int a = 0; a < W; a++) {
            for (int b = 0; b < W; b++) {
                if ((lat[a][b] = air.at(x0 + (a - 1) * Q + Q / 2, z0 + (b - 1) * Q + Q / 2)) == null) return false;
                for (int k = 0; k < near.length; k++) {
                    double s = config.blends().get(k).share(lat[a][b]);
                    // pale and red sand cross over into both lands: past either end nothing is left to change
                    near[k] |= s > 0 && (s < 1 || config.blends().get(k).lay() != Lay.RED);
                    any |= near[k];
                }
            }
        }
        if (!any) return false;
        long seed = level.getSeed();
        Perlin field = LandBlocks.noise(seed, 73);
        boolean changed = false;
        List<Blend> here = new ArrayList<>();
        for (int k = 0; k < near.length; k++) if (near[k]) here.add(config.blends().get(k));
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                BlockPos top = LandBlocks.ground(level, x, z);
                if (top.getY() < level.getSeaLevel() - 1 || !level.getFluidState(top).isEmpty()) continue;
                Holder<Biome> land = level.getBiome(top.above());
                Air at = between(lat, x - x0, z - z0);
                double pick = Hashing.unit(Hashing.mix(seed, 0xB1E2D, x, z));
                for (Blend b : here) {
                    if (b.biomes().isPresent() && !b.biomes().get().contains(land)) continue;
                    double share = b.share(at);
                    // the field a little rougher at the patches' rims than a noise is
                    double f = field.fbm2(x / b.size() + 37 * b.lay().ordinal(), z / b.size(), 2) + 0.07 * (pick - 0.5);
                    double over = share <= 0 ? -1 : share >= 1 ? 1 : f - LandBlocks.under(1 - share);
                    changed |= switch (b.lay()) {
                        case SAND -> over > 0 && sand(level, top, 4 + (int) (12 * Math.min(1, 3 * over) + 2 * pick));
                        case RED -> dye(level, top, over > 0);
                        case SNOW -> over > 0 && snow(level, top, over, pick);
                    };
                }
            }
        }
        return changed;
    }

    private static Air between(Air[][] lat, int i, int j) {
        double fx = (i + 0.5 - Q / 2.0) / Q + 1, fz = (j + 0.5 - Q / 2.0) / Q + 1;
        int a = (int) Math.floor(fx), b = (int) Math.floor(fz);
        double u = fx - a, v = fz - b;
        Air p = lat[a][b], q = lat[a + 1][b], r = lat[a][b + 1], s = lat[a + 1][b + 1];
        return new Air(mix(p.warm(), q.warm(), r.warm(), s.warm(), u, v), mix(p.cold(), q.cold(), r.cold(), s.cold(), u, v),
                mix(p.wet(), q.wet(), r.wet(), s.wet(), u, v), mix(p.rain(), q.rain(), r.rain(), s.rain(), u, v));
    }

    private static double mix(double p, double q, double r, double s, double u, double v) { return (p * (1 - u) + q * u) * (1 - v) + (r * (1 - u) + s * u) * v; }

    /**
     * Sand for turf, down to the ground's rock; sandstone at the bottom of it, so that none hangs over a cave, and on down as far
     * as the column stands over its neighbours, {@code most} blocks of it at most: no grey rock or brown earth shows in a sandy slope.
     */
    private static boolean sand(WorldGenLevel level, BlockPos top, int most) {
        if (!LandBlocks.soil(level.getBlockState(top))) return false;
        int deep = 0;
        while (deep < 4 && LandBlocks.soil(level.getBlockState(top.below(deep)))) deep++;
        for (int k = 0; k < deep; k++) {
            level.setBlock(top.below(k), (k == deep - 1 ? Blocks.SANDSTONE : Blocks.SAND).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        int low = top.getY();
        for (Direction d : Direction.Plane.HORIZONTAL) low = Math.min(low, LandBlocks.ground(level, top.getX() + d.getStepX(), top.getZ() + d.getStepZ()).getY());
        for (int k = deep; k < Math.min(most, top.getY() - low) && LandBlocks.earth(level.getBlockState(top.below(k))); k++) {
            level.setBlock(top.below(k), Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        LandBlocks.checkPlants(level, top);
        return true;
    }

    /** How deep the ground takes the other land's colour. */
    private static final int DYED = 6;

    /** Pale ground red or red ground pale. Where bare terracotta meets the sand, the sand lies over it in drifts, on level ground only. */
    private static boolean dye(WorldGenLevel level, BlockPos top, boolean red) {
        BlockState s = level.getBlockState(top);
        if (!red && s.is(BlockTags.TERRACOTTA)) {
            IntBinaryOperator high = (x, z) -> LandBlocks.ground(level, top.getX() + x, top.getZ() + z).getY();
            int y = top.getY();
            if (high.applyAsInt(1, 0) != y || high.applyAsInt(-1, 0) != y || high.applyAsInt(0, 1) != y || high.applyAsInt(0, -1) != y) return false;
            return level.setBlock(top, Blocks.SAND.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        boolean changed = false;
        for (int k = 0; k < DYED; k++) {
            BlockPos p = top.below(k);
            Block b = dyed(level.getBlockState(p), red);
            if (b == null) break;
            changed |= !level.getBlockState(p).is(b) && level.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return changed;
    }

    /** What a block of either sand is in the other's colour, or itself; null for anything else. */
    private static Block dyed(BlockState s, boolean red) {
        if (s.is(Blocks.SAND) || s.is(Blocks.RED_SAND)) return red ? Blocks.RED_SAND : Blocks.SAND;
        if (s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)) return red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE;
        return null;
    }

    /** Snow on open ground, a layer or two at a patch's rim and up to four in its middle. */
    private static boolean snow(WorldGenLevel level, BlockPos top, double over, double pick) {
        BlockPos p = top.above();
        BlockState s = level.getBlockState(top), cover = Blocks.SNOW.defaultBlockState();
        if (!level.getBlockState(p).isAir() || !LandBlocks.earth(s) || !cover.canSurvive(level, p)) return false;
        level.setBlock(p, cover.setValue(SnowLayerBlock.LAYERS, 1 + (int) Math.min(3, over * 7 + pick)), Block.UPDATE_CLIENTS);
        if (s.hasProperty(BlockStateProperties.SNOWY)) level.setBlock(top, s.setValue(BlockStateProperties.SNOWY, true), Block.UPDATE_CLIENTS);
        return true;
    }
}
