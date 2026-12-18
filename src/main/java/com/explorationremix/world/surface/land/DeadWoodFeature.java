package com.explorationremix.world.surface.land;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.Locale;
import java.util.Optional;

/**
 * {@code esoterra_depths:dead_wood} (biome overhaul, Phase 2, 0.39.9; the doc: "dead snags still standing and mossy
 * stumps, all of real logs"): a snag, a dead trunk {@code height} blocks tall with a stub or two of broken branch and
 * bracket fungus up its sides; or a stump a block or two high, moss on its top and a root or two lying out from its foot.
 */
public final class DeadWoodFeature extends Feature<DeadWoodFeature.Config> {
    public enum Kind implements StringRepresentable {
        SNAG, STUMP;

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Config(Kind kind, BlockStateProvider log, IntProvider height, BlockStateProvider mossBlock, float moss,
                         Optional<BlockStateProvider> bracket, float bracketChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Kind.CODEC.fieldOf("kind").forGetter(Config::kind),
                BlockStateProvider.CODEC.fieldOf("log").forGetter(Config::log),
                IntProvider.codec(1, 16).fieldOf("height").forGetter(Config::height),
                BlockStateProvider.CODEC.fieldOf("moss_block").forGetter(Config::mossBlock),
                Codec.floatRange(0, 1).optionalFieldOf("moss", 0.7F).forGetter(Config::moss),
                BlockStateProvider.CODEC.optionalFieldOf("bracket").forGetter(Config::bracket),
                Codec.floatRange(0, 1).optionalFieldOf("bracket_chance", 0.3F).forGetter(Config::bracketChance)
        ).apply(i, Config::new));
    }

    public DeadWoodFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        if (!LandBlocks.soil(level.getBlockState(o.below()))) return false;
        int h = c.height().sample(r);
        for (int i = 0; i < h + 1; i++) if (!LandBlocks.open(level.getBlockState(o.above(i)))) return false;
        for (int i = 0; i < h; i++) level.setBlock(o.above(i), axis(c.log().getState(r, o.above(i)), Direction.Axis.Y), Block.UPDATE_CLIENTS);
        if (c.kind() == Kind.STUMP) {
            BlockPos top = o.above(h);
            if (r.nextFloat() < c.moss()) level.setBlock(top, c.mossBlock().getState(r, top), Block.UPDATE_CLIENTS);
            // a root or two lying out over the ground from the foot
            int roots = r.nextInt(3);
            for (int k = 0; k < roots; k++) {
                Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
                BlockPos p = o.relative(d);
                if (LandBlocks.open(level.getBlockState(p)) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP))
                    level.setBlock(p, axis(c.log().getState(r, p), d.getAxis()), Block.UPDATE_CLIENTS);
            }
            return true;
        }
        // a snag: a broken stub of branch or two, and brackets up its sides
        int stubs = 1 + r.nextInt(2);
        for (int k = 0; k < stubs; k++) {
            Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
            BlockPos p = o.above(Math.max(2, h / 2 + r.nextInt(Math.max(1, h / 2)))).relative(d);
            if (p.getY() >= o.getY() + h) continue;
            if (LandBlocks.open(level.getBlockState(p))) level.setBlock(p, axis(c.log().getState(r, p), d.getAxis()), Block.UPDATE_CLIENTS);
        }
        if (c.bracket().isPresent()) {
            for (int i = 1; i < h; i++) {
                if (r.nextFloat() >= c.bracketChance()) continue;
                Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
                BlockPos p = o.above(i).relative(d);
                if (!level.getBlockState(p).isAir()) continue;
                BlockState b = c.bracket().get().getState(r, p);
                if (b.hasProperty(HorizontalDirectionalBlock.FACING)) b = b.setValue(HorizontalDirectionalBlock.FACING, d);
                level.setBlock(p, b, Block.UPDATE_CLIENTS);
            }
        }
        return true;
    }

    static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }
}
