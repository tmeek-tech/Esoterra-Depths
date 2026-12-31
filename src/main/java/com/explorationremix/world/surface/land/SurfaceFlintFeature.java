package com.explorationremix.world.surface.land;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * {@code esoterra_depths:surface_flint} (biome overhaul, Phase 4, 0.42.0): loose flint lying on open ground, a few
 * pieces near each other. William Wythers' Overhauled Overworld scattered stone buttons over its badlands and deserts,
 * which Esoterra: Core turned into its loose flint until its 0.157.0; this lays that flint itself, as WWOO is gone
 * (the plan's flint card: on the badlands, none in the deserts). The block is another mod's, looked up by its id: where
 * it is missing nothing is laid.
 *
 * @see <a href="https://claude.ai/artifact/PrDcu3b4jtSBQG9Rqtbawi">the biome overhaul's plan</a>
 */
public final class SurfaceFlintFeature extends Feature<SurfaceFlintFeature.Config> {
    /**
     * @param block  the loose flint's id
     * @param pieces how many lie in a group
     * @param spread how far from the first the others may lie
     * @param ground what the flint lies on
     */
    public record Config(ResourceLocation block, IntProvider pieces, int spread, TagKey<Block> ground) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Config::block),
                IntProvider.codec(1, 16).fieldOf("pieces").forGetter(Config::pieces),
                Codec.intRange(0, 7).optionalFieldOf("spread", 3).forGetter(Config::spread),
                TagKey.codec(Registries.BLOCK).fieldOf("ground").forGetter(Config::ground)
        ).apply(i, Config::new));
    }

    public SurfaceFlintFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config config = ctx.config();
        Block flint = ForgeRegistries.BLOCKS.getValue(config.block());
        if (flint == null || flint == Blocks.AIR) return false;
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        BlockPos origin = ctx.origin();
        int n = config.pieces().sample(r), spread = config.spread(), laid = 0;
        for (int k = 0; k < n; k++) {
            int x = origin.getX() + (k == 0 ? 0 : r.nextInt(2 * spread + 1) - spread);
            int z = origin.getZ() + (k == 0 ? 0 : r.nextInt(2 * spread + 1) - spread);
            BlockPos ground = LandBlocks.ground(level, x, z);
            BlockState under = level.getBlockState(ground);
            if (!under.is(config.ground()) || !under.isFaceSturdy(level, ground, Direction.UP) || !level.isEmptyBlock(ground.above())) continue;
            // more than a dusting of sand covers it: it would lie in a hole (0.50.8)
            if (FineSand.over(x, z) >= 0.25) continue;
            level.setBlock(ground.above(), state(flint, r), Block.UPDATE_CLIENTS);
            laid++;
        }
        return laid > 0;
    }

    /** One or two pieces, turned any way: the block's own properties, read by name so the mod is not needed to build. */
    private static BlockState state(Block flint, RandomSource r) {
        BlockState s = flint.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
            s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.Plane.HORIZONTAL.getRandomDirection(r));
        Property<?> pieces = flint.getStateDefinition().getProperty("pieces");
        if (pieces != null && r.nextInt(3) == 0) s = more(s, pieces);
        return s;
    }

    private static <T extends Comparable<T>> BlockState more(BlockState s, Property<T> pieces) {
        T most = s.getValue(pieces);
        for (T v : pieces.getPossibleValues()) if (v.compareTo(most) > 0) most = v;
        return s.setValue(pieces, most);
    }
}
