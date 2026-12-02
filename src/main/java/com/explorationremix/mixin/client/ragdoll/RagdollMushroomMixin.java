package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.MushroomCowMushroomLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.animal.MushroomCow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A fallen mooshroom's two back mushrooms stay on its back as it rolls (client.ragdoll): the game places them by hand
 * where its back is when it stands, so they are moved with its body (the head's one already rides on its head).
 */
@Mixin(MushroomCowMushroomLayer.class)
public abstract class RagdollMushroomMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/animal/MushroomCow;FFFFFF)V",
            at = {@At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER),
                    @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 1, shift = At.Shift.AFTER)})
    private void er$ragdollBack(PoseStack poseStack, MultiBufferSource buffers, int light, MushroomCow entity, float a, float b, float c, float d,
                                float e, float f, CallbackInfo ci) {
        Ragdolls.ride(entity, ((RenderLayer<?, ?>) (Object) this).getParentModel(), "part0", poseStack);
    }
}
