package com.explorationremix.world.surface.land;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * {@code esoterra_depths:leaf_litter} (biome overhaul, Phase 2, 0.39.9; the doc: leaf litter, tinted like the leaves
 * above it, in place of WWOO's coarse dirt and podzol on wood floors): Immersive Weathering's leaf piles on the ground
 * under a crown, each the kind of the leaves over it ({@code piles}: leaves to pile), so oak litter lies under oaks and
 * birch litter under birches, and its colour follows theirs. {@code tries} columns of the chunk, a pile where leaves hang
 * within {@code reach} blocks over open ground, {@code layers} deep (0 is Immersive Weathering's thinnest). Placed after
 * the trees.
 */
public final class LeafLitterFeature extends Feature<LeafLitterFeature.Config> {
    public record Config(Map<ResourceLocation, ResourceLocation> piles, int tries, int reach, IntProvider layers) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(ResourceLocation.CODEC, ResourceLocation.CODEC).fieldOf("piles").forGetter(Config::piles),
                Codec.intRange(1, 256).fieldOf("tries").forGetter(Config::tries),
                Codec.intRange(2, 40).optionalFieldOf("reach", 20).forGetter(Config::reach),
                IntProvider.codec(0, 7).fieldOf("layers").forGetter(Config::layers)
        ).apply(i, Config::new));
    }

    /** Each config's piles, as blocks (a pile whose mod is missing is left out). */
    private final Map<Config, Map<Block, Block>> resolved = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public LeafLitterFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        Map<Block, Block> piles = resolved.computeIfAbsent(c, LeafLitterFeature::resolve);
        if (piles.isEmpty()) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        boolean any = false;
        for (int t = 0; t < c.tries(); t++) {
            int x = x0 + r.nextInt(16), z = z0 + r.nextInt(16);
            BlockPos ground = LandBlocks.ground(level, x, z);
            BlockPos at = ground.above();
            BlockState here = level.getBlockState(at);
            if (!(here.isAir() || here.is(Blocks.GRASS) || here.is(Blocks.FERN))) continue;
            if (!LandBlocks.soil(level.getBlockState(ground))) continue;
            Block pile = null;
            for (int dy = 1; dy <= c.reach(); dy++) {
                BlockState s = level.getBlockState(at.above(dy));
                if (s.is(BlockTags.LEAVES)) {
                    pile = piles.get(s.getBlock());
                    break;
                }
                // Leaves fall past boughs and whatever hangs from them or grows on them (0.43.3: moss had cut the litter short).
                if (s.blocksMotion() && !s.is(BlockTags.LOGS)) break;
            }
            if (pile == null) continue;
            BlockState p = withLayers(pile.defaultBlockState(), c.layers().sample(r));
            if (!p.canSurvive(level, at)) continue;
            level.setBlock(at, p, Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    private static Map<Block, Block> resolve(Config c) {
        Map<Block, Block> out = new HashMap<>();
        c.piles().forEach((leaves, pile) -> {
            Block l = ForgeRegistries.BLOCKS.getValue(leaves), p = ForgeRegistries.BLOCKS.getValue(pile);
            if (l != null && p != null && l != Blocks.AIR && p != Blocks.AIR) out.put(l, p);
        });
        return out;
    }

    /** A pile's state with its {@code layers} set, where it has them. */
    static BlockState withLayers(BlockState s, int layers) {
        Property<?> p = s.getBlock().getStateDefinition().getProperty("layers");
        if (p instanceof IntegerProperty ip) {
            int lo = ip.getPossibleValues().stream().mapToInt(Integer::intValue).min().orElse(0);
            int hi = ip.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
            s = s.setValue(ip, Math.max(lo, Math.min(hi, lo + layers)));
        }
        return s;
    }
}
