package com.explorationremix.world.surface.tree;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code esoterra_depths:bracket_fungus} (biome overhaul, Phase 2, 0.39.9): shelves of bracket fungus up an old
 * trunk, as the doc puts them on old trunks in the dark and old-growth woods. A share of trees ({@code probability}) get
 * one to {@code most}; each sits on a side of an upright log of the trunk, from {@code low} to {@code high} blocks over
 * the foot, where the block beside it is open, turned away from the trunk (a ShelfFungusBlock faces away from its wall),
 * often two or three stacked a block or two apart as real brackets grow.
 */
public final class BracketFungusDecorator extends TreeDecorator {
    public static final Codec<BracketFungusDecorator> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("block").forGetter(d -> d.block),
            Codec.floatRange(0, 1).fieldOf("probability").forGetter(d -> d.probability),
            Codec.intRange(1, 12).optionalFieldOf("most", 4).forGetter(d -> d.most),
            Codec.intRange(0, 32).optionalFieldOf("low", 1).forGetter(d -> d.low),
            Codec.intRange(1, 48).optionalFieldOf("high", 8).forGetter(d -> d.high)
    ).apply(i, BracketFungusDecorator::new));

    private final BlockStateProvider block;
    private final float probability;
    private final int most, low, high;

    public BracketFungusDecorator(BlockStateProvider block, float probability, int most, int low, int high) {
        this.block = block;
        this.probability = probability;
        this.most = most;
        this.low = low;
        this.high = high;
    }

    @Override
    protected TreeDecoratorType<?> type() { return ERWorldgen.BRACKET_FUNGUS_DECORATOR.get(); }

    @Override
    public void place(Context ctx) {
        RandomSource r = ctx.random();
        if (ctx.logs().isEmpty() || r.nextFloat() >= probability) return;
        int foot = ctx.logs().get(0).getY();
        LevelReader level = ctx.level() instanceof LevelReader lr ? lr : null;
        // the trunk's upright logs in reach, and the open sides beside them
        List<BlockPos[]> spots = new ArrayList<>();
        for (BlockPos log : ctx.logs()) {
            int up = log.getY() - foot;
            if (up < low || up > high) continue;
            if (level != null) {
                BlockState s = level.getBlockState(log);
                if (s.hasProperty(RotatedPillarBlock.AXIS) && s.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y) continue;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos at = log.relative(d);
                if (ctx.isAir(at) && ctx.isAir(at.above()) || ctx.isAir(at) && ctx.isAir(at.below())) spots.add(new BlockPos[]{at, log});
            }
        }
        if (spots.isEmpty()) return;
        int n = 1 + r.nextInt(most);
        for (int k = 0; k < n && !spots.isEmpty(); k++) {
            BlockPos[] s = spots.remove(r.nextInt(spots.size()));
            Direction away = Direction.fromDelta(s[0].getX() - s[1].getX(), 0, s[0].getZ() - s[1].getZ());
            if (away == null || !ctx.isAir(s[0])) continue;
            put(ctx, r, s[0], away);
            // a second shelf a block or two over or under the first, on the same face
            if (r.nextInt(3) != 0) {
                BlockPos next = s[0].above(r.nextBoolean() ? 2 : 1);
                if (r.nextBoolean()) next = s[0].below(r.nextBoolean() ? 2 : 1);
                if (ctx.isAir(next) && ctx.logs().contains(next.relative(away.getOpposite()))) put(ctx, r, next, away);
            }
        }
    }

    private void put(Context ctx, RandomSource r, BlockPos at, Direction away) {
        BlockState s = block.getState(r, at);
        if (s.hasProperty(HorizontalDirectionalBlock.FACING)) s = s.setValue(HorizontalDirectionalBlock.FACING, away);
        ctx.setBlock(at, s);
    }
}
