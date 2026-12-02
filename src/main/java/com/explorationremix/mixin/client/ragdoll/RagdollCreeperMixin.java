package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.CreeperRenderer;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A creeper killed mid-swell lies at its own size, not stretched (client.ragdoll). */
@Mixin(CreeperRenderer.class)
public abstract class RagdollCreeperMixin {
    @Inject(method = "scale(Lnet/minecraft/world/entity/monster/Creeper;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("HEAD"), cancellable = true)
    private void er$ragdollUnswollen(Creeper creeper, PoseStack poseStack, float partialTicks, CallbackInfo ci) {
        if (Ragdolls.isCorpse(creeper)) ci.cancel();
    }
}
