package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.SlabScan;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.BiConsumer;

/**
 * Terrain Slabs finds the steps of a new chunk's floors and ceilings with a handful of questions a column instead of one for
 * every block down to the deep world's floor ({@link SlabScan}, 0.49.6), and lays the same slabs. Optional: applied only
 * with the version of Terrain Slabs this was read from (CompatMixinPlugin).
 */
@Pseudo
@Mixin(targets = "net.countered.terrainslabs.generation.SlabFeature", remap = false)
public abstract class SlabScanMixin {
    @Redirect(method = "generateSlabs", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/countered/terrainslabs/generation/FeatureUtil;forEachChunkBlock(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/Heightmap$Types;ILjava/util/function/BiConsumer;)V"),
            remap = false, require = 0)
    private void er$onlySteps(LevelAccessor level, ChunkAccess chunk, Heightmap.Types ground, int around, BiConsumer<BlockPos, Integer> ask) {
        SlabScan.run(level, chunk, ground, around, ask);
    }
}
