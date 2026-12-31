package com.explorationremix.mixin;

import com.explorationremix.world.gen.HighFlight;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player's tick among the world's entities, as {@link PlayerStepMixin}'s (0.50.5). */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void er$tickBegins(CallbackInfo ci) { HighFlight.begin((ServerPlayer) (Object) this); }

    @Inject(method = "tick", at = @At("RETURN"))
    private void er$tickEnds(CallbackInfo ci) { HighFlight.end(); }
}
