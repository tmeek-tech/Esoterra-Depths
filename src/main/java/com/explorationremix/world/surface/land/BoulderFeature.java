package com.explorationremix.world.surface.land;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/**
 * {@code esoterra_depths:boulder} (biome overhaul, Phase 2, 0.39.9): a lumpy boulder of a land's rock on the ground,
 * part buried ({@code sink}: the share of its height under the ground), {@code flatten} times as high as it is wide (a
 * low slab of pale stone breaking through the heath is a flat one sunk deep); moss lies on its top here and there.
 * Its rock replaces only air, plants and soil, so it never cuts into a tree or a ruin.
 */
public final class BoulderFeature extends Feature<BoulderFeature.Config> {
    public record Config(BlockStateProvider block, IntProvider radius, FloatProvider flatten, float sink, float moss,
                         BlockStateProvider mossBlock, java.util.Optional<net.minecraft.tags.TagKey<Block>> ground) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockStateProvider.CODEC.fieldOf("block").forGetter(Config::block),
                IntProvider.codec(1, 6).fieldOf("radius").forGetter(Config::radius),
                FloatProvider.codec(0.2F, 1.5F).fieldOf("flatten").forGetter(Config::flatten),
                Codec.floatRange(0, 0.9F).optionalFieldOf("sink", 0.35F).forGetter(Config::sink),
                Codec.floatRange(0, 1).optionalFieldOf("moss", 0.3F).forGetter(Config::moss),
                BlockStateProvider.CODEC.fieldOf("moss_block").forGetter(Config::mossBlock),
                // 0.42.0: more ground a boulder may lie on and in (the dry lands' sand, sandstone and terracotta)
                net.minecraft.tags.TagKey.codec(net.minecraft.core.registries.Registries.BLOCK).optionalFieldOf("ground").forGetter(Config::ground)
        ).apply(i, Config::new));

        /** Ground a boulder may rest on and sink into: soil and stone, and the land's own where it names more. */
        boolean holds(BlockState s) {
            return LandBlocks.soil(s) || s.is(BlockTags.BASE_STONE_OVERWORLD) || ground.isPresent() && s.is(ground.get());
        }
    }

    public BoulderFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        return lay(ctx.level(), ctx.random(), ctx.config(), ctx.origin());
    }

    /** Lays one boulder with its foot at {@code o}, if the ground there holds it. */
    static boolean lay(WorldGenLevel level, RandomSource r, Config c, BlockPos o) { return lay(level, r, c, o, false); }

    /**
     * Lays one boulder with its foot at {@code o}, if the ground there holds it. Where it is {@code bedded} (0.48.9) the ground's turf
     * runs up to its sides: only the columns of it that stand out of the ground are laid, so none is a patch of stone level with it,
     * and no two have the same outline.
     */
    static boolean lay(WorldGenLevel level, RandomSource r, Config c, BlockPos o, boolean bedded) {
        if (!c.holds(level.getBlockState(o.below()))) return false;
        double rad = c.radius().sample(r) + r.nextDouble() * 0.6;
        double rx = rad * (0.8 + 0.4 * r.nextDouble()), rz = rad * (0.8 + 0.4 * r.nextDouble()), ry = Math.max(0.8, rad * c.flatten().sample(r));
        double cy = o.getY() - 0.5 + ry * (1 - 2 * c.sink());
        int ex = (int) Math.ceil(rx) + 1, ez = (int) Math.ceil(rz) + 1, ey = (int) Math.ceil(ry) + 1;
        long lump = r.nextLong();
        // (a bedded one's middle lies anywhere in its block: small ones round the middle of one all came out as the same cross)
        double mx = bedded ? (lump >>> 8 & 1023) / 1023.0 - 0.5 : 0, mz = bedded ? (lump >>> 24 & 1023) / 1023.0 - 0.5 : 0;
        boolean any = false;
        for (int dx = -ex; dx <= ex; dx++) {
            for (int dz = -ez; dz <= ez; dz++) {
                int top = Integer.MIN_VALUE;
                boolean out = !bedded;
                for (int i = -ey; i <= ey; i++) {
                    int dy = bedded ? -i : i;
                    double fy = (o.getY() + dy) - cy;
                    double d = (dx - mx) * (dx - mx) / (rx * rx) + fy * fy / (ry * ry) + (dz - mz) * (dz - mz) / (rz * rz);
                    // a lumpy outside: each block of the rim kept or not by its own hash
                    long h = (lump ^ (dx * 73856093L) ^ ((dy + 64) * 19349663L) ^ (dz * 83492791L)) * 0x9E3779B97F4A7C15L;
                    double wobble = ((h >>> 40) & 1023) / 1023.0;
                    if (d > 1.0 - 0.22 * wobble) continue;
                    BlockPos p = o.offset(dx, dy, dz);
                    BlockState s = level.getBlockState(p);
                    out |= LandBlocks.open(s);
                    if (!out || !(LandBlocks.open(s) || c.holds(s))) continue;
                    level.setBlock(p, c.block().getState(r, p), Block.UPDATE_CLIENTS);
                    top = Math.max(top, p.getY());
                    any = true;
                }
                if (top == Integer.MIN_VALUE) continue;
                LandBlocks.checkPlants(level, new BlockPos(o.getX() + dx, top, o.getZ() + dz));
                if (r.nextFloat() < c.moss()) {
                    BlockPos up = new BlockPos(o.getX() + dx, top + 1, o.getZ() + dz);
                    if (level.getBlockState(up).isAir()) level.setBlock(up, c.mossBlock().getState(r, up), Block.UPDATE_CLIENTS);
                }
            }
        }
        return any;
    }
}
