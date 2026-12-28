package com.explorationremix.world.feature;

import com.explorationremix.block.GlowwormsBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.terrain.GlowwormSky;
import com.explorationremix.world.terrain.Hashing;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The glowworms under the ceilings of the Glowworm Caverns (0.46.3), as thick as {@link GlowwormSky} has them. Once a
 * chunk, over its own columns: every open run of air at least {@value #DROP} blocks high under firm rock is looked at,
 * so they keep to the halls and leave the cracks and crawlways dark; over still water, where the silk hangs in quiet
 * damp air and the lights are seen from far off, they lie thicker than over the dry floors. What each block carries hangs
 * on the block's place alone, so nothing shows where one chunk ends and the next begins.
 */
public final class GlowwormsFeature extends Feature<NoneFeatureConfiguration> {
    /** The least open air under a ceiling that carries them. */
    private static final int DROP = 5;
    /** How far over the caverns' floor to look for ceilings: past the highest their contact with the rock above goes. */
    private static final int HEIGHT = 56;

    /** How much of the sky's share they take over water, and over dry floors. */
    private static final double WET = 1.2, DRY = 0.75;

    private record Sky(long seed, GlowwormSky sky) {}

    private volatile Sky sky;

    public GlowwormsFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    private GlowwormSky sky(long seed) {
        Sky s = sky;
        if (s == null || s.seed != seed) sky = s = new Sky(seed, new GlowwormSky(seed));
        return s.sky;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (DeepWorld.landCaves() == null) return false;
        WorldGenLevel level = ctx.level();
        long seed = level.getSeed();
        GlowwormSky sky = sky(seed);
        ChunkPos cp = new ChunkPos(ctx.origin());
        int bottom = DeepWorld.packFloor(), top = bottom + HEIGHT;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState worms = ERBlocks.GLOWWORMS.get().defaultBlockState();
        boolean any = false;
        for (int x = cp.getMinBlockX(); x <= cp.getMaxBlockX(); x++)
            for (int z = cp.getMinBlockZ(); z <= cp.getMaxBlockZ(); z++) {
                int open = 0;
                boolean water = false;
                for (int y = bottom; y <= top; y++) {
                    BlockState s = level.getBlockState(pos.set(x, y, z));
                    if (s.isAir()) {
                        open++;
                        continue;
                    }
                    if (open >= DROP && s.isFaceSturdy(level, pos, Direction.DOWN)) {
                        double share = sky.at(x, y, z) * (water ? WET : DRY);
                        long roll = Hashing.mix(seed ^ 0x576F726D73L, x, y, z);
                        if (Hashing.unit(roll, 1) < share && level.getBiome(pos.set(x, y - 1, z)).is(DeepBiomes.GLOWWORM_CAVERNS)) {
                            level.setBlock(pos, worms.setValue(GlowwormsBlock.WORMS, handfuls(share, Hashing.unit(roll, 2))), 2);
                            any = true;
                        }
                    }
                    open = 0;
                    water = s.getFluidState().is(FluidTags.WATER);
                }
            }
        return any;
    }

    /** One handful to a block where they are thin, two and three where they crowd. */
    static int handfuls(double share, double roll) {
        double three = Math.max(0, share - 0.12) * 0.8, two = 0.12 + share * 0.6;
        return roll < three ? 3 : roll < three + two ? 2 : 1;
    }
}
