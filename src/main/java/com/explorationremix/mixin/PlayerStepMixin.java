package com.explorationremix.mixin;

import com.explorationremix.world.gen.HighFlight;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** A player's step and tick, and their being sent somewhere, as the server works through them: see {@link HighFlight} (0.50.5). */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerStepMixin {
    @Shadow public ServerPlayer player;

    @Unique private boolean er$sent;

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
    private void er$stepBegins(ServerboundMovePlayerPacket packet, CallbackInfo ci) { HighFlight.begin(player); }

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void er$stepEnds(ServerboundMovePlayerPacket packet, CallbackInfo ci) { HighFlight.end(); }

    /** The player's game has gone where it was sent: they are set down there once more. */
    @Inject(method = "handleAcceptTeleportPacket", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
    private void er$arrivalBegins(ServerboundAcceptTeleportationPacket packet, CallbackInfo ci) { HighFlight.begin(player); }

    @Inject(method = "handleAcceptTeleportPacket", at = @At("RETURN"))
    private void er$arrivalEnds(ServerboundAcceptTeleportationPacket packet, CallbackInfo ci) { HighFlight.end(); }

    /** Sent somewhere, by a step the server takes back or by anybody else. */
    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"))
    private void er$sendingBegins(double x, double y, double z, float yaw, float pitch, Set<RelativeMovement> relative, CallbackInfo ci) {
        er$sent = !HighFlight.passing();
        if (er$sent) HighFlight.begin(player);
    }

    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("RETURN"))
    private void er$sendingEnds(double x, double y, double z, float yaw, float pitch, Set<RelativeMovement> relative, CallbackInfo ci) {
        if (er$sent) HighFlight.end();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void er$tickBegins(CallbackInfo ci) {
        HighFlight.watch(player);
        HighFlight.begin(player);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void er$tickEnds(CallbackInfo ci) { HighFlight.end(); }
}
