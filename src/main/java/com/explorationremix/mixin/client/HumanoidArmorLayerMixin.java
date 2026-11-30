package com.explorationremix.mixin.client;

import com.explorationremix.client.plating.PlatingLook;
import com.explorationremix.client.rune.aura.ArmorAura;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A piece of worn armor being drawn (0.24.7): which wearer and slot it is, then the model and texture it is drawn with
 * (Forge's renderModel, before a dyed piece's overlay, its trim or its glint), so that its rune look can be laid over it
 * (see ArmorAura); and once it is drawn, its plating (0.29.0, PlatingLook).
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    @Inject(method = "renderArmorPiece", at = @At("HEAD"))
    private void explorationremix$pieceBegins(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light,
                                              HumanoidModel<?> model, CallbackInfo ci) {
        ArmorAura.beginPiece(buffers, entity, slot);
    }

    @Inject(method = "renderArmorPiece", at = @At("RETURN"))
    private void explorationremix$pieceDrawn(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light,
                                             HumanoidModel<?> model, CallbackInfo ci) {
        PlatingLook.draw(pose, buffers, entity, slot, light, model);
    }

    // Forge's own overload (not in the game's mappings): the model and the texture the piece is drawn with
    @Inject(method = "renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/ArmorItem;Lnet/minecraft/client/model/Model;ZFFFLnet/minecraft/resources/ResourceLocation;)V",
            at = @At("HEAD"), remap = false, require = 0)
    private void explorationremix$pieceModel(PoseStack pose, MultiBufferSource buffers, int light, ArmorItem item, Model model, boolean inner, float r,
                                             float g, float b, ResourceLocation texture, CallbackInfo ci) {
        ArmorAura.model(pose, model, texture);
    }
}
