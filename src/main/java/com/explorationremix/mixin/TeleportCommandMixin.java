package com.explorationremix.mixin;

import com.explorationremix.world.gen.HighFlight;
import net.minecraft.server.commands.TeleportCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** A player taken high over new land by command: the server does not wait for the land under them ({@link HighFlight}, 0.50.5). */
@Mixin(TeleportCommand.class)
public abstract class TeleportCommandMixin {
    @Redirect(method = "performTeleport", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z"))
    private static boolean er$begins(Entity entity, ServerLevel level, double x, double y, double z, Set<RelativeMovement> relative, float yaw, float pitch) {
        if (entity instanceof ServerPlayer player) HighFlight.begin(player);
        return entity.teleportTo(level, x, y, z, relative, yaw, pitch);
    }

    @Inject(method = "performTeleport", at = @At("RETURN"))
    private static void er$ends(CallbackInfo ci) { HighFlight.end(); }
}
