package com.explorationremix.world.surface.land;

import com.explorationremix.block.SilverCattailsBlock;
import com.explorationremix.registry.ERBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.Locale;

/**
 * {@code esoterra_depths:waterhole} (biome overhaul, Phase 4, 0.42.0): the dry lands' pools, each with what grows at
 * its water.
 * <ul>
 *     <li>{@link Kind#WETLAND}, the Savanna Wetland: shallow pools on mud and clay, wide in the heart of a wet patch
 *     and small toward its edge, none on the dry grass between the patches. Reeds stand in the shallows and on the
 *     banks, sedge and tall sedge round them, rafts of dead reed and a few lily pads float on the water;</li>
 *     <li>{@link Kind#OASIS}: a deeper pool in the Oasis's turf, reeds and oasis grass at its edge, fan palms and a
 *     few dune lilies a step back.</li>
 * </ul>
 * A pool lies flush with the lowest ground of its footprint, so no bank is built up to hold it, and it is only dug
 * where every column of its bed and its banks is whole ground some way down: never over a cave's roof, into another
 * pool, or at the mouth of the hollow an Oasis stands over.
 */
public final class WaterholeFeature extends Feature<WaterholeFeature.Config> {
    public enum Kind implements StringRepresentable {
        WETLAND, OASIS;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Config(Kind kind) implements FeatureConfiguration {
        static final Codec<Config> CODEC = StringRepresentable.fromEnum(Kind::values)
                .fieldOf("kind").xmap(Config::new, Config::kind).codec();
    }

    public WaterholeFeature() { super(Config.CODEC); }

    private static final int R = BasinShape.REACH, W = R * 2 + 1;
    /** Whole ground this far under the water before a pool is dug: its deepest bed and three blocks under it. */
    private static final int SOLID = 6;

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        BlockPos origin = ctx.origin();
        boolean oasis = ctx.config().kind() == Kind.OASIS;
        int ox = origin.getX(), oz = origin.getZ();
        long seed = level.getSeed();
        int radius;
        if (oasis) radius = 5 + r.nextInt(4);
        else {
            // wet patches some 90 blocks across with dry grass between them: the widest pools in a patch's heart
            double wet = LandBlocks.noise(seed, 28).noise2(ox / 44.0, oz / 44.0);
            if (wet < -0.06) return false;
            radius = Math.max(3, Math.min(9, 3 + (int) Math.round((wet + 0.06) * 15) + r.nextInt(3) - 1));
        }
        // a village's houses are set down after this: no pool where one will stand, or at its door
        for (net.minecraft.world.level.levelgen.structure.BoundingBox box : DryGroundFeature.structures(level, ox & ~15, oz & ~15)) {
            if (box.maxY() < origin.getY() - 12) continue;
            if (ox >= box.minX() - 20 && ox <= box.maxX() + 20 && oz >= box.minZ() - 20 && oz <= box.maxZ() + 20) return false;
        }
        BasinShape shape = new BasinShape(radius, 0.6 + r.nextDouble() * 0.36, r.nextDouble() * Math.PI,
                r.nextDouble() * 6.28, LandBlocks.noise(seed, 16), ox, oz);
        int[][] top = new int[W][W];
        double[][] dist = new double[W][W];
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                double d = dist[i][j] = shape.distance(i - R, j - R);
                if (d > 3.5) continue;
                BlockPos p = LandBlocks.ground(level, ox + i - R, oz + j - R);
                top[i][j] = p.getY();
                if (d > 1.6) continue;
                if (!DryGroundFeature.ground(level.getBlockState(p)) || !LandBlocks.open(level.getBlockState(p.above()))) return false;
                low = Math.min(low, p.getY());
                high = Math.max(high, p.getY());
            }
        }
        if (low == Integer.MAX_VALUE || high - low > 3 || low < level.getSeaLevel() || high + 8 >= level.getMaxBuildHeight()) return false;
        int water = low;
        boolean[][] bank = new boolean[W][W];
        for (int i = 1; i < W - 1; i++) {
            for (int j = 1; j < W - 1; j++) {
                if (dist[i][j] < 0) continue;
                bank[i][j] = dist[i - 1][j] < 0 || dist[i + 1][j] < 0 || dist[i][j - 1] < 0 || dist[i][j + 1] < 0;
            }
        }
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                if (dist[i][j] >= 0 && !bank[i][j]) continue;
                int x = ox + i - R, z = oz + j - R;
                if (dist[i][j] > 3.5 || top[i][j] < water || top[i][j] > high
                        || !LandBlocks.open(level.getBlockState(new BlockPos(x, top[i][j] + 1, z)))) return false;
                for (int y = water - SOLID; y <= top[i][j]; y++)
                    if (!DryGroundFeature.ground(level.getBlockState(new BlockPos(x, y, z)))) return false;
            }
        }
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                double d = dist[i][j];
                if (d > 3.5) continue;
                int x = ox + i - R, z = oz + j - R, ground = top[i][j];
                BlockPos old = new BlockPos(x, ground, z);
                BlockState was = level.getBlockState(old);
                if (!DryGroundFeature.ground(was) || !LandBlocks.open(level.getBlockState(old.above()))) continue;
                double ripple = LandBlocks.noise(seed, 17).noise2(x / 6.0, z / 6.0);
                if (d < 0) {
                    int depth = shape.depth(d, oasis ? 3 : 2), bed = water - depth;
                    clear(level, old, water);
                    for (int y = water - 3; y <= water; y++) {
                        BlockPos p = new BlockPos(x, y, z);
                        if (y > bed) put(level, p, Blocks.WATER);
                        else if (y == bed) put(level, p, bed(oasis, ripple, r));
                        else if (!oasis && level.getBlockState(p).is(net.minecraft.tags.BlockTags.SAND)) put(level, p, Blocks.CLAY);
                    }
                    BlockPos surface = new BlockPos(x, water, z);
                    float f = r.nextFloat();
                    if (depth == 1 && ripple > -0.08 && f < (oasis ? 0.3F : 0.42F)) reed(level, surface, r, true);
                    else if (d < -1.3 && level.isEmptyBlock(surface.above())) {
                        if (!oasis && ripple < 0.05 && f < 0.09) put(level, surface.above(), ERBlocks.FLOATING_REED_MAT.get());
                        else if (ripple > 0.12 && f < 0.1) put(level, surface.above(), Blocks.LILY_PAD);
                    }
                    continue;
                }
                if (!bank[i][j] && (d > 2.6 + ripple || ground < water || ground > water + 4)) continue;
                if (!bank[i][j] && !whole(level, old, water)) continue;
                // the bank lies flush with the water, the ground behind it a step up at a time
                int h = bank[i][j] ? water : Math.max(water, Math.min(ground, water + 1 + (int) d));
                clear(level, old, h);
                BlockPos at = new BlockPos(x, h, z);
                boolean turf = oasis || LandBlocks.soil(was);
                Block surface = !oasis && d < 1.1 + ripple && ripple < -0.1 ? Blocks.MUD : turf ? Blocks.GRASS_BLOCK : was.getBlock();
                if (h < ground || bank[i][j] || oasis) {
                    put(level, at, surface);
                    BlockPos under = at.below();
                    if (turf && level.getBlockState(under).is(net.minecraft.tags.BlockTags.SAND)) put(level, under, Blocks.DIRT);
                }
                grow(level, at, r, oasis, d, ripple);
            }
        }
        return true;
    }

    /** A pool's bed: mud with clay under a wetland's, sand with clay under an oasis's. */
    private static Block bed(boolean oasis, double ripple, RandomSource r) {
        if (oasis) return ripple > 0.18 ? Blocks.CLAY : Blocks.SAND;
        return ripple > 0.15 ? Blocks.CLAY : ripple < -0.2 && r.nextBoolean() ? Blocks.DIRT : Blocks.MUD;
    }

    /** What grows on the ground at a pool: thickest at the water, thinning a few blocks out. */
    private static void grow(WorldGenLevel level, BlockPos ground, RandomSource r, boolean oasis, double d, double ripple) {
        BlockPos p = ground.above();
        if (!level.isEmptyBlock(p) || !level.getBlockState(ground).isFaceSturdy(level, ground, net.minecraft.core.Direction.UP)) return;
        float f = r.nextFloat();
        boolean near = d < 1.3;
        if (oasis) {
            if (near && ripple > -0.12 && f < 0.3F) reed(level, p, r, false);
            else if (f < 0.55F) level.setBlock(p, ERBlocks.OASIS_GRASS.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            else if (!near && f < 0.63F) tall(level, p, ERBlocks.FAN_PALM.get());
            else if (f < 0.67F) level.setBlock(p, ERBlocks.DUNE_LILY.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            return;
        }
        if (near && ripple > -0.12 && f < 0.34F) reed(level, p, r, false);
        else if (f < (near ? 0.5F : 0.2F)) tall(level, p, ERBlocks.TALL_SEDGE.get());
        else if (f < (near ? 0.8F : 0.5F)) level.setBlock(p, ERBlocks.SEDGE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        else if (!near && f < 0.7F) level.setBlock(p, Blocks.GRASS.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** A reed two or three blocks tall, its foot in the water or on the bank. */
    static void reed(WorldGenLevel level, BlockPos foot, RandomSource r, boolean wet) {
        int height = r.nextInt(5) < 2 ? 3 : 2;
        for (int k = 1; k < height; k++) if (!level.isEmptyBlock(foot.above(k))) return;
        if (!wet && !level.isEmptyBlock(foot)) return;
        SilverCattailsBlock reeds = (SilverCattailsBlock) ERBlocks.REEDS.get();
        for (int k = 0; k < height; k++) level.setBlock(foot.above(k), reeds.state(height, k, wet && k == 0), Block.UPDATE_CLIENTS);
    }

    private static void tall(WorldGenLevel level, BlockPos p, Block plant) {
        if (level.isEmptyBlock(p.above())) DoublePlantBlock.placeAt(level, plant.defaultBlockState(), p, Block.UPDATE_CLIENTS);
    }

    /** Whole ground from the water up to a shore column's top, so cutting it into a step opens nothing. */
    private static boolean whole(WorldGenLevel level, BlockPos old, int water) {
        for (int y = water - 1; y <= old.getY(); y++) if (!DryGroundFeature.ground(level.getBlockState(old.atY(y)))) return false;
        return true;
    }

    private static void clear(WorldGenLevel level, BlockPos old, int height) {
        for (int y = old.getY() + 1; y > height; y--) {
            BlockPos p = old.atY(y);
            if (!level.isEmptyBlock(p)) put(level, p, Blocks.AIR);
        }
        LandBlocks.checkPlants(level, old.atY(height + 1));
    }

    private static void put(WorldGenLevel level, BlockPos p, Block b) {
        level.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
