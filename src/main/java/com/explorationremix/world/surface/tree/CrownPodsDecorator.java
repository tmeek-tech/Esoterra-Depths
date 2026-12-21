package com.explorationremix.world.surface.tree;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code esoterra_depths:crown_pods} (biome overhaul, Phase 4, 0.42.0): cocoa pods hanging under a palm's crown, the
 * way dates hang under a date palm's. Vanilla's own cocoa decorator only reaches the two logs over a tree's foot; this
 * one takes the upright jungle logs within {@code depth} blocks under the tree's top, so the pods sit just under the
 * fronds. A share of the trees ({@code probability}) carry one to {@code most}, of any age.
 */
public final class CrownPodsDecorator extends TreeDecorator {
    public static final Codec<CrownPodsDecorator> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.floatRange(0, 1).fieldOf("probability").forGetter(d -> d.probability),
            Codec.intRange(1, 8).optionalFieldOf("most", 3).forGetter(d -> d.most),
            Codec.intRange(1, 6).optionalFieldOf("depth", 2).forGetter(d -> d.depth)
    ).apply(i, CrownPodsDecorator::new));

    private final float probability;
    private final int most, depth;

    public CrownPodsDecorator(float probability, int most, int depth) {
        this.probability = probability;
        this.most = most;
        this.depth = depth;
    }

    @Override
    protected TreeDecoratorType<?> type() { return ERWorldgen.CROWN_PODS_DECORATOR.get(); }

    @Override
    public void place(Context ctx) {
        RandomSource r = ctx.random();
        if (ctx.logs().isEmpty() || r.nextFloat() >= probability) return;
        int top = Integer.MIN_VALUE;
        for (BlockPos log : ctx.logs()) top = Math.max(top, log.getY());
        List<BlockPos[]> spots = new ArrayList<>();
        for (BlockPos log : ctx.logs()) {
            // under the boss: the boughs' own logs lie level, and a pod only holds to a jungle log
            if (log.getY() >= top || log.getY() < top - depth - 1) continue;
            if (!ctx.level().isStateAtPosition(log, s -> s.is(BlockTags.JUNGLE_LOGS)
                    && (!s.hasProperty(RotatedPillarBlock.AXIS) || s.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y))) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos at = log.relative(d);
                if (ctx.isAir(at)) spots.add(new BlockPos[]{at, log});
            }
        }
        int n = 1 + r.nextInt(most);
        for (int k = 0; k < n && !spots.isEmpty(); k++) {
            BlockPos[] s = spots.remove(r.nextInt(spots.size()));
            if (!ctx.isAir(s[0])) continue;
            Direction toLog = Direction.fromDelta(s[1].getX() - s[0].getX(), 0, s[1].getZ() - s[0].getZ());
            if (toLog == null) continue;
            ctx.setBlock(s[0], Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.FACING, toLog).setValue(CocoaBlock.AGE, r.nextInt(3)));
        }
    }
}
