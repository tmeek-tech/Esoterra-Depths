package com.explorationremix.world.surface.tree;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import net.minecraft.util.valueproviders.IntProvider;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code esoterra_depths:climbing_wisteria} (biome overhaul, Phase 2, 0.39.9; the doc: "some climb old oaks instead
 * and hang from their branches"): a wisteria grown up into another tree. On a share of trees ({@code probability}) one
 * to three patches of its crown, {@code radius} blocks round a leaf low on its outside, turn to wisteria's flowering
 * leaves (each keeping the place's distance from a log, so none decay), and blossoms hang from under them.
 */
public final class ClimbingWisteriaDecorator extends TreeDecorator {
    public static final Codec<ClimbingWisteriaDecorator> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("leaves").forGetter(d -> d.leaves),
            BlockStateProvider.CODEC.fieldOf("body").forGetter(d -> d.body),
            BlockStateProvider.CODEC.fieldOf("tip").forGetter(d -> d.tip),
            Codec.floatRange(0, 1).fieldOf("probability").forGetter(d -> d.probability),
            IntProvider.codec(1, 4).optionalFieldOf("radius", net.minecraft.util.valueproviders.UniformInt.of(2, 3)).forGetter(d -> d.radius),
            IntProvider.codec(1, 8).fieldOf("length").forGetter(d -> d.length)
    ).apply(i, ClimbingWisteriaDecorator::new));

    private final BlockStateProvider leaves, body, tip;
    private final float probability;
    private final IntProvider radius, length;

    public ClimbingWisteriaDecorator(BlockStateProvider leaves, BlockStateProvider body, BlockStateProvider tip, float probability, IntProvider radius,
                                     IntProvider length) {
        this.leaves = leaves;
        this.body = body;
        this.tip = tip;
        this.probability = probability;
        this.radius = radius;
        this.length = length;
    }

    @Override
    protected TreeDecoratorType<?> type() { return ERWorldgen.CLIMBING_WISTERIA_DECORATOR.get(); }

    @Override
    public void place(Context ctx) {
        RandomSource r = ctx.random();
        if (ctx.leaves().isEmpty() || r.nextFloat() >= probability || !(ctx.level() instanceof LevelReader level)) return;
        // the crown's lower outside: leaves with open air under them, in its lower half
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (BlockPos p : ctx.leaves()) {
            lo = Math.min(lo, p.getY());
            hi = Math.max(hi, p.getY());
        }
        int mid = (lo + hi) / 2;
        List<BlockPos> under = new ArrayList<>();
        for (BlockPos p : ctx.leaves()) if (p.getY() <= mid && ctx.isAir(p.below())) under.add(p);
        if (under.isEmpty()) return;
        HangingBlossomsDecorator hang = new HangingBlossomsDecorator(body, tip, 1, length, null);
        int patches = 1 + r.nextInt(3);
        java.util.Set<BlockPos> all = new java.util.HashSet<>(ctx.leaves());
        for (int k = 0; k < patches; k++) {
            BlockPos c = under.get(r.nextInt(under.size()));
            int rad = radius.sample(r);
            List<BlockPos> turned = new ArrayList<>();
            for (BlockPos q : BlockPos.betweenClosed(c.offset(-rad, -1, -rad), c.offset(rad, rad, rad))) {
                if (!all.contains(q) || q.distSqr(c) > (rad + 0.5) * (rad + 0.5)) continue;
                BlockState was = level.getBlockState(q);
                if (!was.hasProperty(LeavesBlock.DISTANCE)) continue;
                BlockState s = leaves.getState(r, q);
                if (s.hasProperty(LeavesBlock.DISTANCE)) s = s.setValue(LeavesBlock.DISTANCE, was.getValue(LeavesBlock.DISTANCE));
                if (s.hasProperty(LeavesBlock.PERSISTENT)) s = s.setValue(LeavesBlock.PERSISTENT, was.getValue(LeavesBlock.PERSISTENT));
                ctx.setBlock(q.immutable(), s);
                turned.add(q.immutable());
            }
            for (BlockPos q : turned) if (ctx.isAir(q.below()) && r.nextFloat() < 0.45F) hang.hang(ctx, r, q.below(), length.sample(r));
        }
    }
}
