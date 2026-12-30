package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import com.explorationremix.world.structure.BuildingLand;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.List;
import java.util.Locale;

/** The surface before boulders and trees, then the drifts after vanilla has put down its snow.
 * Every chunk writes exactly its own 16 by 16 columns. Both passes read the biome at ground level. */
public final class ColdGroundFeature extends Feature<ColdGroundFeature.Config> {
    public enum Land implements StringRepresentable {
        WOOD, BOG, TUNDRA, MEADOW, SCREE, GRANITE, ANDESITE, DEEPSLATE, BASALT, FOREST, SNOW;

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        /** Wind exposes the tundra in patches, while summits always keep a layer. */
        int layers(double wind) {
            if (this == SNOW) return Math.max(1, Math.min(6, (int) Math.floor(2.8 + 4 * wind)));
            double drift = wind + (this == TUNDRA ? 0.04 : -0.17);
            return Math.max(0, Math.min(5, (int) Math.ceil(6 * drift)));
        }

        Block stone() {
            return switch (this) {
                case GRANITE -> Blocks.GRANITE;
                case ANDESITE, MEADOW, SCREE -> Blocks.ANDESITE;
                case DEEPSLATE -> Blocks.DEEPSLATE;
                case BASALT -> Blocks.BASALT;
                default -> Blocks.STONE;
            };
        }
    }

    public record Region(HolderSet<Biome> biomes, Land land) {
        static final Codec<Region> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Region::biomes),
                StringRepresentable.fromEnum(Land::values).fieldOf("land").forGetter(Region::land)
        ).apply(i, Region::new));
    }

    public record Config(List<Region> regions, boolean snow) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Region.CODEC.listOf().fieldOf("regions").forGetter(Config::regions),
                Codec.BOOL.optionalFieldOf("snow", false).forGetter(Config::snow)
        ).apply(i, Config::new));

        Land at(Holder<Biome> biome) {
            for (Region region : regions) if (region.biomes().contains(biome)) return region.land();
            return null;
        }
    }

    public ColdGroundFeature() { super(Config.CODEC); }

    private static final int M = 6;

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config config = ctx.config();
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        int margin = config.snow ? 0 : M;
        int[][] h = new int[16 + margin * 2][16 + margin * 2];
        for (int i = 0; i < h.length; i++) for (int j = 0; j < h.length; j++) {
            h[i][j] = LandBlocks.ground(level, x0 + i - margin, z0 + j - margin).getY();
        }
        long seed = level.getSeed();
        Perlin wide = LandBlocks.noise(seed, 20), narrow = LandBlocks.noise(seed, 21);
        boolean changed = false;
        for (int i = margin; i < 16 + margin; i++) for (int j = margin; j < 16 + margin; j++) {
            int x = x0 + i - margin, z = z0 + j - margin, y = h[i][j];
            if (y < level.getSeaLevel() || y + 2 >= level.getMaxBuildHeight()) continue;
            BlockPos top = new BlockPos(x, y, z);
            BlockState s = level.getBlockState(top);
            Land land = config.at(level.getBiome(top.above()));
            if (land == null) continue;
            double pick = Hashing.unit(Hashing.mix(seed, 0x5CEEE, x, z));
            double field = wide.noise2(x / 24.0, z / 24.0);
            double detail = narrow.noise2(x / 6.0, z / 6.0);
            if (config.snow) {
                double gust = wide.noise2((x + 0.56 * z) / 8.0, z / 29.0);
                changed |= drift(level, top, s, land, gust + 0.45 * detail, pick);
                continue;
            }
            if (!LandBlocks.earth(s) || !level.getFluidState(top.above()).isEmpty()) continue;
            int high = Integer.MIN_VALUE, low = Integer.MAX_VALUE;
            for (int k = 0; k < 4; k++) {
                int ni = i + (k == 0 ? M : k == 1 ? -M : 0), nj = j + (k == 2 ? M : k == 3 ? -M : 0), there = h[ni][nj];
                // (0.45.8) a way into the caves is no cliff: neither its rim nor its floor turns to bare rock
                if (there - y >= 6 && CaveMouths.sunken(level, x, z, y)
                        || y - there >= 6 && CaveMouths.sunken(level, x0 + ni - margin, z0 + nj - margin, there)) there = y;
                // (0.49.4) nor is a house that stands in the chunk next door already
                if (there - y >= 6 && (ni < margin || ni >= 16 + margin || nj < margin || nj >= 16 + margin)
                        && BuildingLand.taken(level, x0 + ni - margin, z0 + nj - margin, x0 + ni - margin, z0 + nj - margin)) there = y;
                high = Math.max(high, there);
                low = Math.min(low, there);
            }
            int rise = high - y, fall = y - low;
            boolean steep = Math.max(rise, fall) >= 6;
            Block face = land.stone();
            Block surface = null;
            int depth = 1;
            if (land == Land.SNOW) {
                surface = steep && field + detail * 0.5 > 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK;
                // Above steep cuts a thin stone veneer exposes the original dirt underneath.
                // Replace the full soil horizon, preserving snow drifts and ore seams.
                depth = Math.min(14, 5 + Math.max(0, fall));
            } else if (land == Land.BASALT) {
                double flow = wide.noise2(x / 12.0, z / 42.0) + 0.28 * detail;
                surface = flow > 0.02 ? Blocks.SMOOTH_BASALT : Blocks.BASALT;
                if (Math.abs(flow) < 0.068) surface = pick < 0.038 ? ERBlocks.STEAM_VENT.get() : Blocks.BLACKSTONE;
                depth = 6;
            } else if (land == Land.SCREE) {
                // Blend continuous fields along the fall line. Varying the noise scale with
                // the slope would break up the fans far from the world origin.
                double dx = Math.abs(h[i+M][j] - h[i-M][j]) + 1.0;
                double dz = Math.abs(h[i][j+M] - h[i][j-M]) + 1.0;
                double tongue = (dx * narrow.noise2(x / 27.0, z / 6.5)
                        + dz * narrow.noise2(x / 6.5, z / 27.0)) / (dx + dz);
                double fan = field * 0.5 + tongue + 0.055 * rise + 0.21 * (pick - 0.5);
                if (steep && fall >= 6) surface = face;
                else if (fan > -0.1) {
                    // Gravel has to rest on solid stone, never over a shaft.
                    surface = pick < 0.38 && level.getBlockState(top.below()).isSolid()
                            ? Blocks.GRAVEL : pick < 0.64 ? Blocks.COBBLESTONE : Blocks.ANDESITE;
                } else surface = fan < -0.32 ? Blocks.GRASS_BLOCK : Blocks.STONE;
                depth = 5;
            } else if (land == Land.GRANITE || land == Land.ANDESITE || land == Land.DEEPSLATE) {
                double flank = field + detail * 0.3 + 0.065 * (fall - rise);
                boolean bare = steep || flank > (land == Land.GRANITE ? 0.24 : -0.02);
                surface = bare ? face : Blocks.GRASS_BLOCK;
                if (bare && rise >= 3 && fall < 4 && land == Land.DEEPSLATE && pick < 0.45)
                    surface = Blocks.COBBLED_DEEPSLATE;
                depth = Math.min(14, 4 + Math.max(0, fall));
            } else if (steep) {
                surface = face;
                depth = Math.min(14, 3 + Math.max(0, fall));
            } else if (land == Land.BOG) {
                // Pools add their own unbroken moss margins. Keep the drier ground between
                // those margins in broad patches of cooler grass.
                surface = field + detail * 0.5 > 0.06 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            } else if (land == Land.TUNDRA || land == Land.FOREST && LandBlocks.soil(s)) {
                surface = land == Land.FOREST && detail > 0.15 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            } else if (land == Land.WOOD && (s.is(Blocks.PODZOL) || s.is(Blocks.COARSE_DIRT)) && field > -0.28) {
                surface = detail > 0.06 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            } else if (land == Land.MEADOW && s.is(Blocks.STONE)) {
                surface = face;
            }
            if (surface == null) continue;
            for (int k = 0; k < depth; k++) {
                BlockPos q = top.below(k);
                BlockState old = level.getBlockState(q);
                if (!LandBlocks.earth(old)) break;
                Block b = k == 0 ? surface : k == 1 && surface == Blocks.GRASS_BLOCK ? Blocks.DIRT : face;
                if (k > 0 && land == Land.SNOW) {
                    if (surface == Blocks.PACKED_ICE && k <= 2) b = Blocks.PACKED_ICE;
                    else if (old.is(Blocks.SNOW_BLOCK)) continue;
                }
                if (!old.is(b)) {
                    level.setBlock(q, b.defaultBlockState(), Block.UPDATE_CLIENTS);
                    changed = true;
                }
            }
            LandBlocks.checkPlants(level, top);
        }
        return changed;
    }

    private static boolean drift(WorldGenLevel level, BlockPos top, BlockState s, Land land, double wind, double pick) {
        BlockPos p = top.above();
        BlockState air = level.getBlockState(p);
        if (!air.isAir() && !air.is(Blocks.SNOW)) return false;
        if (land == Land.BASALT && !s.is(Blocks.BLACKSTONE) && !s.is(Blocks.BASALT) && !s.is(Blocks.SMOOTH_BASALT)) return false;
        if (land != Land.TUNDRA && land != Land.SNOW && !air.is(Blocks.SNOW)) return false;
        if (!LandBlocks.earth(s) && !s.is(Blocks.PACKED_ICE) && land != Land.BASALT) return false;
        int layers = land == Land.BASALT ? 0 : land.layers(wind);
        if (layers > 0 && !Blocks.SNOW.defaultBlockState().canSurvive(level, p)) return false;
        if (s.hasProperty(BlockStateProperties.SNOWY) && s.getValue(BlockStateProperties.SNOWY) != (layers > 0))
            level.setBlock(top, s.setValue(BlockStateProperties.SNOWY, layers > 0), Block.UPDATE_CLIENTS);
        BlockState cover = layers > 0 ? Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers)
                : land == Land.TUNDRA && pick < 0.28 && LandBlocks.soil(s) ? Blocks.GRASS.defaultBlockState() : Blocks.AIR.defaultBlockState();
        if (air == cover) return false;
        level.setBlock(p, cover, Block.UPDATE_CLIENTS);
        return true;
    }
}
