package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.HalfMade;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Round all land a player has been to the game saves a ring of chunks it only made the bare ground of. Distant Horizons
 * (3.3.0 to 3.5.0) takes every saved chunk with blocks in it for a finished one, so its far land had a bare band there, a
 * chunk wide, with no trees, plants, slabs or cliffs. Here it makes such a chunk itself, as if it were not saved
 * ({@link HalfMade}, 0.49.8), unless it is set to make none and only show what is saved. Optional: applied only when
 * Distant Horizons is installed (CompatMixinPlugin), and without it the band stays.
 */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.worldGeneration.chunkFileHandling.ChunkCompoundTagParser_forge",
        "com.seibel.distanthorizons.common.wrappers.worldGeneration.chunkFileHandling.ChunkCompoundTagParser"}, remap = false)
public abstract class DhHalfMadeMixin {
    @Inject(method = "createFromTag", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void er$finishedOnly(WorldGenLevel level, IDhServerLevel far, ChunkPos pos, CompoundTag saved, CallbackInfoReturnable<?> cir) {
        if (HalfMade.is(saved) && Config.Common.WorldGenerator.chunkGeneratorMode.get() != EDhApiDistantGeneratorMode.PRE_EXISTING_ONLY) cir.setReturnValue(null);
    }
}
