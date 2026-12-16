package com.github.alexthe666.citadel.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.world.entity.Entity;

/**
 * A stand-in for Citadel's model, for the tests only (Depths' ragdolls read Citadel's models by name; Citadel itself
 * is not on the tests' path). Just what the ragdolls read: its top parts.
 */
public abstract class AdvancedEntityModel<T extends Entity> extends EntityModel<T> {
    public abstract Iterable<Object> parts();

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
    }
}
