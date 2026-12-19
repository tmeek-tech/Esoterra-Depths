package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

import java.util.function.IntBinaryOperator;
import java.util.stream.Stream;

/**
 * Place small clumps along a loose curve. The selector outside this placement chooses a single
 * species for the entire drift. Each clump follows its own patch of ground, even on a hillside.
 */
public final class DriftPlacement extends PlacementModifier {
    public static final Codec<DriftPlacement> CODEC = Pattern.CODEC.xmap(DriftPlacement::new, f -> f.pattern).codec();
    private final Pattern pattern;

    private DriftPlacement(Pattern pattern) { this.pattern = pattern; }

    record Pattern(int clumps, int reach) {
        static final MapCodec<Pattern> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(2, 16).fieldOf("clumps").forGetter(Pattern::clumps),
                Codec.intRange(2, 10).fieldOf("reach").forGetter(Pattern::reach)
        ).apply(i, Pattern::new));

        Stream<BlockPos> centres(RandomSource r, BlockPos pos, IntBinaryOperator height) {
            double angle = r.nextDouble() * 2 * Math.PI;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            double length = reach * (0.65 + 0.35 * r.nextDouble());
            double bend = (r.nextDouble() - 0.5) * reach * 0.8;
            Stream.Builder<BlockPos> out = Stream.builder();
            for (int i = 0; i < clumps; i++) {
                double t = 2 * (i + r.nextDouble()) / clumps - 1;
                double along = t * length, across = bend * t * t + (r.nextDouble() - 0.5) * 2.5;
                int x = pos.getX() + (int) Math.round(dx * along - dz * across);
                int z = pos.getZ() + (int) Math.round(dz * along + dx * across);
                int y = height.applyAsInt(x, z);
                // Keep a drift on its bank. Never carry it down a ravine or up into a neighbouring tree.
                if (Math.abs(y - pos.getY()) <= 4) out.add(new BlockPos(x, y, z));
            }
            return out.build();
        }
    }

    @Override
    public Stream<BlockPos> getPositions(PlacementContext ctx, RandomSource random, BlockPos pos) {
        return pattern.centres(random, pos, (x, z) -> ctx.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.DRIFT.get(); }
}
