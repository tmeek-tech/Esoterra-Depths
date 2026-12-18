package com.explorationremix.world.surface.land;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@code esoterra_depths:fallen_log} (biome overhaul, Phase 2, 0.39.9; the doc: "old woods hold fallen logs grown over
 * with moss ... all of real logs"): a trunk lying on the forest floor, {@code length} blocks along x or z, its logs
 * turned to lie along it, over ground that may dip a block under it but never rises into it; moss carpets its top here
 * and there ({@code moss}), and now and then something grows on it ({@code top}, as mushrooms).
 */
public final class FallenLogFeature extends Feature<FallenLogFeature.Config> {
    public record Config(BlockStateProvider log, IntProvider length, float moss, BlockStateProvider mossBlock, Optional<BlockStateProvider> top,
                         float topChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockStateProvider.CODEC.fieldOf("log").forGetter(Config::log),
                IntProvider.codec(2, 14).fieldOf("length").forGetter(Config::length),
                Codec.floatRange(0, 1).optionalFieldOf("moss", 0.5F).forGetter(Config::moss),
                BlockStateProvider.CODEC.fieldOf("moss_block").forGetter(Config::mossBlock),
                BlockStateProvider.CODEC.optionalFieldOf("top").forGetter(Config::top),
                Codec.floatRange(0, 1).optionalFieldOf("top_chance", 0.1F).forGetter(Config::topChance)
        ).apply(i, Config::new));
    }

    public FallenLogFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        Direction along = r.nextBoolean() ? Direction.EAST : Direction.SOUTH;
        int len = c.length().sample(r);
        BlockPos start = ctx.origin().relative(along, -len / 2);
        int y = start.getY();
        List<BlockPos> logs = new ArrayList<>();
        int gaps = 0;
        for (int i = 0; i < len; i++) {
            BlockPos p = start.relative(along, i).atY(y);
            if (!LandBlocks.open(level.getBlockState(p))) return false;
            BlockState under = level.getBlockState(p.below());
            if (!under.isFaceSturdy(level, p.below(), Direction.UP)) {
                // a dip of one block under the middle, never at the ends
                if (i == 0 || i == len - 1 || ++gaps > 1 || !level.getBlockState(p.below(2)).isFaceSturdy(level, p.below(2), Direction.UP)) return false;
            }
            logs.add(p);
        }
        for (BlockPos p : logs) {
            BlockState s = c.log().getState(r, p);
            if (s.hasProperty(RotatedPillarBlock.AXIS)) s = s.setValue(RotatedPillarBlock.AXIS, along.getAxis());
            level.setBlock(p, s, Block.UPDATE_CLIENTS);
        }
        for (BlockPos p : logs) {
            BlockPos up = p.above();
            if (!level.getBlockState(up).isAir()) continue;
            if (r.nextFloat() < c.moss()) level.setBlock(up, c.mossBlock().getState(r, up), Block.UPDATE_CLIENTS);
            else if (c.top().isPresent() && r.nextFloat() < c.topChance()) {
                BlockState t = c.top().get().getState(r, up);
                if (t.canSurvive(level, up)) level.setBlock(up, t, Block.UPDATE_CLIENTS);
            }
        }
        return true;
    }
}
