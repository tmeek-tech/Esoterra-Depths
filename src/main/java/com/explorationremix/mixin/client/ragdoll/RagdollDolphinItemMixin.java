package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.DolphinCarryingItemLayer;
import net.minecraft.world.entity.animal.Dolphin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A dolphin's carried item is not drawn hanging where it lived over its fallen body: it has dropped (client.ragdoll). */
@Mixin(DolphinCarryingItemLayer.class)
public abstract class RagdollDolphinItemMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/animal/Dolphin;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void er$ragdollDropped(PoseStack poseStack, MultiBufferSource buffers, int light, Dolphin entity, float a, float b, float c, float d,
                                   float e, float f, CallbackInfo ci) {
        if (Ragdolls.isCorpse(entity)) ci.cancel();
    }
}
