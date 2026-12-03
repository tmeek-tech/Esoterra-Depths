package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Elytra on a body (2026-12-03: a dead player's, a zombie's or a skeleton's): the wings are drawn from the body's root,
 * not through a part, so they are carried as its torso has moved from where it stood, folded on its back as it lies.
 */
@Mixin(ElytraLayer.class)
public abstract class RagdollElytraMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void er$ragdollBack(PoseStack poseStack, MultiBufferSource buffers, int light, LivingEntity entity, float a, float b, float c, float d,
                                float e, float f, CallbackInfo ci) {
        Ragdolls.ride(entity, ((RenderLayer<?, ?>) (Object) this).getParentModel(), "body", poseStack);
    }
}
