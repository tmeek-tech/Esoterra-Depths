package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.model.ChoirModel;
import com.explorationremix.creature.choir.HollowChoirEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Draws the Hollow Choir (the remake, 0.26.3): its body of bone and sculk as it walks ({@link ChoirModel}), its light
 * over it as eyes are drawn (so shader packs take it for a lamp), and the warnings its blows draw on the floor
 * ({@link ChoirSigns}).
 *
 * <p>Each part carries its own light: its eye slits brighten as its jaw opens; its heart beats, brighter as it nears
 * cracking and blazing through its sprung ribs once it is cracked; the pipes of its crest light as it sings; its
 * blades' edges as it draws them back; the specks in its sculk brighten a step each phase. A part lit past full is
 * drawn a second time over itself (light adds up). Dying, it all flares as it sings its last, then goes out.
 */
public class HollowChoirRenderer extends MobRenderer<HollowChoirEntity, ChoirModel> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/hollow_choir/hollow_choir.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/hollow_choir/hollow_choir_glow.png");

    public HollowChoirRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ChoirModel(), 2.6F);
        addLayer(new Glow(this));
    }

    @Override
    public ResourceLocation getTextureLocation(HollowChoirEntity e) { return TEXTURE; }

    /** Its body stands in the world as its frame lays it (it turns, rears and falls by its own pose): nothing here. */
    @Override
    protected void setupRotations(HollowChoirEntity e, PoseStack pose, float bob, float bodyYaw, float partialTick) {
    }

    @Override
    public void render(HollowChoirEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(e, yaw, pt, pose, buffers, light);
        if (e.isInvisible()) return;
        double ex = Mth.lerp(pt, e.xOld, e.getX()), ey = Mth.lerp(pt, e.yOld, e.getY()), ez = Mth.lerp(pt, e.zOld, e.getZ());
        ChoirSigns.draw(e, getModel().pose(), pt, pose, buffers, ex, ey, ez);
    }

    /** Its body, its signs and its song reach over the whole bowl: drawn whenever any of it could be on screen. */
    @Override
    public boolean shouldRender(HollowChoirEntity e, Frustum frustum, double x, double y, double z) {
        return frustum.isVisible(e.getBoundingBoxForCulling());
    }

    @Override
    protected boolean shouldShowName(HollowChoirEntity e) { return false; }

    private static final class Glow extends RenderLayer<HollowChoirEntity, ChoirModel> {
        Glow(RenderLayerParent<HollowChoirEntity, ChoirModel> parent) { super(parent); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, HollowChoirEntity e, float limbSwing, float amount,
                           float partialTick, float age, float headYaw, float headPitch) {
            if (e.isInvisible()) return;
            VertexConsumer vc = buffers.getBuffer(RenderType.eyes(GLOW));
            getParentModel().renderGlow(pose, vc, 1.0F, 0.0F);
            // whatever is lit past full is drawn again over itself: the heart cracked open, the crest in full song
            getParentModel().renderGlow(pose, vc, 1.0F, 1.0F);
        }
    }
}
