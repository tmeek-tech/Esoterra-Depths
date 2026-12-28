package com.explorationremix.world.surface.land;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.SwampPools;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.Locale;

/**
 * {@code esoterra_depths:wet_land} (biome overhaul, Phase 5, 0.44.1): lays a wet land's ground out as {@link WetField}
 * has it, once a chunk: isles raised out of the shallows the pack leaves, or a lagoon cut into a shelf of ground, mud and
 * turf over them, and water up to the sea's own level. It shapes the chunk's own columns only and asks the field, not the
 * world, how the next chunk's will lie.
 */
public final class WetLandFeature extends Feature<WetLandFeature.Config> {
    public record Config(HolderSet<Biome> biomes, WetField.Pattern pattern) implements FeatureConfiguration {
        static final Codec<WetField.Pattern> PATTERN = Codec.STRING.xmap(s -> WetField.Pattern.valueOf(s.toUpperCase(Locale.ROOT)), p -> p.name().toLowerCase(Locale.ROOT));
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Config::biomes),
                PATTERN.fieldOf("pattern").forGetter(Config::pattern)
        ).apply(i, Config::new));
    }

    public WetLandFeature() { super(Config.CODEC); }

    /** The field a world's lands of a pattern follow. */
    static WetField field(long seed, WetField.Pattern pattern, int sea) {
        return new WetField(pattern, LandBlocks.noise(seed, 39), LandBlocks.noise(seed, 40), LandBlocks.noise(seed, 41), seed, sea - 1);
    }

    /** The chunk's columns and one more on every side. */
    private static final int W = 18;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        LandChunk land = LandChunk.of(ctx, ctx.config().biomes());
        if (land == null) return false;
        return new Work(land, ctx.config().pattern()).shape();
    }

    private static final class Work {
        final LandChunk land;
        final WorldGenLevel level;
        final WetField.Pattern pattern;
        final Perlin skin;
        final int water;
        final int[][] was = new int[W][W], top = new int[W][W];
        final double[][] in, share = new double[W][W];

        Work(LandChunk land, WetField.Pattern pattern) {
            this.land = land;
            this.level = land.level;
            this.pattern = pattern;
            skin = LandBlocks.noise(land.seed, SKIN);
            WetField field = field(land.seed, pattern, land.sea);
            water = field.water();
            in = field.land(x(0), z(0), W);
            UpperShapes shapes = CaveMouths.shapes(level);
            for (int i = 0; i < W; i++) {
                for (int j = 0; j < W; j++) {
                    int x = x(i), z = z(j);
                    share[i][j] = land.share(x, z);
                    was[i][j] = bed(x, z);
                    // a pool that leads to the caves is left as deep as it is, and its banks as high (0.45.9)
                    SwampPools.At pool = shapes == null ? null : shapes.poolAt(x, z);
                    if (pool != null && pool.out() < 0.5) share[i][j] = 0;
                    top[i][j] = field.top(x, z, in[i][j], was[i][j], share[i][j]);
                    if (pool != null && pool.bank() >= was[i][j]) top[i][j] = Math.max(top[i][j], was[i][j]);
                }
            }
        }

        int x(int i) { return land.x0 + i - 1; }

        int z(int j) { return land.z0 + j - 1; }

        /** The top of the ground at a column, or of the bed where water stands on it. */
        int bed(int x, int z) {
            BlockPos.MutableBlockPos p = LandBlocks.ground(level, x, z).mutable();
            while (p.getY() > level.getMinBuildHeight() && level.getFluidState(p).is(FluidTags.WATER)) p.move(Direction.DOWN);
            return p.getY();
        }

        void set(int x, int y, int z, Block b) { level.setBlock(new BlockPos(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS); }

        BlockState get(int x, int y, int z) { return level.getBlockState(new BlockPos(x, y, z)); }

        boolean shape() {
            boolean any = false;
            for (int i = 1; i <= 16; i++) for (int j = 1; j <= 16; j++) if (share[i][j] > 0) any |= column(i, j);
            return any;
        }

        boolean column(int i, int j) {
            int x = x(i), z = z(j), h = was[i][j], t = top[i][j];
            if (!DryGroundFeature.ground(get(x, h, z))) return false;
            if (t > h) {
                for (int y = h + 1; y <= t; y++) if (!gives(get(x, y, z))) { t = y - 1; break; }
                for (int y = h; y < t; y++) set(x, y, z, y < water ? Blocks.MUD : Blocks.DIRT);
            } else {
                for (int y = h + 2; y > t; y--) {
                    BlockState s = get(x, y, z);
                    if (y > water ? !s.isAir() && (y <= h || gives(s)) : !s.getFluidState().is(FluidTags.WATER)) set(x, y, z, y > water ? Blocks.AIR : Blocks.WATER);
                }
            }
            // whole ground under it and beside its water, over whatever cave runs there
            if (t != h) for (int y = t - 1; y >= t - 3; y--) if (hollow(get(x, y, z))) set(x, y, z, Blocks.DIRT);
            if (t < water) wall(i, j, t);
            if (t != h || share[i][j] > 0.5) dress(x, z, i, j, t);
            LandBlocks.checkPlants(level, new BlockPos(x, Math.max(t, h), z));
            if (t < h) LandBlocks.checkPlants(level, new BlockPos(x, t, z));
            return true;
        }

        /** A side of the water that something else has opened, a cave or another feature, is closed again. */
        void wall(int i, int j, int t) {
            for (Direction d : SIDES) {
                int a = i + d.getStepX(), b = j + d.getStepZ();
                for (int y = t + 1; y <= Math.min(water, top[a][b]); y++) {
                    BlockState s = get(x(a), y, z(b));
                    if (gives(s) && s.getFluidState().isEmpty()) set(x(a), y, z(b), Blocks.DIRT);
                }
            }
        }

        /** What the ground is made of at its top. */
        void dress(int x, int z, int i, int j, int t) {
            double grain = grain(skin, x, z), broad = skin.noise3(x / 23.0 + 80, 0, z / 23.0), d = in[i][j];
            boolean dry = t >= water;
            Block b = switch (pattern) {
                case STRINGS -> dry ? t == water && grain > 0.02 ? Blocks.MUD : broad + 0.4 * grain > 0.16 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK
                        : swampBed(grain);
                // the fens' mud and moss, less of both (0.46.2)
                case ISLETS -> dry ? t == water && d < 3 && grain > 0.04 ? Blocks.MUD : broad + 0.4 * grain > 0.28 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK
                        : swampBed(grain);
                case DOMES -> dry ? t == water && grain > 0.12 ? Blocks.MUD : Blocks.MYCELIUM
                        : grain > 0.05 ? Blocks.CLAY : grain < -0.25 ? Blocks.DIRT : Blocks.MUD;
            };
            set(x, t, z, b);
            if (get(x, t - 1, z).is(Blocks.GRASS_BLOCK) || get(x, t - 1, z).is(Blocks.MYCELIUM)) set(x, t - 1, z, Blocks.DIRT);
        }
    }

    /** The fine noise of the ground's skin at a column; {@code skin} is the world's noise {@value #SKIN}. */
    static double grain(Perlin skin, int x, int z) { return skin.noise3(x / 7.0, 0, z / 7.0); }

    static final int SKIN = 42;

    /**
     * What lies under the swamps' water, in all of them, for the bed's colour shows through the shallows (0.46.2): dark mud
     * with a little clay in it.
     */
    static Block swampBed(double grain) { return grain > 0.38 ? Blocks.CLAY : Blocks.MUD; }

    /** What gives way to raised ground and to water: air, water, whatever grows, a slab Terrain Slabs laid. */
    private static boolean gives(BlockState s) {
        return DryGroundFeature.gives(s) || s.getFluidState().is(FluidTags.WATER) || TerrainSlabsCompat.washable(s);
    }

    private static boolean hollow(BlockState s) { return gives(s) || !s.getFluidState().isEmpty(); }
}
