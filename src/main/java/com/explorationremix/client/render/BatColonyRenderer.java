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
 * head with two ears, and two wings of leathery membrane that beat as it flies and wrap round it as it hangs. In vanilla's
 * bat browns (tools/cave_bats.py paints the texture, its wings' trailing edges scalloped by cut-out), lit by the
 * light where each bat is rather than where the colony's centre is, so a stream pouring past a torch flickers light
 * and dark as it goes. Drawn both sides (the wings are single panels), as cut-outs: no glow, no blending.
 */
public class BatColonyRenderer extends EntityRenderer<BatColony> {
    public static final ResourceLocation TEXTURE = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/bat_colony/bat.png");
    /** For the shot driver's "! bats" ({@link #devLog}): colonies drawn, and bats in them, since the last look. */
    private static int devDrawn, devBats;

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
            devDrawn++;
            devBats += f.size();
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

    /**
     * Development (the shot driver's "! bats"): to the log, what this client holds of each colony within 48 blocks (where
     * it is, whether it hangs, its bats and the box round them) and how many colonies and bats were drawn since the last
     * look.
     */
    public static void devLog(net.minecraft.client.Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        ExplorationRemix.LOGGER.info("[shots] bats: drawn {} times ({} bats) since the last look", devDrawn, devBats);
        devDrawn = 0;
        devBats = 0;
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof BatColony c) || c.distanceTo(mc.player) > 48.0F) continue;
            BatFlock f = c.flock();
            StringBuilder b = new StringBuilder(String.format(java.util.Locale.ROOT, "[shots] bats: #%d at %.1f %.1f %.1f, %s %s, %d bats",
                    c.getId(), c.getX(), c.getY(), c.getZ(), c.landed() ? "hanging at" : "flying, anchor", c.anchor().toShortString(), c.count()));
            if (f == null) b.append(", no flock");
            else {
                double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
                int hanging = 0, odd = 0;
                for (int i = 0; i < f.size(); i++) {
                    double x = f.x(i), y = f.y(i), z = f.z(i);
                    if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) { odd++; continue; }
                    x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
                    x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
                    if (f.hang(i, 1.0) >= 1.0) hanging++;
                }
                b.append(String.format(java.util.Locale.ROOT, ", flock of %d (%d hanging, %d not finite), bats from %.1f %.1f %.1f to %.1f %.1f %.1f",
                        f.size(), hanging, odd, x0, y0, z0, x1, y1, z1));
            }
            b.append(String.format(java.util.Locale.ROOT, ", %.1f blocks off, seen %s", c.distanceTo(mc.player),
                    c.shouldRenderAtSqrDistance(c.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()))));
            ExplorationRemix.LOGGER.info(b.toString());
        }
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
