package com.explorationremix.world.surface.tree;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * {@code esoterra_depths:moss_cover} (0.43.3, the cypress swamps): moss grown over a tree's wood, Immersive Weathering's
 * as the trees' files name it, or any other block that clings to faces as glow lichen does. It grows in patches that
 * follow the trunk round: thick on the foot and the roots, thinning up the trunk ({@code foot} and {@code top}, the
 * shares of the wood it hides there), thicker again on the tree's damp side, and lying along its limbs ({@code limbs}, the
 * share of their upper sides). Only open air takes it, so it grows last, after anything that hangs from the tree.
 */
public final class MossCoverDecorator extends TreeDecorator {
    public static final Codec<MossCoverDecorator> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("block").forGetter(d -> d.block),
            Codec.floatRange(0, 1).optionalFieldOf("chance", 1F).forGetter(d -> d.chance),
            Codec.floatRange(0, 1).fieldOf("foot").forGetter(d -> d.foot),
            Codec.floatRange(0, 1).fieldOf("top").forGetter(d -> d.top),
            Codec.floatRange(0, 1).fieldOf("limbs").forGetter(d -> d.limbs)
    ).apply(i, MossCoverDecorator::new));

    /** The patches' own field, read from another corner of it for every tree. */
    private static final Perlin PATCHES = new Perlin(0x4D05_5C0L);
    private static final double PATCH = 2.6;

    private final BlockStateProvider block;
    private final float chance, foot, top, limbs;

    public MossCoverDecorator(BlockStateProvider block, float chance, float foot, float top, float limbs) {
        this.block = block;
        this.chance = chance;
        this.foot = foot;
        this.top = top;
        this.limbs = limbs;
    }

    @Override
    protected TreeDecoratorType<?> type() { return ERWorldgen.MOSS_COVER_DECORATOR.get(); }

    @Override
    public void place(Context ctx) {
        RandomSource r = ctx.random();
        if (ctx.logs().isEmpty() || r.nextFloat() >= chance) return;
        Set<BlockPos> wood = new LinkedHashSet<>(ctx.logs());
        wood.addAll(ctx.roots());
        // Both lists come sorted by height.
        int low = ctx.logs().get(0).getY(), high = ctx.logs().get(ctx.logs().size() - 1).getY();
        double damp = r.nextDouble() * Math.PI * 2;
        double ox = r.nextDouble() * 256, oy = r.nextDouble() * 256, oz = r.nextDouble() * 256;
        Map<BlockPos, EnumSet<Direction>> faces = new LinkedHashMap<>();
        for (BlockPos log : wood) {
            double up = Math.max(0, Math.min(1, (log.getY() - low) / (double) Math.max(1, high - low)));
            for (Direction d : Direction.values()) {
                BlockPos at = log.relative(d);
                if (wood.contains(at)) continue;
                double share = share(d, up, damp);
                double patch = PATCHES.noise3((at.getX() & 255) / PATCH + ox, at.getY() / PATCH + oy, (at.getZ() & 255) / PATCH + oz);
                if (patch * 1.7 + 0.3 * (r.nextDouble() - 0.5) > 1 - 2 * share)
                    faces.computeIfAbsent(at, k -> EnumSet.noneOf(Direction.class)).add(d.getOpposite());
            }
        }
        faces.forEach((at, sides) -> {
            if (!ctx.isAir(at)) return;
            BlockState s = block.getState(r, at);
            boolean any = false;
            for (Direction side : sides) {
                if (!s.hasProperty(MultifaceBlock.getFaceProperty(side))) continue;
                s = s.setValue(MultifaceBlock.getFaceProperty(side), true);
                any = true;
            }
            if (any) ctx.setBlock(at, s);
        });
    }

    /** The share of the wood hidden on side {@code d}, {@code up} of the way from the foot (0) to the top (1). */
    double share(Direction d, double up, double damp) {
        double side = foot + (top - foot) * Math.sqrt(up);
        if (d == Direction.UP) return foot + (limbs - foot) * Math.min(1, up * 5);
        if (d == Direction.DOWN) return side * 0.4;
        double facing = Math.cos(Math.atan2(d.getStepZ(), d.getStepX()) - damp);
        return side * (1 + 0.45 * facing);
    }
}
