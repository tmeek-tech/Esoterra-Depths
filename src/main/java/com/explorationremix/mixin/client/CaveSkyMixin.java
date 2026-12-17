package com.explorationremix.mixin.client;

import com.explorationremix.client.CaveAtmosphere;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No sky while the camera is wholly in cave fog (CaveAtmosphere#hidesSky): the gaps the fog leaves undrawn then show the
 * fog's colour, not a bright sky moving with the camera. Client only, and optional: if the method is not there the sky
 * is simply drawn as before.
 */
@Mixin(LevelRenderer.class)
public abstract class CaveSkyMixin {
    @Inject(method = "renderSky(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void er$noSkyInCaveFog(PoseStack poseStack, Matrix4f projection, float partialTick, Camera camera, boolean foggy,
                                   Runnable skyFog, CallbackInfo ci) {
        if (CaveAtmosphere.hidesSky(camera)) ci.cancel();
    }
}
