package com.explorationremix.mixin.compat;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The draw of a Citadel model's part (0.39.0): Alex's Mobs draws its creatures with Citadel's models, whose parts are
 * not vanilla's, so a ragdoll learns of their draw here (client.ragdoll.Ragdolls: a living mob's pose kept, a fallen
 * one's parts posed where its pieces lie). Citadel's own method, so its name is not the game's to rename. Optional:
 * applied only when Citadel is installed (CompatMixinPlugin), and skipped if the method changes.
 */
@Pseudo
@Mixin(targets = "com.github.alexthe666.citadel.client.model.AdvancedModelBox", remap = false)
public abstract class CitadelPartMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"), remap = false, require = 0)
    private void er$ragdollPart(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a,
                                CallbackInfo ci) {
        Ragdolls.citadelPart(this, poseStack);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("RETURN"), remap = false, require = 0)
    private void er$ragdollPartDone(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a,
                                    CallbackInfo ci) {
        Ragdolls.citadelPartDone(this);
    }
}
