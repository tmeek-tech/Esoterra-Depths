package com.explorationremix.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.List;

/**
 * A growth of crystals over the rock round its origin (0.46.3, the Painted Caves' selenite): the biggest at its heart,
 * smaller ones and gaps toward its rim. {@code sizes} lists the crystals from the biggest down. It grows only on
 * {@code on}, which for the selenite are the palest layers of the painted rock, so a growth follows the layers' folds
 * along a wall as a mineral seam does, and it goes on under water, lighting the pool.
 *
 * <p>The patch is a flat ellipsoid of its own size each time. Everything it picks hangs on its origin's random alone.
 */
public final class CrystalPatchFeature extends Feature<CrystalPatchFeature.Config> {
    public record Config(List<Block> sizes, HolderSet<Block> on, IntProvider radius, float chance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.BLOCK.byNameCodec().listOf().fieldOf("sizes").forGetter(Config::sizes),
                RegistryCodecs.homogeneousList(Registries.BLOCK).fieldOf("on").forGetter(Config::on),
                IntProvider.codec(1, 12).fieldOf("radius").forGetter(Config::radius),
                Codec.floatRange(0, 1).optionalFieldOf("chance", 0.8F).forGetter(Config::chance)
        ).apply(i, Config::new));
    }

    /** A growth is this much lower than it is wide. */
    private static final double FLAT = 0.7;

    public CrystalPatchFeature(Codec<Config> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config c = ctx.config();
        WorldGenLevel level = ctx.level();
        RandomSource random = ctx.random();
        BlockPos origin = ctx.origin();
        int r = c.radius().sample(random), ry = Math.max(1, (int) Math.round(r * FLAT));
        double wide = (r + 0.5) * (r + 0.5), high = (ry + 0.5) * (ry + 0.5);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), rock = new BlockPos.MutableBlockPos();
        Direction[] sides = Direction.values();
        boolean any = false;
        for (int dx = -r; dx <= r; dx++) for (int dy = -ry; dy <= ry; dy++) for (int dz = -r; dz <= r; dz++) {
            double q = (dx * dx + dz * dz) / wide + dy * dy / high;
            if (q > 1 || random.nextFloat() >= c.chance() * (1 - 0.75 * q)) continue;
            pos.setWithOffset(origin, dx, dy, dz);
            BlockState here = level.getBlockState(pos);
            boolean water = here.is(Blocks.WATER) && here.getFluidState().isSource();
            if (!here.isAir() && !water) continue;
            // the first side it can grow from, tried from a random one on
            int first = random.nextInt(6);
            Direction from = null;
            for (int k = 0; k < 6 && from == null; k++) {
                Direction d = sides[(first + k) % 6];
                BlockState s = level.getBlockState(rock.setWithOffset(pos, d));
                if (s.is(c.on()) && s.isFaceSturdy(level, rock, d.getOpposite())) from = d;
            }
            if (from == null) continue;
            BlockState crystal = c.sizes().get(size(q, random.nextDouble(), c.sizes().size())).defaultBlockState();
            if (crystal.hasProperty(BlockStateProperties.FACING)) crystal = crystal.setValue(BlockStateProperties.FACING, from.getOpposite());
            if (crystal.hasProperty(BlockStateProperties.WATERLOGGED)) crystal = crystal.setValue(BlockStateProperties.WATERLOGGED, water);
            else if (water) continue;
            level.setBlock(pos, crystal, 2);
            any = true;
        }
        return any;
    }

    /** Which of {@code sizes} crystals, 0 the biggest, stands at a share {@code q} of the way out (squared). */
    static int size(double q, double roll, int sizes) {
        return Math.max(0, Math.min(sizes - 1, (int) ((Math.sqrt(q) * 1.1 + (roll - 0.5) * 0.7) * sizes)));
    }
}
