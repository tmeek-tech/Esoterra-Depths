package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.SavedBiomes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Distant Horizons (3.3.3 to 3.5.0, for Minecraft before 1.20.6) reads the blocks of a saved chunk, but takes all of it for
 * plains. So land a player had been to had the green of plains in the distance, in its grass, leaves and water, next to
 * land it had made itself in the right one: a savanna, a swamp and a cherry grove alike. Now the biomes saved with the
 * chunk are read too ({@link SavedBiomes}, 0.49.9). Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it those colours stay wrong.
 */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.worldGeneration.chunkFileHandling.ChunkCompoundTagParser_forge",
        "com.seibel.distanthorizons.common.wrappers.worldGeneration.chunkFileHandling.ChunkCompoundTagParser"}, remap = false)
public abstract class DhSavedBiomesMixin {
    @Inject(method = "readAndPopulateSections", at = @At("RETURN"), remap = false, require = 0)
    private static void er$theirOwnBiomes(LevelAccessor level, ChunkPos pos, CompoundTag saved, LevelChunkSection[] sections, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) SavedBiomes.read(level, level.registryAccess().registryOrThrow(Registries.BIOME), saved, sections);
    }
}
