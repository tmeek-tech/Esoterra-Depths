package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.creature.BatColony;
import com.explorationremix.creature.bat.BatFlock;
import com.explorationremix.creature.bat.BatShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Draws a colony's bats (the client's {@link BatFlock}), each as {@link BatShape} lays it out: a small furred body and
 * head with two ears, and two wings of dark membrane that beat as it flies and wrap round it as it hangs. Slate grey,
 * cool and dark (tools/cave_bats.py paints the texture, its wings' trailing edges scalloped by cut-out), lit by the
 * light where each bat is rather than where the colony's centre is, so a stream pouring past a torch flickers light
 * and dark as it goes. Drawn both sides (the wings are single panels), as cut-outs: no glow, no blending.
 */
public class BatColonyRenderer extends EntityRenderer<BatColony> {
    public static final ResourceLocation TEXTURE = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/bat_colony/bat.png");

    public BatColonyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(BatColony e) {
        return TEXTURE;
    }

    @Override
    public void render(BatColony e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        BatFlock f = e.flock();
        if (f != null && f.size() > 0 && !e.isInvisible()) {
            // the pose stands at the entity's drawn position; each bat's corners are given relative to it
            double ex = Mth.lerp(partialTick, e.xOld, e.getX());
            double ey = Mth.lerp(partialTick, e.yOld, e.getY());
            double ez = Mth.lerp(partialTick, e.zOld, e.getZ());
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            PoseStack.Pose last = pose.last();
            Matrix4f m = last.pose();
            Matrix3f n = last.normal();
            Level level = e.level();
            long seed = e.seed();
            double[] c = new double[3];
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            Sink sink = new Sink(vc, m, n);
            for (int i = 0; i < f.size(); i++) {
                double s = BatShape.scale(seed, f.id(i));
                BatShape.centre(f, i, partialTick, s, c);
                at.set(Mth.floor(c[0]), Mth.floor(c[1]), Mth.floor(c[2]));
                sink.light = LevelRenderer.getLightColor(level, at);
                BatShape.draw(f, i, partialTick, s, seed, ex, ey, ez, sink);
            }
        }
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    /** Passes the bat's corners on to the buffer, in the pose, lit as its own block is. */
    private static final class Sink implements BatShape.Sink {
        private final VertexConsumer vc;
        private final Matrix4f m;
        private final Matrix3f n;
        int light;

        Sink(VertexConsumer vc, Matrix4f m, Matrix3f n) {
            this.vc = vc;
            this.m = m;
            this.n = n;
        }

        @Override
        public void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            vc.vertex(m, x, y, z).color(1.0F, 1.0F, 1.0F, 1.0F).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light).normal(n, nx, ny, nz).endVertex();
        }
    }
}
