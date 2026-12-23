package com.explorationremix.world.surface.tree;

import com.explorationremix.block.HangingMossPlantBlock;
import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * {@code esoterra_depths:hanging_blossoms} (biome overhaul, Phase 2, 0.39.9): strands of blossoms hanging from a
 * crown's underside, as wisteria's do, {@code length} blocks long (the doc: 2 to 5): the vine's body down to its tip,
 * cut short where something is in the way. A share ({@code probability}) of the leaves with open air under them hang
 * one; with {@code only} set, only the leaves of that kind. With {@code clustered} a strand starts at the rim
 * and its neighbours carry shorter strands, leaving space beneath the centre of each bough.
 *
 * <p>0.43.3, for the cypresses' hanging moss: {@code chance} is the share of trees that hang any at all, and
 * {@code limbs} the share of the bare undersides of their wood that hang a strand as well as the leaves.
 */
public final class HangingBlossomsDecorator extends TreeDecorator {
    public static final Codec<HangingBlossomsDecorator> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("body").forGetter(d -> d.body),
            BlockStateProvider.CODEC.fieldOf("tip").forGetter(d -> d.tip),
            Codec.floatRange(0, 1).fieldOf("probability").forGetter(d -> d.probability),
            IntProvider.codec(1, 8).fieldOf("length").forGetter(d -> d.length),
            BlockStateProvider.CODEC.optionalFieldOf("only").forGetter(d -> java.util.Optional.ofNullable(d.only)),
            Codec.BOOL.optionalFieldOf("clustered", false).forGetter(d -> d.clustered),
            Codec.floatRange(0, 1).optionalFieldOf("chance", 1F).forGetter(d -> d.chance),
            Codec.floatRange(0, 1).optionalFieldOf("limbs", 0F).forGetter(d -> d.limbs)
    ).apply(i, (b, t, p, l, o, c, chance, limbs) -> new HangingBlossomsDecorator(b, t, p, l, o.orElse(null), c, chance, limbs)));

    private final BlockStateProvider body, tip, only;
    private final float probability, chance, limbs;
    private final IntProvider length;
    private final boolean clustered;

    public HangingBlossomsDecorator(BlockStateProvider body, BlockStateProvider tip, float probability, IntProvider length, BlockStateProvider only) {
        this(body, tip, probability, length, only, false, 1, 0);
    }

    private HangingBlossomsDecorator(BlockStateProvider body, BlockStateProvider tip, float probability, IntProvider length,
                                     BlockStateProvider only, boolean clustered, float chance, float limbs) {
        this.body = body;
        this.tip = tip;
        this.probability = probability;
        this.length = length;
        this.only = only;
        this.clustered = clustered;
        this.chance = chance;
        this.limbs = limbs;
    }

    @Override
    protected TreeDecoratorType<?> type() { return ERWorldgen.HANGING_BLOSSOMS_DECORATOR.get(); }

    @Override
    public void place(Context ctx) {
        RandomSource r = ctx.random();
        if (chance < 1 && r.nextFloat() >= chance) return;
        LevelReader level = ctx.level() instanceof LevelReader lr ? lr : null;
        Set<BlockPos> underside = clustered ? new LinkedHashSet<>() : Set.of();
        for (BlockPos leaf : ctx.leaves()) {
            if (!clustered && r.nextFloat() >= probability) continue;
            if (!ctx.isAir(leaf.below())) continue;
            if (only != null && level != null && !level.getBlockState(leaf).is(only.getState(r, leaf).getBlock())) continue;
            if (clustered) underside.add(leaf);
            else hang(ctx, r, leaf.below(), length.sample(r));
        }
        for (BlockPos centre : underside) {
            if (r.nextFloat() >= probability || !ctx.isAir(centre.below())) continue;
            boolean rim = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (ctx.isAir(centre.relative(d))) rim = true;
            }
            if (!rim) continue;
            int n = length.sample(r);
            hang(ctx, r, centre.below(), n);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos p = centre.relative(d);
                if (!underside.contains(p)) p = underside.contains(p.below()) ? p.below() : p.above();
                if (underside.contains(p) && r.nextBoolean()) {
                    hang(ctx, r, p.below(), Math.max(length.getMinValue(), n - 1 - r.nextInt(2)));
                }
            }
        }
        if (limbs > 0) {
            for (BlockPos log : ctx.logs()) {
                if (ctx.isAir(log.below()) && r.nextFloat() < limbs) hang(ctx, r, log.below(), length.sample(r));
            }
        }
    }

    /** A strand from {@code top} down, at most {@code n} long, stopping above anything in the way. */
    void hang(Context ctx, RandomSource r, BlockPos top, int n) {
        int room = 0;
        while (room < n && ctx.isAir(top.below(room)) && ctx.isAir(top.below(room + 1))) room++;
        if (room == 0) return;
        for (int k = 0; k < room; k++) {
            BlockPos p = top.below(k);
            BlockState s = (k == room - 1 ? tip : body).getState(r, p);
            if (s.hasProperty(HangingMossPlantBlock.ABOVE)) s = HangingMossPlantBlock.over(s, room - 1 - k);
            ctx.setBlock(p, s);
        }
    }

    BlockStateProvider body() { return body; }

    BlockStateProvider tip() { return tip; }
}
