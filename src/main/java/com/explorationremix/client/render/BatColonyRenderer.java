package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.creature.BatColony;
import com.explorationremix.creature.bat.BatFlock;
import com.explorationremix.creature.bat.BatShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws a colony's bats (the client's {@link BatFlock}), each as {@link BatShape} lays it out: vanilla's own bat, its
 * boxes cut from vanilla's bat texture (so a resource pack that changes the bat changes these too), with two wings that
 * beat as it flies and wrap round it as it hangs, lit by the light where each bat is rather than where the colony's
 * centre is, so a stream pouring past a torch flickers light and dark as it goes. Drawn both sides (the wings are
 * single panels), as cut-outs: no glow, no blending.
 *
 * <p>(0.38.1, the client's heaviest drawing in the Upper Caves) Only the bats on screen are drawn: the frustum the game
 * culls the colony by is kept for its draw, and a bat whose box is out of it is passed over. Its corners go into the
 * buffer as vanilla's own models put theirs, turned by the pose here and handed over whole, a vertex at a time, rather
 * than through the buffer's element-by-element calls; the same numbers either way.
 */
public class BatColonyRenderer extends EntityRenderer<BatColony> {
    /** Vanilla's bat texture (0.25.6: the colonies are vanilla's bats, Taran's pick). */
    public static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/bat.png");
    /** For the shot driver's "! bats" ({@link #devLog}): colonies drawn, and bats in them, since the last look. */
    private static int devDrawn, devBats;
    /**
     * The frustum the game last culled a colony by ({@link #shouldRender}), and that colony: its draw, which follows at
     * once, culls the bats by it. Any other draw of the colony (one without that test just before) draws every bat.
     */
    private Frustum culledBy;
    private BatColony culled;

    public BatColonyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(BatColony e) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(BatColony e, Frustum frustum, double x, double y, double z) {
        boolean seen = super.shouldRender(e, frustum, x, y, z);
        culledBy = seen ? frustum : null;
        culled = seen ? e : null;
        return seen;
    }

    @Override
    public void render(BatColony e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        Frustum frustum = culled == e ? culledBy : null;
        culledBy = null;
        culled = null;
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
            // the lightest creature detail draws a bat this far off simpler (0.38.2)
            double simpleFrom = ERClientConfig.creatureDetail().batsFrom;
            double simpleSq = simpleFrom == Double.POSITIVE_INFINITY ? Double.POSITIVE_INFINITY : simpleFrom * simpleFrom;
            Vec3 eye = entityRenderDispatcher.camera.getPosition();
            for (int i = 0; i < f.size(); i++) {
                double s = BatShape.scale(seed, f.id(i));
                BatShape.centre(f, i, partialTick, s, c);
                if (frustum != null) {
                    double r = BatShape.REACH * s;
                    if (!frustum.isVisible(new AABB(c[0] - r, c[1] - r, c[2] - r, c[0] + r, c[1] + r, c[2] + r))) continue;
                }
                at.set(Mth.floor(c[0]), Mth.floor(c[1]), Mth.floor(c[2]));
                sink.light = LevelRenderer.getLightColor(level, at);
                boolean simple = eye.distanceToSqr(c[0], c[1], c[2]) > simpleSq;
                BatShape.draw(f, i, partialTick, s, seed, ex, ey, ez, simple, sink);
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
        ExplorationRemix.LOGGER.info("[shots] bats: drawn {} times ({} bats), {} chitters from the air since the last look", devDrawn, devBats,
                BatColony.devAirChitters);
        devDrawn = 0;
        devBats = 0;
        BatColony.devAirChitters = 0;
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

    /**
     * Passes the bat's corners on to the buffer, in the pose, lit as its own block is: the corner and its normal turned
     * here (as the buffer's own {@code vertex(Matrix4f, ...)} and {@code normal(Matrix3f, ...)} turn them) and the whole
     * vertex handed over in one call, as vanilla's model parts do, which the game's buffer writes straight out.
     */
    private static final class Sink implements BatShape.Sink {
        private final VertexConsumer vc;
        private final Matrix4f m;
        private final Matrix3f n;
        private final Vector3f p = new Vector3f(), q = new Vector3f();
        int light;

        Sink(VertexConsumer vc, Matrix4f m, Matrix3f n) {
            this.vc = vc;
            this.m = m;
            this.n = n;
        }

        @Override
        public void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            m.transformPosition(x, y, z, p);
            n.transform(nx, ny, nz, q);
            vc.vertex(p.x, p.y, p.z, 1.0F, 1.0F, 1.0F, 1.0F, u, v, OverlayTexture.NO_OVERLAY, light, q.x, q.y, q.z);
        }
    }
}
