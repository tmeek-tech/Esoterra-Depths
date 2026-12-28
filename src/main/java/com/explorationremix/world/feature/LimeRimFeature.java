package com.explorationremix.world.feature;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The pale line that a lake leaves on its rock (0.46.3, the Glowworm Caverns): lime settles where still water touches
 * the shore, so for stretches a noise picks, the rock at the water's level is calcite, one block high, along the walls
 * and round the feet of the stones in the lake. It draws the water's edge in the dark. Once a chunk, from the chunk's
 * own water.
 */
public final class LimeRimFeature extends Feature<NoneFeatureConfiguration> {
    /** How far over the caverns' floor their lakes lie, at most. */
    private static final int HEIGHT = 48;

    private record Noise(long seed, Perlin stretch) {}

    private volatile Noise noise;

    public LimeRimFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    private Perlin stretch(long seed) {
        Noise n = noise;
        if (n == null || n.seed != seed) noise = n = new Noise(seed, new Perlin(Hashing.mix(seed ^ 0x4C696D65L, 1, 0, 0)));
        return n.stretch;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (DeepWorld.landCaves() == null) return false;
        WorldGenLevel level = ctx.level();
        long seed = level.getSeed();
        Perlin stretch = stretch(seed);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean[] any = {false};
        StillWater.surfaces(level, new ChunkPos(ctx.origin()), DeepWorld.packFloor(), DeepWorld.packFloor() + HEIGHT, (x, y, z) -> {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int rx = x + d.getStepX(), rz = z + d.getStepZ();
                // stretches some twenty blocks long, their ends frayed
                double limed = stretch.noise3(rx / 24.0, y / 24.0, rz / 24.0) * 5 + 0.35;
                if (Hashing.unit(Hashing.mix(seed ^ 0x52696DL, rx, y, rz), 1) >= limed) continue;
                BlockState rock = level.getBlockState(pos.set(rx, y, rz));
                if (!rock.is(BlockTags.BASE_STONE_OVERWORLD) && !rock.is(Blocks.SMOOTH_BASALT)
                        || !level.getBiome(pos).is(DeepBiomes.GLOWWORM_CAVERNS)) continue;
                level.setBlock(pos, Blocks.CALCITE.defaultBlockState(), 2);
                any[0] = true;
            }
        });
        return any[0];
    }
}
