package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.Locale;

/** Small alpine lakes, peat pools, frozen ponds and mineral springs. Cut the bed and a complete
 * retaining wall only after checking the whole footprint, including its banks, against actual terrain. */
public final class MountainPoolFeature extends Feature<MountainPoolFeature.Config> {
    public enum Kind implements StringRepresentable {
        BOG, TARN, SPRING, ICE;

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Config(Kind kind) implements FeatureConfiguration {
        static final Codec<Config> CODEC = StringRepresentable.fromEnum(Kind::values)
                .fieldOf("kind").xmap(Config::new, Config::kind).codec();
    }

    public MountainPoolFeature() { super(Config.CODEC); }

    private static final int R = BasinShape.REACH;
    private static final int W = R * 2 + 1;
    private static final Block[] FLOWERS = {Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.AZURE_BLUET,
            Blocks.DANDELION, Blocks.POPPY};

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        BlockPos origin = ctx.origin();
        Kind kind = ctx.config().kind();
        int ox = origin.getX(), oz = origin.getZ();
        int radius = kind == Kind.TARN ? 8 + r.nextInt(3) : kind == Kind.BOG ? 3 + r.nextInt(3) : 5 + r.nextInt(4);
        if (kind == Kind.TARN) {
            // Leave some broad shelves as dry meadow. Large tarns occupy the core of a
            // wet patch, with smaller satellite pools towards its edge.
            double wet = LandBlocks.noise(level.getSeed(), 23).noise2(ox / 36.0, oz / 36.0);
            if (wet < -0.08) return false;
            radius -= Math.max(0, (int) Math.round((0.22 - wet) * 10));
        }
        if (dig(level, r, ox, oz, kind, radius)) return true;
        // No wide pool finds its footing on a hillside, and hot springs on one had no water at all. A small pool fits
        // on a step of the slope.
        return kind == Kind.SPRING && dig(level, r, ox, oz, kind, 3 + r.nextInt(2));
    }

    private static boolean dig(WorldGenLevel level, RandomSource r, int ox, int oz, Kind kind, int radius) {
        boolean tarn = kind == Kind.TARN, bog = kind == Kind.BOG, hot = kind == Kind.SPRING, ice = kind == Kind.ICE;
        BasinShape shape = new BasinShape(radius, 0.65 + r.nextDouble() * 0.32, r.nextDouble() * Math.PI,
                r.nextDouble() * 6.28, LandBlocks.noise(level.getSeed(), 16), ox, oz);
        int[][] top = new int[W][W];
        double[][] dist = new double[W][W];
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        // Never cap a cave, intersect another pool or build a dam across the low side of a cliff.
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                double d = dist[i][j] = shape.distance(i - R, j - R);
                if (d > 3.5) continue;
                BlockPos p = LandBlocks.ground(level, ox + i - R, oz + j - R);
                top[i][j] = p.getY();
                if (d > 1.6) continue;
                if (!LandBlocks.earth(level.getBlockState(p)) || !LandBlocks.open(level.getBlockState(p.above()))) return false;
                low = Math.min(low, p.getY());
                high = Math.max(high, p.getY());
            }
        }
        if (high - low > (bog ? 4 : 8) || low <= level.getSeaLevel() || high + 6 >= level.getMaxBuildHeight()) return false;
        int water = Math.min(top[R][R] - 1, low + (bog ? 0 : 1));
        // Mark a bank even at an unusually sharp bend. Never rely on a diagonal to contain water.
        boolean[][] bank = new boolean[W][W];
        for (int i = 1; i < W - 1; i++) for (int j = 1; j < W - 1; j++) {
            if (dist[i][j] < 0) continue;
            bank[i][j] = dist[i-1][j] < 0 || dist[i+1][j] < 0 || dist[i][j-1] < 0 || dist[i][j+1] < 0;
        }
        for (int i = 0; i < W; i++) for (int j = 0; j < W; j++) {
            if (dist[i][j] >= 0 && !bank[i][j]) continue;
            int x = ox + i - R, z = oz + j - R;
            if (dist[i][j] > 3.5 || top[i][j] < water - 1 || top[i][j] > high
                    || !LandBlocks.open(level.getBlockState(new BlockPos(x, top[i][j] + 1, z)))) return false;
            for (int y = water - 4; y <= top[i][j]; y++) {
                BlockState state = level.getBlockState(new BlockPos(x, y, z));
                if (!LandBlocks.earth(state)) return false;
            }
        }
        Block lining = hot ? Blocks.CALCITE : ice ? Blocks.PACKED_ICE : bog ? Blocks.CLAY : Blocks.ANDESITE;
        int flower = r.nextInt(FLOWERS.length);
        for (int i = 0; i < W; i++) for (int j = 0; j < W; j++) {
            double d = dist[i][j];
            if (d > 3.5) continue;
            int x = ox + i - R, z = oz + j - R, ground = top[i][j];
            BlockPos old = new BlockPos(x, ground, z);
            if (!LandBlocks.earth(level.getBlockState(old)) || !LandBlocks.open(level.getBlockState(old.above()))) continue;
            double ripple = LandBlocks.noise(level.getSeed(), 17).noise2(x / 6.0, z / 6.0);
            if (d < 0) {
                int depth = shape.depth(d, bog ? 2 : 4);
                int bed = water - depth;
                clear(level, old, water);
                for (int y = water - 4; y <= water; y++) {
                    Block b = y <= bed ? lining : Blocks.WATER;
                    if (y == bed && hot) b = ERBlocks.GOLDEN_SPRING_MAT.get();
                    if (ice && y == water) b = Blocks.ICE;
                    if (y == bed && tarn && ripple > 0.12) b = Blocks.GRAVEL;
                    if (y == bed && bog && ripple < 0) b = Blocks.MUD;
                    put(level, new BlockPos(x, y, z), b);
                }
                if (bog && d > -1.6 && ripple > 0.04 && r.nextInt(4) == 0)
                    put(level, new BlockPos(x, water + 1, z), Blocks.LILY_PAD);
                continue;
            }
            if (!bank[i][j] && (d > 2.8 + ripple || ground < water - 1 || ground > water + 5)) continue;
            if (!bank[i][j] && !clearBank(level, old, water, ice ? 6 : 1)) continue;
            int h = bank[i][j] ? water : Math.max(water, Math.min(ground, water + (int) d));
            Block b;
            if (ice) {
                int height = Math.max(0, (int) Math.round(1.3 + 5 * ripple - 0.75 * Math.abs(d - 1.3)));
                h += height;
                b = height >= 2 && ripple > 0.34 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            } else if (hot) {
                if (d < 0.9 + ripple * 0.75) b = ERBlocks.GOLDEN_SPRING_MAT.get();
                else if (d < 1.7 + ripple * 0.9) b = ERBlocks.AMBER_SPRING_MAT.get();
                else b = r.nextInt(17) == 0 ? ERBlocks.STEAM_VENT.get() : Blocks.CALCITE;
            } else if (bog) b = Blocks.MOSS_BLOCK;
            else b = d < 0.6 + ripple || ripple > 0.22 ? Blocks.ANDESITE : Blocks.GRASS_BLOCK;
            clear(level, old, h);
            int start = bank[i][j] ? water - 4 : Math.min(ground, h);
            for (int y = start; y < h; y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (bank[i][j] || y > ground || LandBlocks.earth(level.getBlockState(p))) put(level, p, lining);
            }
            BlockPos p = new BlockPos(x, h, z);
            put(level, p, b);
            if (b == Blocks.GRASS_BLOCK && r.nextFloat() < 0.44)
                put(level, p.above(), FLOWERS[(flower + (int) (6 + 4 * ripple) + r.nextInt(2)) % FLOWERS.length]);
            if (bog && r.nextFloat() < 0.48) put(level, p.above(), r.nextBoolean() ? Blocks.FERN : Blocks.MOSS_CARPET);
        }
        return true;
    }

    private static boolean clearBank(WorldGenLevel level, BlockPos old, int water, int rise) {
        for (int y = water; y <= old.getY(); y++) if (!LandBlocks.earth(level.getBlockState(old.atY(y)))) return false;
        for (int y = old.getY() + 1; y <= water + rise; y++) if (!LandBlocks.open(level.getBlockState(old.atY(y)))) return false;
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
