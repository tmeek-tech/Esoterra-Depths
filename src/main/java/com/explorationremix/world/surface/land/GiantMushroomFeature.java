package com.explorationremix.world.surface.land;

import com.explorationremix.block.GiantGlowcapBlock;
import com.explorationremix.registry.ERBlocks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.Map;

/**
 * {@code esoterra_depths:giant_mushroom} (biome overhaul, Phase 5, 0.44.1): one giant mushroom, shaped by
 * {@link MushroomPlan}, brown or red of vanilla's own blocks, or a pale glowcap. It grows on soil and mycelium, with its
 * foot carried down a slope, where at most a seventh of it would run into something; its cap may touch the next one's.
 */
public final class GiantMushroomFeature extends Feature<GiantMushroomFeature.Config> {
    /** Which mushroom's blocks it is made of. */
    public enum Kind implements StringRepresentable {
        BROWN("brown"), RED("red"), GLOWCAP("glowcap");

        static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
        private final String name;

        Kind(String name) { this.name = name; }

        @Override
        public String getSerializedName() { return name; }
    }

    /**
     * @param height how high over the foot the cap's rim lies
     * @param radius how far the cap reaches from its middle
     * @param lean   how far the stem leans, in blocks along per block up
     */
    public record Config(Kind kind, MushroomPlan.Shape shape, IntProvider height, IntProvider radius, FloatProvider lean) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Kind.CODEC.fieldOf("kind").forGetter(Config::kind),
                Codec.STRING.xmap(MushroomPlan.Shape::of, s -> s.name().toLowerCase(java.util.Locale.ROOT)).fieldOf("shape").forGetter(Config::shape),
                IntProvider.codec(1, 24).fieldOf("height").forGetter(Config::height),
                IntProvider.codec(1, 9).fieldOf("radius").forGetter(Config::radius),
                FloatProvider.codec(0, 1).fieldOf("lean").forGetter(Config::lean)
        ).apply(i, Config::new));
    }

    /** How far down a slope the foot is carried, and one part in how many of a mushroom may be in something's way. */
    private static final int FOOT = 4, SPARE = 7;

    public GiantMushroomFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos foot = ctx.origin();
        if (!roots(level.getBlockState(foot.below()))) return false;
        MushroomPlan plan = MushroomPlan.build(c.shape(), c.height().sample(r), c.radius().sample(r), c.lean().sample(r), c.kind() == Kind.GLOWCAP, r);
        if (foot.getY() + plan.rim + 16 >= level.getMaxBuildHeight()) return false;
        int stopped = 0;
        for (Map.Entry<BlockPos, MushroomPlan.Part> e : plan.blocks.entrySet()) {
            BlockPos p = foot.offset(e.getKey());
            BlockState s = level.getBlockState(p);
            if (gives(s)) continue;
            // the stem has to stand free but for the ground its foot swells into, and a cap may cut into another by its edge only
            if (e.getValue() != MushroomPlan.Part.STEM) stopped++;
            else if (e.getKey().getY() > 1) return false;
        }
        if (stopped * SPARE > plan.blocks.size()) return false;
        for (Map.Entry<BlockPos, MushroomPlan.Part> e : plan.blocks.entrySet()) {
            BlockPos at = e.getKey(), p = foot.offset(at);
            if (gives(level.getBlockState(p))) level.setBlock(p, block(c.kind(), plan, at, e.getValue()), Block.UPDATE_CLIENTS);
            if (at.getY() == 0 && e.getValue() == MushroomPlan.Part.STEM) root(level, p, block(c.kind(), plan, at, e.getValue()));
        }
        return true;
    }

    /** Carries the foot down to the ground where the ground falls away under it. */
    private static void root(WorldGenLevel level, BlockPos foot, BlockState stem) {
        BlockPos p = foot.below();
        for (int k = 0; k < FOOT && gives(level.getBlockState(p)); k++, p = p.below()) level.setBlock(p, stem, Block.UPDATE_CLIENTS);
    }

    /** What a giant mushroom grows on. */
    static boolean roots(BlockState s) { return s.is(BlockTags.DIRT) || s.is(BlockTags.MUSHROOM_GROW_BLOCK); }

    private static boolean gives(BlockState s) {
        return s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS) || s.is(Blocks.BROWN_MUSHROOM)
                || s.is(Blocks.RED_MUSHROOM) || s.is(ERBlocks.PALE_GLOWCAP.get()) || s.getFluidState().is(FluidTags.WATER) && !s.blocksMotion();
    }

    private static BlockState block(Kind kind, MushroomPlan plan, BlockPos at, MushroomPlan.Part part) {
        if (kind == Kind.GLOWCAP) {
            return switch (part) {
                case STEM -> ERBlocks.GIANT_GLOWCAP_STEM.get().defaultBlockState();
                case SKIN -> ERBlocks.GIANT_GLOWCAP.get().defaultBlockState();
                case HALF -> ERBlocks.GIANT_GLOWCAP.get().defaultBlockState().setValue(GiantGlowcapBlock.PART, GiantGlowcapBlock.Part.HALF);
                case GILLS -> ERBlocks.GIANT_GLOWCAP.get().defaultBlockState().setValue(GiantGlowcapBlock.PART, GiantGlowcapBlock.Part.GILLS);
            };
        }
        if (part == MushroomPlan.Part.STEM)
            return Blocks.MUSHROOM_STEM.defaultBlockState().setValue(HugeMushroomBlock.UP, false).setValue(HugeMushroomBlock.DOWN, false);
        BlockState cap = (kind == Kind.BROWN ? Blocks.BROWN_MUSHROOM_BLOCK : Blocks.RED_MUSHROOM_BLOCK).defaultBlockState();
        for (Direction d : Direction.values()) cap = cap.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), plan.skinned(at, d));
        return cap;
    }
}
