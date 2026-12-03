package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** A fallen monster is drawn while its body is in view (not its old box), and lit where its body lies (client.ragdoll). */
@Mixin(EntityRenderer.class)
public abstract class RagdollEntityRendererMixin<T extends Entity> {
    @Shadow
    protected abstract int getBlockLightLevel(T entity, BlockPos pos);

    @Shadow
    protected abstract int getSkyLightLevel(T entity, BlockPos pos);

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void er$ragdollInView(T entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof LivingEntity le)) return;
        int show = Ragdolls.cull(le, frustum);
        if (show >= 0) cir.setReturnValue(show == 1 && entity.shouldRender(x, y, z));
    }

    @Inject(method = "getPackedLightCoords", at = @At("HEAD"), cancellable = true)
    private void er$ragdollLight(T entity, float partialTicks, CallbackInfoReturnable<Integer> cir) {
        // a mob's body, or a dead player's (lit by where its pieces lie, not where its box is)
        List<BlockPos> probes = entity instanceof LivingEntity le ? Ragdolls.lightProbes(le, partialTicks)
                : com.explorationremix.client.ragdoll.PlayerBodies.lightProbes(entity, partialTicks);
        if (probes == null || probes.isEmpty()) return;
        int block = 0, sky = 0;
        for (BlockPos p : probes) {
            block = Math.max(block, getBlockLightLevel(entity, p));
            sky = Math.max(sky, getSkyLightLevel(entity, p));
        }
        cir.setReturnValue(LightTexture.pack(block, sky));
    }
}
