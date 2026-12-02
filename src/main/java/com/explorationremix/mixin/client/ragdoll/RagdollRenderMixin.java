package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A monster's draw (client.ragdoll, 0.32.x): its pose kept while it lives, its body posed from its pieces once it has
 * fallen (no death tilt, no name, red only for the killing blow's moment).
 */
@Mixin(LivingEntityRenderer.class)
public abstract class RagdollRenderMixin {
    @Shadow protected EntityModel<?> model;

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void er$ragdollBegin(LivingEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light,
                                 CallbackInfo ci) {
        Ragdolls.begin(model, entity, poseStack, partialTicks);
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"))
    private void er$ragdollEnd(LivingEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light,
                               CallbackInfo ci) {
        Ragdolls.end();
    }

    @Redirect(method = "setupRotations", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;deathTime:I", opcode = Opcodes.GETFIELD))
    private int er$ragdollNoTilt(LivingEntity entity) {
        return Ragdolls.deathTime(entity);
    }

    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void er$ragdollNoName(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Ragdolls.isCorpse(entity)) cir.setReturnValue(false);
    }

    @Inject(method = "getOverlayCoords", at = @At("HEAD"), cancellable = true)
    private static void er$ragdollTint(LivingEntity entity, float white, CallbackInfoReturnable<Integer> cir) {
        int o = Ragdolls.overlay(entity, white);
        if (o != -1) cir.setReturnValue(o);
    }
}
