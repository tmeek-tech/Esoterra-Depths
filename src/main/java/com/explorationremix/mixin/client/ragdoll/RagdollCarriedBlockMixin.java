package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CarriedBlockLayer;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A fallen enderman has dropped its block (the game drops it as an item): not drawn floating where its hands were (client.ragdoll). */
@Mixin(CarriedBlockLayer.class)
public abstract class RagdollCarriedBlockMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/monster/EnderMan;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void er$ragdollDropped(PoseStack poseStack, MultiBufferSource buffers, int light, EnderMan entity, float a, float b, float c, float d, float e,
                                   float f, CallbackInfo ci) {
        if (Ragdolls.isCorpse(entity)) ci.cancel();
    }
}
