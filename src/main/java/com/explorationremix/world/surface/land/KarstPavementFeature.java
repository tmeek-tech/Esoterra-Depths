package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/**
 * {@code esoterra_depths:karst_pavement} (biome overhaul, Phase 2, 0.39.9): the Karst Fields' pale limestone pavement
 * (the doc: "split by deep cracks, ferns in the cracks, sinkholes opening through it"). Over most of the land's ground
 * the grass and soil give way to flat blocks of limestone (clints), split along two crossing fields of cracks (grikes)
 * two to four blocks deep, mossy at the bottom and grown with ferns; patches of grass stay between. One run a chunk,
 * over the columns of the {@code biomes} it lies in; a column whose top is not soil (a sinkhole's drop, a pool) stays.
 */
public final class KarstPavementFeature extends Feature<KarstPavementFeature.Config> implements LaysGround<KarstPavementFeature.Config> {
    public record Config(HolderSet<Biome> biomes, BlockStateProvider stone, BlockStateProvider floor, BlockStateProvider plant,
                         float plantChance, float cover) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Config::biomes),
                BlockStateProvider.CODEC.fieldOf("stone").forGetter(Config::stone),
                BlockStateProvider.CODEC.fieldOf("floor").forGetter(Config::floor),
                BlockStateProvider.CODEC.fieldOf("plant").forGetter(Config::plant),
                Codec.floatRange(0, 1).optionalFieldOf("plant_chance", 0.5F).forGetter(Config::plantChance),
                Codec.floatRange(0, 1).optionalFieldOf("cover", 0.7F).forGetter(Config::cover)
        ).apply(i, Config::new));
    }

    public KarstPavementFeature() { super(Config.CODEC); }

    /** Where the pavement lies: over the cover's line ({@link #cut}), a share of the ground, the rest grass. */
    private static double patch(Perlin patch, int x, int z) {
        return patch.noise2(x / 38.0, z / 38.0) + 0.45 * patch.noise2(x / 11.0 + 40, z / 11.0 + 40);
    }

    private static double cut(Config c) { return 0.55 - 1.1 * c.cover(); }

    @Override
    public BlockState laid(Config c, Holder<Biome> biome, BlockState top, Column at) {
        if (!c.biomes().contains(biome) || !LandBlocks.soil(top) || patch(LandBlocks.noise(at.seed(), 0), at.x(), at.z()) < cut(c)) return top;
        return c.stone().getState(RandomSource.create(Hashing.mix(at.seed(), 0xCA257, at.x(), at.z())), new BlockPos(at.x(), at.y(), at.z()));
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        long seed = level.getSeed();
        Perlin patch = LandBlocks.noise(seed, 0), crackA = LandBlocks.noise(seed, 1), crackB = LandBlocks.noise(seed, 2), depthN = LandBlocks.noise(seed, 3);
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        boolean any = false;
        double cut = cut(c);
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                BlockPos g = LandBlocks.ground(level, x, z);
                Holder<Biome> b = level.getBiome(g.above());
                if (!c.biomes().contains(b)) continue;
                BlockState top = level.getBlockState(g);
                if (!LandBlocks.soil(top)) continue;
                double p = patch(patch, x, z);
                if (p < cut) continue;
                // the pavement: the soil down to the rock turned to limestone, flush with the ground
                int soilDepth = 0;
                while (soilDepth < 6 && LandBlocks.soil(level.getBlockState(g.below(soilDepth)))) soilDepth++;
                double a = Math.abs(crackA.noise2(x / 9.0, z / 9.0)), bb = Math.abs(crackB.noise2(x / 7.0 + 50, z / 7.0 + 50));
                boolean grike = Math.min(a, bb) < 0.05 && p > cut + 0.05;
                int depth = grike ? 2 + (int) Math.floor(2.0 * (0.5 + 0.5 * depthN.noise2(x / 5.0, z / 5.0))) : 0;
                // A thin roof over water or a cave must stay intact. Do not line through ore, roots or structures.
                int thickness = Math.max(soilDepth, depth + 2);
                for (int k = soilDepth; k < thickness; k++) {
                    if (!level.getBlockState(g.below(k)).is(BlockTags.BASE_STONE_OVERWORLD)) {
                        thickness = k;
                        break;
                    }
                }
                if (thickness < depth + 2) {
                    grike = false;
                    depth = 0;
                }
                for (int k = 0; k < thickness; k++) {
                    BlockPos q = g.below(k);
                    if (k < depth) level.setBlock(q, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    else if (k == depth && grike) level.setBlock(q, c.floor().getState(r, q), Block.UPDATE_CLIENTS);
                    else level.setBlock(q, c.stone().getState(r, q), Block.UPDATE_CLIENTS);
                }
                // what grew on the soil goes with it; ferns grow in the cracks
                LandBlocks.checkPlants(level, g);
                if (grike && r.nextFloat() < c.plantChance()) {
                    BlockPos at = g.below(depth - 1);
                    BlockState plant = c.plant().getState(r, at);
                    if (plant.canSurvive(level, at)) level.setBlock(at, plant, Block.UPDATE_CLIENTS);
                }
                any = true;
            }
        }
        return any;
    }
}
