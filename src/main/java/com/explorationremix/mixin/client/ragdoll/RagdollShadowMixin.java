package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No round shadow left where a fallen monster stood (its body lies elsewhere; shaders' own shadows still fall from it) (client.ragdoll). */
@Mixin(EntityRenderDispatcher.class)
public abstract class RagdollShadowMixin {
    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void er$ragdollNoShadow(PoseStack poseStack, MultiBufferSource buffers, Entity entity, float strength, float partialTicks,
                                           LevelReader level, float radius, CallbackInfo ci) {
        if (Ragdolls.isCorpse(entity)) ci.cancel();
    }
}
