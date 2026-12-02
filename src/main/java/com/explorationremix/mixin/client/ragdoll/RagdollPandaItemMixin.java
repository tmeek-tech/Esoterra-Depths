package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PandaHoldsItemLayer;
import net.minecraft.world.entity.animal.Panda;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A panda's held food is not drawn hanging where it lived over its fallen body: it has dropped (client.ragdoll). */
@Mixin(PandaHoldsItemLayer.class)
public abstract class RagdollPandaItemMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/animal/Panda;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void er$ragdollDropped(PoseStack poseStack, MultiBufferSource buffers, int light, Panda entity, float a, float b, float c, float d,
                                   float e, float f, CallbackInfo ci) {
        if (Ragdolls.isCorpse(entity)) ci.cancel();
    }
}
