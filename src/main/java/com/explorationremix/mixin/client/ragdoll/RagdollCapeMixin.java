package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A dying player's cape is not drawn (2026-12-03): it hangs from where they stood, not from their falling body's back. */
@Mixin(CapeLayer.class)
public abstract class RagdollCapeMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void er$ragdollNoCape(PoseStack poseStack, MultiBufferSource buffers, int light, AbstractClientPlayer entity, float a, float b, float c,
                                  float d, float e, float f, CallbackInfo ci) {
        if (Ragdolls.isCorpse(entity)) ci.cancel();
    }
}
