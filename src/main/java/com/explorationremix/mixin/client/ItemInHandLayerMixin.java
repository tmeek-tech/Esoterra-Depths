package com.explorationremix.mixin.client;

import com.explorationremix.client.combat.BladeGrip;
import com.explorationremix.client.combat.SwingPoses;
import com.explorationremix.client.foes.FoePoses;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A held blade seen from outside, in a timed swing: turned in the fist towards the line of the arm (SwingPoses), so a
 * thrust drives the point forward and a cut reaches out along the sweep, where vanilla would hold it square to the arm;
 * and (2026-12-02) rolled about its own length so its edge leads each cut and chop. A mob fighting with a blade (0.33.4)
 * turns its own the same way through its cuts, thrusts, chops and heaves (FoePoses), a vindicator's axe too, and an axe
 * heaved in both hands points down the middle between them. While an axe's slam holds the axe in both hands, whatever
 * is in the other hand is put away.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void explorationremix$bothHands(LivingEntity holder, ItemStack stack, ItemDisplayContext ctx, HumanoidArm arm, PoseStack pose,
                                           MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (holder instanceof Player p && arm != p.getMainArm() && !stack.isEmpty() && SwingPoses.bothHands(p)) ci.cancel();
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void explorationremix$swingGrip(LivingEntity holder, ItemStack stack, ItemDisplayContext ctx, HumanoidArm arm, PoseStack pose,
                                           MultiBufferSource buffers, int light, CallbackInfo ci) {
        EntityModel<?> parent = ((RenderLayer<?, ?>) (Object) this).getParentModel();
        float[] g = BladeGrip.GRIP;
        g[0] = g[1] = g[2] = 0.0F;
        if (parent instanceof HumanoidModel<?> model) {
            float armX = arm == HumanoidArm.RIGHT ? model.rightArm.xRot : model.leftArm.xRot;
            if (holder instanceof Player) {
                SwingPoses.grip(holder, arm, armX, g);
                SwingPoses.devDrawn(arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm, g[1]);
            } else {
                FoePoses.grip(holder, arm, armX, g);
            }
        } else if (parent instanceof IllagerModel<?> il && !(holder instanceof Player)) {
            String name = arm == HumanoidArm.RIGHT ? "right_arm" : "left_arm";
            if (!il.root().hasChild(name)) return;
            FoePoses.grip(holder, arm, il.root().getChild(name).xRot, g);
        } else {
            return;
        }
        BladeGrip.apply(pose, g[0], g[1], g[2]);
    }
}
