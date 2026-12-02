package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Explosions throw the bodies near them; a critical hit throws the body it killed harder (client.ragdoll). */
@Mixin(ClientPacketListener.class)
public abstract class RagdollPacketMixin {
    @Inject(method = "handleExplosion", at = @At("TAIL"))
    private void er$ragdollBlast(ClientboundExplodePacket p, CallbackInfo ci) {
        Ragdolls.explosion(p.getX(), p.getY(), p.getZ(), p.getPower());
    }

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void er$ragdollCrit(ClientboundAnimatePacket p, CallbackInfo ci) {
        if (p.getAction() == ClientboundAnimatePacket.CRITICAL_HIT) Ragdolls.crit(p.getId());
    }
}
