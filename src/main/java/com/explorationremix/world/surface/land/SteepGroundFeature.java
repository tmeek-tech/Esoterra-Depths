package com.explorationremix.world.surface.land;

import com.explorationremix.world.structure.BuildingLand;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.List;

/**
 * {@code esoterra_depths:steep_ground} (biome overhaul, Phase 2, 0.39.9; the doc: "steep slopes are bare rock with scree
 * below, not grass on a cliff face"), in place of WWOO's cliff and scree patches. One run a chunk over the columns of
 * the {@code biomes} it lies in: where the ground falls {@code slope} blocks or more within two blocks of a column, its
 * soil goes and the land's rock shows ({@code rocks}: the first whose biomes hold the column, else {@code rock}); at the
 * foot of such a face the grass gives way to scree in ragged fans. Placed before the plants, so nothing grows on the rock.
 */
public final class SteepGroundFeature extends Feature<SteepGroundFeature.Config> implements LaysGround<SteepGroundFeature.Config> {
    /** A land's own rock and scree. */
    public record Rock(HolderSet<Biome> biomes, BlockStateProvider rock, BlockStateProvider scree) {
        public static final Codec<Rock> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Rock::biomes),
                BlockStateProvider.CODEC.fieldOf("rock").forGetter(Rock::rock),
                BlockStateProvider.CODEC.fieldOf("scree").forGetter(Rock::scree)
        ).apply(i, Rock::new));
    }

    public record Config(HolderSet<Biome> biomes, List<Rock> rocks, BlockStateProvider rock, BlockStateProvider scree, int slope,
                         float screeCover) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Config::biomes),
                Rock.CODEC.listOf().optionalFieldOf("rocks", List.of()).forGetter(Config::rocks),
                BlockStateProvider.CODEC.fieldOf("rock").forGetter(Config::rock),
                BlockStateProvider.CODEC.fieldOf("scree").forGetter(Config::scree),
                Codec.intRange(2, 16).optionalFieldOf("slope", 5).forGetter(Config::slope),
                Codec.floatRange(0, 1).optionalFieldOf("scree_cover", 0.55F).forGetter(Config::screeCover)
        ).apply(i, Config::new));
    }

    public SteepGroundFeature() { super(Config.CODEC); }

    /** How far off the ground is read to tell a face. */
    private static final int REACH = 2;

    @Override
    public BlockState laid(Config c, Holder<Biome> biome, BlockState top, Column at) {
        if (!LandBlocks.soil(top) || !c.biomes().contains(biome) || Math.max(at.rise(REACH), at.fall(REACH)) < c.slope()) return top;
        Rock rock = rock(c, biome);
        return (rock != null ? rock.rock() : c.rock()).getState(RandomSource.create(Hashing.mix(at.seed(), 0x57EE9, at.x(), at.z())), new BlockPos(at.x(), at.y(), at.z()));
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        Perlin fan = LandBlocks.noise(level.getSeed(), 5);
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        // the ground over the chunk and two blocks round it (or the water on it: a deep lake's bank is no cliff), under
        // the trees the chunks next door grew over it
        int[][] h = new int[20][20];
        for (int i = 0; i < 20; i++)
            for (int j = 0; j < 20; j++) h[i][j] = LandBlocks.ground(level, x0 + i - 2, z0 + j - 2).getY();
        boolean[][] steep = new boolean[20][20];
        for (int i = 2; i < 18; i++) {
            for (int j = 2; j < 18; j++) {
                for (int k = 0; k < 4 && !steep[i][j]; k++) {
                    int ni = i + (k == 0 ? 2 : k == 1 ? -2 : 0), nj = j + (k == 2 ? 2 : k == 3 ? -2 : 0);
                    if (Math.abs(h[ni][nj] - h[i][j]) < c.slope()) continue;
                    // (0.49.4) nor is a tower or a house that stands in the chunk next door already: a strip of bare stone lay along its wall
                    if (h[ni][nj] > h[i][j] && (ni < 2 || ni > 17 || nj < 2 || nj > 17)
                            && BuildingLand.taken(level, x0 + ni - 2, z0 + nj - 2, x0 + ni - 2, z0 + nj - 2)) continue;
                    // (0.45.8) a way into the caves is no cliff: neither its rim nor its floor turns to bare rock
                    int li = h[ni][nj] < h[i][j] ? ni : i, lj = h[ni][nj] < h[i][j] ? nj : j;
                    steep[i][j] = !CaveMouths.sunken(level, x0 + li - 2, z0 + lj - 2, h[li][lj]);
                }
            }
        }
        boolean any = false;
        for (int i = 2; i < 18; i++) {
            for (int j = 2; j < 18; j++) {
                int x = x0 + i - 2, z = z0 + j - 2, y = h[i][j];
                BlockPos top = new BlockPos(x, y, z);
                BlockState s = level.getBlockState(top);
                if (!LandBlocks.soil(s)) continue;
                Holder<Biome> b = level.getBiome(top.above());
                if (!c.biomes().contains(b)) continue;
                Rock rock = rock(c, b);
                if (steep[i][j]) {
                    // bare rock: the soil down to the stone under it
                    for (int k = 0; k < 7; k++) {
                        BlockPos q = top.below(k);
                        if (!LandBlocks.soil(level.getBlockState(q))) break;
                        level.setBlock(q, (rock != null ? rock.rock() : c.rock()).getState(r, q), Block.UPDATE_CLIENTS);
                    }
                    LandBlocks.checkPlants(level, top);
                    any = true;
                    continue;
                }
                // scree at the foot of a face: a steep column within two blocks that stands higher
                boolean foot = false;
                for (int di = -2; di <= 2 && !foot; di++)
                    for (int dj = -2; dj <= 2; dj++)
                        if (i + di >= 2 && i + di < 18 && j + dj >= 2 && j + dj < 18 && steep[i + di][j + dj] && h[i + di][j + dj] > y + 1) {
                            foot = true;
                            break;
                        }
                if (!foot) continue;
                double v = 0.5 + 0.5 * fan.noise2(x / 6.0, z / 6.0);
                if (v > c.screeCover()) continue;
                level.setBlock(top, (rock != null ? rock.scree() : c.scree()).getState(r, top), Block.UPDATE_CLIENTS);
                LandBlocks.checkPlants(level, top);
                any = true;
            }
        }
        return any;
    }

    private static Rock rock(Config c, Holder<Biome> b) {
        for (Rock k : c.rocks()) if (k.biomes().contains(b)) return k;
        return null;
    }
}
