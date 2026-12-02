package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.AgeableHierarchicalModel;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.CamelModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.model.RabbitModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Any mob model about to be drawn (client.ragdoll, 0.32.x): a living mob's pose is kept, a fallen one's parts are put
 * where its pieces lie (its own model, and its armour's and its layers' drawn over it). Llamas and rabbits draw their
 * parts themselves, and camels and sniffers draw their young themselves, so they are caught too.
 */
@Mixin({HierarchicalModel.class, ListModel.class, AgeableListModel.class, LlamaModel.class, RabbitModel.class, CamelModel.class,
        AgeableHierarchicalModel.class})
public abstract class RagdollModelMixin {
    @Inject(method = "renderToBuffer", at = @At("HEAD"))
    private void er$ragdollPose(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a, CallbackInfo ci) {
        Ragdolls.model((EntityModel<?>) (Object) this, poseStack);
    }
}
