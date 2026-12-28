package com.explorationremix.world.feature;

import com.explorationremix.registry.ERTags;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.PaintedRock;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/**
 * The shores of the Painted Caves' pools (0.46.3): where a noise has it, sand lies along the water and the oases' plants
 * grow out of it, thick at the water's edge and gone three or four blocks from it, so that the green keeps to where the
 * water is and the rest of the caves stay bare rock and sand. Other shores are bare.
 *
 * <p>Once a chunk, from the chunk's own water out over the ground beside it. What stands on a block hangs on its place
 * and its distance from the water, so the shores run on across chunk edges.
 */
public final class OasisShoreFeature extends Feature<OasisShoreFeature.Config> {
    public record Config(BlockStateProvider plants, float thick) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockStateProvider.CODEC.fieldOf("plants").forGetter(Config::plants),
                Codec.floatRange(0, 1).optionalFieldOf("thick", 0.8F).forGetter(Config::thick)
        ).apply(i, Config::new));
    }

    /** How far from the water the sand and the plants reach. */
    private static final int REACH = 4;

    private record Noise(long seed, Perlin green) {}

    private volatile Noise noise;

    public OasisShoreFeature(Codec<Config> codec) { super(codec); }

    private Perlin green(long seed) {
        Noise n = noise;
        if (n == null || n.seed != seed) noise = n = new Noise(seed, new Perlin(Hashing.mix(seed ^ 0x53686F726573L, 1, 0, 0)));
        return n.green;
    }

    /** How green the shore is at a place: 0 for a bare one, 1 for the thickest. */
    static double green(Perlin noise, int x, int y, int z) {
        return Math.max(0, Math.min(1, 0.45 + 2.8 * noise.noise3(x / 24.0, y / 40.0, z / 24.0)));
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        PaintedRock paint = DeepWorld.painted();
        if (paint == null) return false;
        Config c = ctx.config();
        WorldGenLevel level = ctx.level();
        long seed = level.getSeed();
        Perlin green = green(seed);
        ChunkPos cp = new ChunkPos(ctx.origin());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), ground = new BlockPos.MutableBlockPos();
        boolean[] any = {false};
        StillWater.surfaces(level, cp, DeepWorld.packFloor(), level.getMaxBuildHeight() - 1, (wx, wy, wz) -> {
            if (green(green, wx, wy, wz) <= 0 || !shore(level, pos, wx, wy, wz)
                    || !level.getBiome(pos.set(wx, wy, wz)).is(DeepBiomes.PAINTED_CAVES)) return;
            for (int dx = -REACH; dx <= REACH; dx++) for (int dz = -REACH; dz <= REACH; dz++) {
                double far = Math.sqrt(dx * dx + dz * dz);
                if (far > REACH + 0.3) continue;
                int x = wx + dx, z = wz + dz;
                double here = green(green, x, wy, z) * (1 - (far - 1) / REACH);
                // the sand lies in one sheet with a ragged edge, not in single blocks
                double roll = Hashing.unit(Hashing.mix(seed ^ 0x5368L, x, wy, z), 1);
                if (here < 0.2 + 0.12 * roll) continue;
                // the bank at the water's level, or a step up from it
                for (int y = wy; y <= wy + 1; y++) {
                    if (!level.getBlockState(pos.set(x, y + 1, z)).isAir()) continue;
                    BlockState under = level.getBlockState(ground.set(x, y, z));
                    if (!under.is(ERTags.PAINTED_GROUND) || !under.isFaceSturdy(level, ground, Direction.UP)) break;
                    // never loose sand over a hole
                    if (level.getBlockState(pos.set(x, y - 1, z)).isFaceSturdy(level, pos, Direction.UP))
                        level.setBlock(ground, (paint.land(x, z) == Overhead.Paint.RED ? Blocks.RED_SAND : Blocks.SAND).defaultBlockState(), 2);
                    if (roll < (here - 0.15) * c.thick()) grow(level, c, pos.set(x, y + 1, z), seed);
                    any[0] = true;
                    break;
                }
            }
        });
        return any[0];
    }

    private static boolean shore(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        for (Direction d : Direction.Plane.HORIZONTAL)
            if (!level.getBlockState(pos.set(x + d.getStepX(), y, z + d.getStepZ())).getFluidState().isEmpty()) continue;
            else if (!level.getBlockState(pos).isAir()) return true;
        return false;
    }

    private static void grow(WorldGenLevel level, Config c, BlockPos pos, long seed) {
        BlockState plant = c.plants().getState(RandomSource.create(Hashing.mix(seed ^ 0x47726F77L, pos.getX(), pos.getY(), pos.getZ())), pos);
        if (!plant.canSurvive(level, pos)) return;
        if (plant.getBlock() instanceof DoublePlantBlock) {
            if (level.getBlockState(pos.above()).isAir()) DoublePlantBlock.placeAt(level, plant, pos, 2);
        } else level.setBlock(pos, plant, 2);
    }
}
