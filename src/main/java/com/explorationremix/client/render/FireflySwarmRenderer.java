package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.creature.FireflySwarm;
import com.explorationremix.creature.firefly.Flock;
import com.explorationremix.creature.firefly.Pulse;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws a swarm's fireflies (the client's {@link Flock}) as tiny points of cyan-blue light: each one a small bright
 * core with a wider, fainter blue-cyan halo round it, two squares that always face the camera, each cut from its own
 * half of one glow texture. Flying they shine steadily; settled on the rock each one breathes on its own ({@link Pulse}),
 * its halo shrinking a little as it dims. Seen from across a cave the halo grows with the distance (the core does not),
 * so the swarm still reads as blue lights rather than shrinking to a few pale specks; close up it is as it always was.
 * Startled, a firefly flares ({@link Flock#flare}): its halo swells and brightens for a moment, and its core with it.
 *
 * <p>They are drawn as eyes are (full-bright, added to what is behind them), the render type shader packs treat as
 * glowing: under Complementary with Oculus the fireflies glow like a spider's eyes rather than being lit like rock.
 * The shader's block light is warm, so all of their colour is in the texture; the vertex colour only scales it.
 *
 * <p>Without a shader pack they are not drawn here but kept and drawn once the water is down ({@link FireflyDraw}):
 * drawn with the other creatures, before the water, a pond's surface behind them was laid over them and they seemed to
 * be under it (0.26.1).
 */
public class FireflySwarmRenderer extends EntityRenderer<FireflySwarm> {
    public static final ResourceLocation TEXTURE = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/firefly_swarm/firefly.png");
    /** Half the width of a firefly's core and of its halo (blocks), and how bright the halo is next to the core. */
    static final float CORE = 0.09F, HALO = 0.36F, HALO_LEVEL = 0.8F;
    /** A dim firefly's halo shrinks to this share of its full size, so a settled one's breath swells as well as brightens. */
    static final float HALO_DIM = 0.5F;
    /**
     * Seen from further than {@link #HALO_NEAR} blocks a halo grows with the distance, to {@link #HALO_GROWTH} times its
     * size at {@link #HALO_FAR} and no more: it keeps more of its apparent size, where the core and the halo's middle
     * would shrink to a pale speck.
     */
    static final double HALO_NEAR = 6.0, HALO_FAR = 20.0, HALO_GROWTH = 2.0;
    /** At its fullest flare a halo is this much wider and this much brighter, and its core this much wider (shares). */
    static final float FLARE_HALO = 0.6F, FLARE_LEVEL = 0.25F, FLARE_CORE = 0.35F;
    /** The texture's halves: the core on the left, the halo on the right (tools/fireflies.py paints them). */
    private static final float CORE_U0 = 0.0F, CORE_U1 = 0.5F, HALO_U0 = 0.5F, HALO_U1 = 1.0F;
    private static final int FULL_BRIGHT = 0xF000F0;

    public FireflySwarmRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(FireflySwarm e) {
        return TEXTURE;
    }

    @Override
    public void render(FireflySwarm e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        Flock f = e.flock();
        if (f != null && f.size() > 0 && !e.isInvisible() && !FireflyDraw.keep(e, partialTick)) {
            // the pose stands at the entity's drawn position; each firefly is placed relative to it
            double ex = Mth.lerp(partialTick, e.xOld, e.getX());
            double ey = Mth.lerp(partialTick, e.yOld, e.getY());
            double ez = Mth.lerp(partialTick, e.zOld, e.getZ());
            draw(e, partialTick, pose, buffers.getBuffer(RenderType.eyes(TEXTURE)), ex, ey, ez,
                    entityRenderDispatcher.cameraOrientation(), entityRenderDispatcher.camera.getPosition(), false);
        }
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    /**
     * A swarm's fireflies, each placed relative to the point {@code ox oy oz} the pose stands at, facing the camera
     * ({@code facing}), its halo sized by its distance from {@code eye}. With {@code fading} each firefly's alpha follows
     * its brightness, as its colour does (where it is laid over the picture rather than added: see {@link FireflyDraw}).
     */
    static void draw(FireflySwarm e, float partialTick, PoseStack pose, VertexConsumer vc, double ox, double oy, double oz,
                     Quaternionf facing, Vec3 eye, boolean fading) {
        Flock f = e.flock();
        if (f == null) return;
        double ticks = e.tickCount + partialTick;
        long seed = e.seed();
        Matrix4f m = pose.last().pose();
        Vector3f across = new Vector3f(), up = new Vector3f(), normal = new Vector3f(), at = new Vector3f();
        facing(pose.last(), facing, across, up, normal);
        for (int i = 0; i < f.size(); i++) {
            float b = (float) Pulse.brightness(seed, f.id(i), ticks, f.settledness(i, partialTick));
            double x = f.x(i, partialTick), y = f.y(i, partialTick), z = f.z(i, partialTick);
            float grow = haloGrowth(Math.sqrt(eye.distanceToSqr(x, y, z)));
            float flare = (float) f.flare(i, partialTick);
            m.transformPosition((float) (x - ox), (float) (y - oy), (float) (z - oz), at);
            float halo = HALO * grow * (HALO_DIM + (1.0F - HALO_DIM) * b) * (1.0F + FLARE_HALO * flare);
            quad(vc, at, across, up, normal, halo, Math.min(1.0F, b * HALO_LEVEL * (1.0F + FLARE_LEVEL * flare)), HALO_U0, HALO_U1, fading);
            quad(vc, at, across, up, normal, CORE * (1.0F + FLARE_CORE * flare), b, CORE_U0, CORE_U1, fading);
        }
    }

    /**
     * How every square of a swarm lies in {@code pose}, all turned alike to face the camera ({@code facing}, then half
     * round): a step across each (into {@code across}) and one up it ({@code up}), as the pose's own turns would place
     * them for one firefly, and their normal. Worked out once a swarm, and each firefly's corners are its middle plus
     * these steps (0.38.1: no turning of the pose firefly by firefly).
     */
    static void facing(PoseStack.Pose pose, Quaternionf facing, Vector3f across, Vector3f up, Vector3f normal) {
        Quaternionf turn = new Quaternionf(facing).rotateY((float) Math.PI);
        pose.pose().transformDirection(turn.transform(across.set(1.0F, 0.0F, 0.0F)));
        pose.pose().transformDirection(turn.transform(up.set(0.0F, 1.0F, 0.0F)));
        pose.normal().transform(turn.transform(normal.set(0.0F, 1.0F, 0.0F)));
    }

    /**
     * How many times its own size a halo is drawn seen from {@code distance} blocks: 1 up to {@link #HALO_NEAR}, growing
     * evenly to {@link #HALO_GROWTH} at {@link #HALO_FAR}, and no more beyond.
     */
    static float haloGrowth(double distance) {
        double k = Math.max(0.0, Math.min(1.0, (distance - HALO_NEAR) / (HALO_FAR - HALO_NEAR)));
        return (float) (1.0 + (HALO_GROWTH - 1.0) * k);
    }

    /**
     * One square of glow round {@code at} (in the pose's space), {@code r} from its middle to each side along
     * {@code across} and {@code up} (the camera's), scaled to {@code level}, cut from the texture between {@code u0} and
     * {@code u1}; its alpha scaled too when {@code fading}.
     */
    private static void quad(VertexConsumer vc, Vector3f at, Vector3f across, Vector3f up, Vector3f n, float r, float level,
                             float u0, float u1, boolean fading) {
        float alpha = fading ? level : 1.0F;
        vertex(vc, at, across, up, n, -r, -r, u0, 1.0F, level, alpha);
        vertex(vc, at, across, up, n, r, -r, u1, 1.0F, level, alpha);
        vertex(vc, at, across, up, n, r, r, u1, 0.0F, level, alpha);
        vertex(vc, at, across, up, n, -r, r, u0, 0.0F, level, alpha);
    }

    /** A corner {@code a} across and {@code b} up from {@code at}, in one call as vanilla's models give theirs. */
    private static void vertex(VertexConsumer vc, Vector3f at, Vector3f across, Vector3f up, Vector3f n, float a, float b,
                               float u, float v, float level, float alpha) {
        vc.vertex(at.x + across.x * a + up.x * b, at.y + across.y * a + up.y * b, at.z + across.z * a + up.z * b,
                level, level, level, alpha, u, v, OverlayTexture.NO_OVERLAY, FULL_BRIGHT, n.x, n.y, n.z);
    }
}
