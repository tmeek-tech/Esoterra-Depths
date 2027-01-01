package com.explorationremix.mixin;

import com.explorationremix.world.feature.SculkPlanting;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 0.51.1: the Deep Dark's plants, once all else in a chunk stands ({@link SculkPlanting}). Spires lays a city's part of a
 * chunk at this same place; the higher number puts this after it.
 */
@Mixin(value = ChunkGenerator.class, priority = 1500)
public abstract class SculkPlantingMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void er$sculkPlants(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        SculkPlanting.afterFeatures(level, chunk);
    }
}
