package com.explorationremix.mixin;

import com.explorationremix.world.nether.NetherGravel;
import com.explorationremix.world.structure.BuildingLand;
import com.explorationremix.world.surface.land.LoosePlants;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 0.34.6: once a chunk's features and structures are placed, the gravel they wrote in a Nether biome becomes nether
 * gravel, in this chunk and the eight beside it that its features may write to ({@link NetherGravel}).
 *
 * <p>0.46.1: and on the overworld's surface the plants that lost what they grew on are taken away ({@link LoosePlants}).
 *
 * <p>0.49.4: a chunk is told of the buildings whose slopes reach it, too ({@link BuildingLand}).
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void er$netherGravel(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        NetherGravel.afterFeatures(level, chunk, ((ChunkGenerator) (Object) this).getBiomeSource());
        LoosePlants.afterFeatures(level, chunk);
    }

    @Inject(method = "createReferences", at = @At("TAIL"))
    private void er$slopesNear(WorldGenLevel level, StructureManager structures, ChunkAccess chunk, CallbackInfo ci) {
        BuildingLand.reach(level, structures, chunk, (ChunkGenerator) (Object) this);
    }
}
