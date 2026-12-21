package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.Locale;

/** Groups of neighbouring columns grow from the actual slope. A family shares an axis of jointing
 * and a broken upper surface. The tall stacks narrow in ledges, with green in the sheltered clefts. */
public final class MountainRockFeature extends Feature<MountainRockFeature.Config> {
    public enum Kind implements StringRepresentable {
        BASALT(Blocks.BASALT, 7, 16), FOREST(Blocks.STONE, 14, 25), TOR(Blocks.GRANITE, 4, 9),
        CRAG(Blocks.DEEPSLATE, 5, 11), RIDGE(Blocks.ANDESITE, 3, 7), LICHEN(Blocks.ANDESITE, 1, 3);

        final Block stone;
        final int min, max;

        Kind(Block stone, int min, int max) {
            this.stone = stone;
            this.min = min;
            this.max = max;
        }

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        boolean supports(BlockState ground) {
            // The flow is already in place by this step. Its rocks are outside the
            // overworld base-stone tag. Vents and other structures stay clear.
            return LandBlocks.earth(ground) || this == BASALT && (ground.is(Blocks.BASALT)
                    || ground.is(Blocks.SMOOTH_BASALT) || ground.is(Blocks.BLACKSTONE));
        }
    }

    public record Config(Kind kind) implements FeatureConfiguration {
        static final Codec<Config> CODEC = StringRepresentable.fromEnum(Kind::values)
                .fieldOf("kind").xmap(Config::new, Config::kind).codec();
    }

    public MountainRockFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Kind kind = ctx.config().kind();
        BlockPos o = LandBlocks.ground(level, ctx.origin().getX(), ctx.origin().getZ());
        if (!kind.supports(level.getBlockState(o)) || o.getY() + kind.max + 2 >= level.getMaxBuildHeight()) return false;
        boolean basalt = kind == Kind.BASALT, forest = kind == Kind.FOREST, lichen = kind == Kind.LICHEN;
        boolean tor = kind == Kind.TOR, ridge = kind == Kind.RIDGE, crag = kind == Kind.CRAG;
        int height = kind.min + r.nextInt(1 + kind.max - kind.min);
        int count = basalt ? 17 + r.nextInt(14) : lichen ? 1 : forest ? 3 + r.nextInt(3) : 4 + r.nextInt(4);
        double angle = 3 * LandBlocks.noise(level.getSeed(), 19).noise2(o.getX() / 78.0, o.getZ() / 78.0);
        double cos = Math.cos(angle), sin = Math.sin(angle);
        boolean placed = false;
        for (int k = 0; k < count; k++) {
            double u = k == 0 ? 0 : (r.nextDouble() - 0.5) * (forest ? 10 : 15);
            double v = k == 0 ? 0 : (r.nextDouble() - 0.5) * (basalt ? 9 : 5);
            int cx = (int) Math.round(u * cos - v * sin), cz = (int) Math.round(v * cos + u * sin);
            int h = k == 0 ? height : Math.max(2, (int) (height * (0.6 + 0.44 * r.nextDouble() - 0.05 * Math.abs(u))));
            double radius = basalt ? 0.78 + r.nextDouble() * 0.98 : lichen ? 1 + r.nextDouble() * 1.65
                    : forest ? 2.2 + r.nextDouble() * 1.9 : 1.6 + r.nextDouble() * 2.1;
            if (crag) radius += 1.05;
            int extent = (int) Math.ceil(radius);
            double phase = r.nextDouble() * 6.28;
            for (int i = -extent; i <= extent; i++) for (int j = -extent; j <= extent; j++) {
                double d = basalt ? Math.max(Math.abs(i), Math.abs(j)) + 0.38 * Math.min(Math.abs(i), Math.abs(j))
                        : Math.hypot(i, j * (ridge ? 1.6 : 1.0)) + 0.32 * Math.sin(3 * Math.atan2(i, j) + phase);
                if (d > radius) continue;
                BlockPos p = LandBlocks.ground(level, o.getX() + cx + i, o.getZ() + cz + j);
                BlockState ground = level.getBlockState(p);
                if (!kind.supports(ground) || p.getY() < o.getY() - 5 || p.getY() > o.getY() + h) continue;
                int tiers = (int) Math.floor(3.0 * Math.max(0.0, d / radius - 0.36));
                int cap = o.getY() + h - (basalt ? 0 : tiers * Math.max(1, h / 4));
                if (crag) {
                    // Broken fins with a common dip, long on one side and freshly split on
                    // the other. Keep the broad, flat-topped joints for the basalt fields.
                    double along = (i * cos + j * sin) / radius;
                    double across = (j * cos - i * sin) / radius;
                    double loss = Math.hypot(0.74 * along, 1.18 * across) + 0.32 * along;
                    cap = o.getY() + Math.max(1, h - (int) (h * Math.max(0, loss - 0.18)));
                }
                if (!basalt && d > radius * 0.55 && r.nextInt(4) == 0) cap--;
                if (cap <= p.getY() || cap > level.getMaxBuildHeight() - 2) continue;
                BlockPos last = p;
                for (int y = p.getY(); y <= cap; y++) {
                    BlockPos q = p.atY(y);
                    if (y > p.getY() && !LandBlocks.open(level.getBlockState(q))) break;
                    Block b = kind.stone;
                    if (basalt && y < o.getY() + 2 && d > radius * 0.6) b = Blocks.BLACKSTONE;
                    if (forest && (y - o.getY() + 27) % 7 < 2) b = Blocks.ANDESITE;
                    if (crag && d > radius * 0.78 && y <= o.getY() + 2) b = Blocks.COBBLED_DEEPSLATE;
                    if (lichen && r.nextFloat() < 0.52) b = Blocks.MOSSY_COBBLESTONE;
                    if (tor && y == cap && r.nextInt(6) == 0) b = Blocks.MOSSY_COBBLESTONE;
                    level.setBlock(q, b.defaultBlockState(), Block.UPDATE_CLIENTS);
                    last = q;
                    placed = true;
                }
                LandBlocks.checkPlants(level, last);
                if (!level.isEmptyBlock(last.above()) || last.getY() != cap) continue;
                if ((forest || lichen) && r.nextFloat() < (forest ? 0.45F : 0.63F)) {
                    level.setBlock(last, Blocks.MOSS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(last.above(), (forest && r.nextInt(3) == 0 ? Blocks.FERN : Blocks.MOSS_CARPET).defaultBlockState(), 2);
                } else if (basalt && h < 6 && r.nextInt(13) == 0) {
                    level.setBlock(last, ERBlocks.STEAM_VENT.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        return placed;
    }
}
