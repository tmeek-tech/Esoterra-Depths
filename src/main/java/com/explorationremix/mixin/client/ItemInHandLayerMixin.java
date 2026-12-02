package com.explorationremix.mixin.client;

import com.explorationremix.client.combat.SwingPoses;
import com.explorationremix.client.foes.FoePoses;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
 * thrust drives the point forward and a cut reaches out along the sweep, where vanilla would hold it square to the arm.
 * A mob fighting with a blade (0.33.0) turns its own the same way through its cuts, thrusts and chops (FoePoses), a
 * vindicator's axe too. While an axe's slam holds the axe in both hands, whatever is in the other hand is put away.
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
        float turn;
        if (parent instanceof HumanoidModel<?> model) {
            float armX = arm == HumanoidArm.RIGHT ? model.rightArm.xRot : model.leftArm.xRot;
            if (holder instanceof Player) {
                turn = SwingPoses.gripTurn(holder, arm, armX);
                SwingPoses.devDrawn(arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm, turn);
            } else {
                turn = FoePoses.gripTurn(holder, arm, armX);
            }
        } else if (parent instanceof IllagerModel<?> il && !(holder instanceof Player)) {
            String name = arm == HumanoidArm.RIGHT ? "right_arm" : "left_arm";
            if (!il.root().hasChild(name)) return;
            turn = FoePoses.gripTurn(holder, arm, il.root().getChild(name).xRot);
        } else {
            return;
        }
        if (turn != 0.0F) pose.mulPose(Axis.XP.rotation(turn));
    }
}
