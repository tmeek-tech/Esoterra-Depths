package com.explorationremix.mixin;

import com.explorationremix.world.gen.HighFlight;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No chunks are begun for a player who has outrun them ({@link HighFlight}, 0.50.5): they are left out as the game leaves
 * out spectators when those are not to have land made.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Shadow @Final ServerLevel level;

    @Inject(method = "skipPlayer", at = @At("RETURN"), cancellable = true)
    private void er$outrun(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && ((HighFlight.Chunks) level.getChunkSource()).er$flight().alone(player)) cir.setReturnValue(true);
    }
}
