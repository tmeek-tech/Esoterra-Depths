package com.explorationremix.mixin.accessor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import javax.annotation.Nullable;
import java.util.function.Function;

/** The surface rule context keeps the block position and the column scan state package-private. */
@Mixin(SurfaceRules.Context.class)
public interface SurfaceContextAccessor {
    @Accessor("blockX") int er$blockX();
    @Accessor("blockY") int er$blockY();
    @Accessor("blockZ") int er$blockZ();
    /** Solid blocks from the top of this run of rock down to this block, counting this one (1 = exposed above). */
    @Accessor("stoneDepthAbove") int er$stoneDepthAbove();
    /** Solid blocks from this block down to the bottom of the run, counting this one (1 = exposed below). */
    @Accessor("stoneDepthBelow") int er$stoneDepthBelow();
    /** The Y just above the fluid resting on this run of rock, or Integer.MIN_VALUE when air rests on it. */
    @Accessor("waterHeight") int er$waterHeight();
    @Accessor("chunk") ChunkAccess er$chunk();

    // For world.gen.FarGround, which asks the rules for the land's top block without making a chunk (0.49.6). The two
    // conditions are the ones that would look at the chunk; the rules read them when they are applied to the context.
    @Invoker("<init>")
    static SurfaceRules.Context er$create(SurfaceSystem system, RandomState random, @Nullable ChunkAccess chunk, @Nullable NoiseChunk noise,
                                          Function<BlockPos, Holder<Biome>> biomes, @Nullable Registry<Biome> registry, WorldGenerationContext world) {
        throw new AssertionError();
    }
    @Mutable @Accessor("steep") void er$steep(SurfaceRules.Condition steep);
    @Mutable @Accessor("abovePreliminarySurface") void er$abovePreliminarySurface(SurfaceRules.Condition above);
    @Invoker("getMinSurfaceLevel") int er$minSurfaceLevel();
    @Invoker("updateXZ") void er$updateXZ(int x, int z);
    @Invoker("updateY") void er$updateY(int stoneDepthAbove, int stoneDepthBelow, int waterHeight, int x, int y, int z);
}
