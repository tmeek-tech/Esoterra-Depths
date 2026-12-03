package com.explorationremix.client.ragdoll;

import com.explorationremix.entity.body.PlayerBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a dead player's body (2026-12-03, {@link PlayerBodies}): through a stand-in of its player, drawn by the game's
 * own player renderer and posed by its ragdoll, or once it is bones through a skeleton drawn by vanilla's own skeleton
 * renderer (plain bones, whatever look the pack's skeletons wear). No shadow: its pieces lie on the ground.
 */
public class PlayerBodyRenderer extends EntityRenderer<PlayerBody> {
    private final SkeletonRenderer bones;

    public PlayerBodyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
        this.bones = new SkeletonRenderer(ctx);
    }

    @Override
    public boolean shouldRender(PlayerBody b, Frustum frustum, double x, double y, double z) {
        return b.shouldRender(x, y, z) && PlayerBodies.inView(b, frustum);
    }

    @Override
    public void render(PlayerBody b, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        PlayerBodies.draw(b, pt, ps, buffers, light, entityRenderDispatcher, bones);
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerBody b) {
        return DefaultPlayerSkin.getDefaultSkin();
    }
}
