package com.explorationremix.mixin.client;

import com.explorationremix.client.render.FireflyDraw;
import com.explorationremix.client.render.GlowwormMirror;
import com.explorationremix.client.rune.aura.AuraDraw;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Where the rune looks kept for the end of the world are drawn over the finished picture (see AuraDraw): once the world
 * is drawn (under a shader pack, its last pass included, and before the depth is cleared for the vanilla hand), and once
 * the hand is. The enchanting table's rune view (RuneTableView) is drawn there too, after the looks. The fireflies kept
 * for after the water are let go at each start (FireflyDraw), and drawn once the world is if it never drew them. Under a
 * shader pack the glowworms' images in the oil are added then too (GlowwormMirror).
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void explorationremix$levelBegins(float partialTick, long nanos, PoseStack pose, CallbackInfo ci) {
        AuraDraw.beginLevel();
        FireflyDraw.beginLevel();
        com.explorationremix.client.rune.table.RuneTableView.beginLevel();
    }

    // not required: if another mod moves this call, the light is still drawn at the end, only not hidden by the arm
    @Inject(method = "renderLevel", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V"))
    private void explorationremix$worldDrawn(float partialTick, long nanos, PoseStack pose, CallbackInfo ci) {
        // fireflies the world kept for after its water and never drew (see FireflyDraw), before the table clears the depth
        FireflyDraw.afterWorld(pose);
        // the glowworms mirrored in the Deep Gardens' oil, under a shader pack
        GlowwormMirror.afterWorld(pose, partialTick);
        AuraDraw.afterWorld();
        // the enchanting table's rune view, over everything the world drew (it clears the depth: so after the light)
        com.explorationremix.client.rune.table.RuneTableView.afterWorld(pose, partialTick);
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void explorationremix$levelEnds(float partialTick, long nanos, PoseStack pose, CallbackInfo ci) {
        AuraDraw.endLevel();
        // the table's view, if another mod moved the call it is drawn after
        com.explorationremix.client.rune.table.RuneTableView.endLevel(pose, partialTick);
    }
}
