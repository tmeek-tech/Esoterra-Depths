package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.ragdoll.Ragdolls;
import com.explorationremix.creature.SkeinEntity;
import com.explorationremix.creature.SkeinSpine;
import com.explorationremix.creature.SkeinStrike;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws the Skein along the chain its body lies in ({@link SkeinSpine}, SkeinEntity.spine()), which the head drags
 * after it along the way it has come: the head where the head is, then each of its {@link SkeinEntity#PLATES} plates
 * at its own distance back along the chain, lying on the rock it crosses there and turned along the way the chain runs,
 * so the long body pours over edges and swings round in an easy curve where the head snapped round. The chain moves
 * once a tick, and is drawn part way between where it lay and where it lies, so it moves smoothly. The pieces
 * are the few loose parts of geometry/skein.json (tools/creatures.py): the head, three sizes of plate and the tail,
 * each plate drawn a little narrower than the one before.
 *
 * <p>All of it is procedural: the legs stepping in a fast wave from head to tail while it runs, each foot planted on the
 * rock while the body goes over it, then lifted and swung forward (0.34.1, Taran's card "each leg steps and grips"),
 * spread and pressed to the rock as it clings to a wall or the ceiling, stepping too as it snaps round where it stands
 * (dead still otherwise, but for a twitch running down a few now and then); the feelers twitching in small jerks, a
 * small fast sway down the body as it runs and a shudder through it when it stops dead; its front off the rock along a
 * curve ({@link SkeinStrike}, SkeinEntity.frontPose: reared into an S, struck out, its head lifted to watch), the legs
 * there drawn in; its tail swung away and whipped back in its lash; the whole of it writhing when it is thrown back;
 * the mandibles opening.
 * A glow texture goes over it, drawn as eyes are (so shader packs light it): its eyes, the seam down its back, the
 * glassy rims of its plates and its feeler tips, faint while it lies still and bright once it moves.
 *
 * <p>Killed, it falls limp (client.ragdoll, 0.32.8; {@link SkeinChain}): its head and plates a chain of pieces that drops
 * and drapes over the rock, each plate turning over onto its back as it goes, its legs curling in, its glow going out.
 */
public class SkeinRenderer extends EntityRenderer<SkeinEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(ExplorationRemix.MOD_ID, "skein"), "main");
    private static final ResourceLocation TEXTURE = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/skein/skein.png");
    private static final ResourceLocation GLOW = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/skein/skein_glow.png");

    private static final int PLATES = SkeinEntity.PLATES, PIECES = PLATES + 1;
    /** Plate widths (px): 16 just behind the head, 7 at the tail. */
    private static final float WIDE = 16.0F, NARROW = 7.0F;
    /** The legs of the last plate are this much smaller than the first's. */
    private static final float LEG_SHRINK = 0.3F;
    /** How far either side of a plate's place the curve is read for the way it runs (blocks; under half a plate step). */
    private static final double TANGENT = 0.1;
    /** The leg wave: radians of the phase between one plate's legs and the next's. */
    private static final float WAVE_LAG = 0.65F;
    /**
     * Each leg's step (0.34.1): planted for this share of it, sweeping back from this far forward of its rest to as far
     * behind (radians, a front leg's: a smaller one sweeps further, so its foot keeps pace with the rock) as the body goes
     * over it at the pace its phase runs at (SkeinEntity.STRIDE_RATE), so it never slides; then lifted this much and
     * swung forward.
     */
    private static final float DUTY = 0.62F, SWEEP = 0.36F, STEP_LIFT = 0.6F;
    /** Clinging to a wall or the ceiling: its legs spread this much further (radians) and press this much to the rock. */
    private static final float GRIP_SPREAD = 0.16F, GRIP_PRESS = 0.22F;
    /** Its tail's lash: the body bends from this far back along it (blocks), its tip this far aside at the swing's height. */
    private static final double LASH_FROM = 2.6;
    private static final float LASH_SWING = 1.5F;
    /** The legs' rest angle forward (front plates) to back (tail), radians. */
    private static final float REST_FRONT = 0.55F, REST_BACK = -0.6F;
    /** The sway: how far a piece moves sideways (blocks) and turns (radians), and its lag from one piece to the next. */
    private static final float SWAY_SIDE = 0.035F, SWAY_TURN = 0.12F, SWAY_LAG = 0.55F;

    private final ModelPart head, mandibleLeft, mandibleRight, feelerLeft, feelerRight, feelerTipLeft, feelerTipRight;
    private final Plate[] kinds;
    private final ModelPart spurLeft, spurRight;

    // per frame (the render thread only): where each piece goes and its light
    private final double[] arcs = new double[1 + 3 * PLATES];
    private final double[] at = new double[6 * (1 + 3 * PLATES)];
    private final Matrix4f[] poses = new Matrix4f[PIECES];
    private final Matrix3f[] normals = new Matrix3f[PIECES];
    private final int[] lights = new int[PIECES];
    private final PoseStack local = new PoseStack();
    private final Matrix3f turnOf = new Matrix3f();
    /** Its front this frame (SkeinEntity.frontPose), and how far each piece is lifted off the rock with it (0 to 1). */
    private final double[] front = new double[14];
    private final float[] lifted = new float[PIECES];
    /** Its pieces as a limp body, and each piece's frame this frame (see {@link #place}). */
    private final SkeinChain chain;

    /** One size of plate: its root (drawn), its shell (tapered plate by plate) and its legs. */
    private record Plate(ModelPart root, ModelPart shell, ModelPart legLeft, ModelPart shinLeft, ModelPart legRight, ModelPart shinRight,
                         float width) {
        static Plate of(ModelPart model, String name, float width) {
            ModelPart r = model.getChild(name);
            ModelPart ll = r.getChild(name + "_leg_left"), lr = r.getChild(name + "_leg_right");
            return new Plate(r, r.getChild(name + "_shell"), ll, ll.getChild(name + "_shin_left"), lr, lr.getChild(name + "_shin_right"), width);
        }
    }

    public SkeinRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.7F;
        ModelPart model = ctx.bakeLayer(LAYER);
        this.head = model.getChild("head");
        this.mandibleLeft = head.getChild("mandible_left");
        this.mandibleRight = head.getChild("mandible_right");
        this.feelerLeft = head.getChild("feeler_left");
        this.feelerRight = head.getChild("feeler_right");
        this.feelerTipLeft = feelerLeft.getChild("feeler_left_tip");
        this.feelerTipRight = feelerRight.getChild("feeler_right_tip");
        this.kinds = new Plate[]{Plate.of(model, "plate_large", 16), Plate.of(model, "plate_mid", 13), Plate.of(model, "plate_small", 10),
                Plate.of(model, "tail", 8)};
        this.spurLeft = kinds[3].root().getChild("tail_spur_left");
        this.spurRight = kinds[3].root().getChild("tail_spur_right");
        for (int i = 0; i < PIECES; i++) { poses[i] = new Matrix4f(); normals[i] = new Matrix3f(); }
        this.chain = chain();
    }

    /** Its pieces as a limp body (client.ragdoll): the head and each plate. */
    static SkeinChain chain() {
        // a joint between two plates bends a little up off the rock, more down over an edge, well to either side
        SkeinChain c = new SkeinChain(PIECES, 25.0, 40.0, 35.0, 12.0);
        // the head (geometry/skein.json: 14 pixels across, 2 to 8 up, from 11 ahead of its place to 2 behind)
        c.box(0, 0.42, 0.12, 0.48, -0.66, 0.1, 1.0);
        for (int k = 0; k < PLATES; k++) {
            // a plate: its shell 2 to 8 pixels up (lower as it narrows), as long as a plate's step along the body
            float w = width(k), ys = 0.75F + 0.25F * w / WIDE;
            c.box(k + 1, (w / 2.0F - 1.0F) / 16.0F, 0.12, 0.5 * ys - 0.02, -SkeinEntity.PLATE_STEP / 2.0, SkeinEntity.PLATE_STEP / 2.0, 0.9);
        }
        return c;
    }

    @Override
    public ResourceLocation getTextureLocation(SkeinEntity e) {
        return TEXTURE;
    }

    /** The plate size the k-th plate is drawn with: large behind the head, then mid, then small, then the tail. */
    private Plate kind(int k) {
        return k == PLATES - 1 ? kinds[3] : kinds[Math.min(2, k * 3 / (PLATES - 1))];
    }

    private static float width(int k) {
        return WIDE + (NARROW - WIDE) * k / (PLATES - 1);
    }

    @Override
    public void render(SkeinEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!e.isInvisible() && e.trail().laid()) {
            if (!fallen(e, pt, pose)) place(e, pt, pose);
            int overlay = LivingEntityRenderer.getOverlayCoords(e, 0.0F);
            draw(e, pt, pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), overlay, 1.0F, false);
            float g = e.glow(pt);
            if (e.isDeadOrDying()) g *= Math.max(0.0F, 1.0F - e.deathTime / 20.0F);
            if (g > 0.02F) draw(e, pt, pose, buffers.getBuffer(RenderType.eyes(GLOW)), OverlayTexture.NO_OVERLAY, g, true);
            // coiled to strike: its eyes and seam flare, drawn again over themselves (it adds up)
            float wind = e.isDeadOrDying() ? 0.0F : e.windup(pt);
            if (wind > 0.02F) draw(e, pt, pose, buffers.getBuffer(RenderType.eyes(GLOW)), OverlayTexture.NO_OVERLAY, 0.8F * wind, true);
        }
        super.render(e, yaw, pt, pose, buffers, light);
    }

    // ------------------------------------------------------------------------------------------------ placing

    /**
     * Works out where every piece goes this frame, along the chain its body lies in (SkeinEntity.spine()), drawn part
     * way from where it lay last tick to where it lies now, as the game draws the head: the head at its first joint,
     * each plate its own distance behind along it.
     */
    private void place(SkeinEntity e, float pt, PoseStack pose) {
        SkeinSpine spine = e.spine();
        Quaternionf headTurn = new Quaternionf(e.headOrientO).slerp(e.headOrient, pt);
        arcs[0] = 0.0;
        for (int k = 0; k < PLATES; k++) {
            double s = SkeinEntity.plateAt(k);
            arcs[1 + 3 * k] = s - TANGENT;
            arcs[2 + 3 * k] = s;
            arcs[3 + 3 * k] = s + TANGENT;
        }
        spine.sampleAll(arcs, pt, at);
        // its front off the rock (0.34.1): its head lifted to watch, reared into its S, struck out; its head turned with it
        e.frontPose(pt, arcs, at, front, true);
        if (front[12] > 0.0) headTurn.slerp(turn(front, 0), (float) front[12]);
        if (front[13] > 0.0) headTurn.slerp(turn(front, 6), (float) front[13]);
        for (int i = 0; i < PIECES; i++) {
            double s = i == 0 ? 0.0 : SkeinEntity.plateAt(i - 1);
            lifted[i] = (float) Math.min(1.0, 0.4 * front[12] * off(s, SkeinStrike.WATCH_NECK) + front[13] * off(s, SkeinStrike.NECK));
        }
        Vector3f headUp = headTurn.transform(new Vector3f(0, 1, 0));
        double ox = Mth.lerp(pt, e.xOld, e.getX()), oy = Mth.lerp(pt, e.yOld, e.getY()), oz = Mth.lerp(pt, e.zOld, e.getZ());
        for (int i = 0; i < PIECES; i++) {
            int m = i == 0 ? 0 : 6 * (2 + 3 * (i - 1));               // the piece's own sample (the middle of its three)
            Vec3 p = new Vec3(at[m], at[m + 1], at[m + 2]);
            Vec3 up = i == 0 ? new Vec3(headUp.x, headUp.y, headUp.z) : new Vec3(at[m + 3], at[m + 4], at[m + 5]);
            Quaternionf turn = i == 0 ? headTurn : turnAt(i - 1, up, headTurn);
            lights[i] = LevelRenderer.getLightColor(e.level(), BlockPos.containing(p.add(up.scale(0.3))));
            // the piece's own frame, from where the Skein is drawn
            local.pushPose();
            local.last().pose().identity();
            local.last().normal().identity();
            local.translate(p.x - ox, p.y - oy, p.z - oz);
            local.mulPose(turn);
            move(e, pt, local, i);
            chain.frame[i].set(local.last().pose());
            local.popPose();
            compose(pose, i);
        }
        // just killed: its body is made from the pieces as they lie now
        chain.seed(e.getId());
        Ragdolls.posed(e, chain, ox, oy, oz);
    }

    /**
     * Fallen limp (client.ragdoll): every piece where its body has put it, lit where it lies. False while it lives (or
     * if it does not fall limp: it rolls over as before).
     */
    private boolean fallen(SkeinEntity e, float pt, PoseStack pose) {
        double ox = Mth.lerp(pt, e.xOld, e.getX()), oy = Mth.lerp(pt, e.yOld, e.getY()), oz = Mth.lerp(pt, e.zOld, e.getZ());
        chain.level(e.level());
        boolean limp = Ragdolls.limp(e, chain, pt, ox, oy, oz, chain.lights);
        chain.level(null);
        if (!limp) return false;
        for (int i = 0; i < PIECES; i++) {
            lights[i] = chain.light[i];
            compose(pose, i);
        }
        return true;
    }

    /** Piece {@code i}'s draw frame: its frame ({@link SkeinChain#frame}) from where the game has put the Skein, as a model is drawn. */
    private void compose(PoseStack pose, int i) {
        Matrix4f f = chain.frame[i];
        pose.pushPose();
        pose.last().pose().mul(f);
        pose.last().normal().mul(f.get3x3(turnOf));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        poses[i].set(pose.last().pose());
        normals[i].set(pose.last().normal());
        pose.popPose();
    }

    /** The turn of a head pointing along f[o..o+2], its back along f[o+3..o+5]. */
    private static Quaternionf turn(double[] f, int o) {
        return SkeinEntity.basis(new Vec3(f[o], f[o + 1], f[o + 2]), new Vec3(f[o + 3], f[o + 4], f[o + 5]));
    }

    /** How far off the rock a piece {@code s} back along a front {@code neck} long comes (0 to 1, its head the most). */
    private static double off(double s, double neck) {
        return s >= neck ? 0.0 : Math.sqrt(1.0 - s / neck);
    }

    /** The k-th plate's turn: its back to the rock's normal there, its front along the way the trail runs to the head. */
    private Quaternionf turnAt(int k, Vec3 up, Quaternionf fallback) {
        int a = 6 * (1 + 3 * k), b = 6 * (3 + 3 * k);
        Vec3 t = new Vec3(at[a] - at[b], at[a + 1] - at[b + 1], at[a + 2] - at[b + 2]);
        Vec3 f = t.subtract(up.scale(t.dot(up)));
        if (f.lengthSqr() < 1.0E-8) {
            Vector3f hf = fallback.transform(new Vector3f(0, 0, -1));
            f = new Vec3(hf.x, hf.y, hf.z);
            f = f.subtract(up.scale(f.dot(up)));
            if (f.lengthSqr() < 1.0E-8) f = Math.abs(up.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
        }
        return SkeinEntity.basis(f.normalize(), up);
    }

    /**
     * The piece's own motion on its place (in its frame: x to its right, y up from the rock, z back): its tail's lash,
     * writhing, swaying, shuddering, and rolled onto its back as it dies.
     */
    private static void move(SkeinEntity e, float pt, PoseStack pose, int i) {
        float age = e.tickCount + pt;
        float lash = e.lash(pt);
        if (lash > 0.0F && i > 0) {
            double s = SkeinEntity.plateAt(i - 1);
            if (s > LASH_FROM) {
                // its back end bent aside, the more the further back, each plate turned along the bend
                double reach = SkeinEntity.BODY_LENGTH - LASH_FROM, u = (s - LASH_FROM) / reach;
                float swing = lashSwing(lash) * e.lashSide * LASH_SWING;
                pose.translate(swing * u * u, 0.0, 0.0);
                pose.mulPose(Axis.YP.rotation((float) Math.atan(swing * 2.0 * u / reach)));
            }
        }
        float writhe = e.writhe(pt);
        if (writhe > 0.01F) {
            // thrown back: a fast wave runs down its length, twisting it
            float ph = age * 1.15F - i * 0.5F;
            pose.translate(Mth.sin(ph) * 0.13F * writhe, Math.abs(Mth.cos(ph * 0.8F)) * 0.05F * writhe, 0.0F);
            pose.mulPose(Axis.YP.rotation(Mth.cos(ph) * 0.3F * writhe));
            pose.mulPose(Axis.ZP.rotation(Mth.sin(ph * 1.3F + 0.7F) * 0.28F * writhe));
        }
        float run = e.run(pt);
        if (run > 0.001F) {
            // a small fast sway that runs down the body, more towards the tail
            float ph = e.sway(pt) - i * SWAY_LAG, reach = 0.3F + 0.7F * i / PIECES;
            pose.translate(Mth.sin(ph) * SWAY_SIDE * run * reach, 0.0F, 0.0F);
            pose.mulPose(Axis.YP.rotation(Mth.cos(ph) * SWAY_TURN * run * reach));
        }
        float shudder = e.shudder(pt);
        if (shudder > 0.01F) {
            // a quick tremor through the whole length as it stops dead
            pose.translate(Mth.sin(age * 9.0F + i * 1.3F) * 0.03F * shudder, -Math.abs(Mth.sin(age * 7.0F + i)) * 0.02F * shudder, 0.0F);
            pose.mulPose(Axis.ZP.rotation(Mth.sin(age * 11.0F + i * 0.9F) * 0.08F * shudder));
        }
        // rolled over (unless it falls limp: its body turns it then)
        float dead = death(Ragdolls.deathTime(e), pt);
        if (dead > 0.0F) {
            pose.translate(0.0F, 0.25F, 0.0F);
            pose.mulPose(Axis.ZP.rotationDegrees(dead * 180.0F * (i % 2 == 0 ? 1.0F : 0.96F)));
            pose.translate(0.0F, -0.25F, 0.0F);
        }
    }

    /**
     * How far aside its tail is {@code u} through its lash (1 at the swing's height, to the side it lashes at): swung a
     * little away, whipped across (at its height as the blow lands, SkeinEntity.LASH_WHIP), eased back straight.
     */
    private static float lashSwing(float u) {
        if (u < 0.3F) return -0.5F * smooth(u / 0.3F);
        if (u < 0.48F) return -0.5F + 1.5F * smooth((u - 0.3F) / 0.18F);
        return 1.0F - smooth((u - 0.48F) / 0.52F);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** 0 alive, rising to 1 as it rolls over dead (its legs curling in, its feelers drooping). */
    private static float death(SkeinEntity e, float pt) {
        return death(e.deathTime, pt);
    }

    private static float death(int deathTime, float pt) {
        if (deathTime <= 0) return 0.0F;
        return Mth.sqrt(Math.min(1.0F, (deathTime + pt - 1.0F) / 20.0F * 1.6F));
    }

    // ------------------------------------------------------------------------------------------------ drawing

    /** Draws every piece where {@link #place} put it, posed for this frame: the texture pass, or the glow pass. */
    private void draw(SkeinEntity e, float pt, PoseStack pose, VertexConsumer vc, int overlay, float level, boolean glow) {
        for (int i = 0; i < PIECES; i++) {
            pose.pushPose();
            pose.last().pose().set(poses[i]);
            pose.last().normal().set(normals[i]);
            int light = glow ? 0xF000F0 : lights[i];
            if (i == 0) {
                poseHead(e, pt);
                head.render(pose, vc, light, overlay, level, level, level, 1.0F);
            } else {
                Plate p = kind(i - 1);
                posePlate(e, pt, p, i - 1);
                p.root().render(pose, vc, light, overlay, level, level, level, 1.0F);
            }
            pose.popPose();
        }
    }

    /** The feelers' twitching aim, the mandibles open as much as the jaw says. */
    private void poseHead(SkeinEntity e, float pt) {
        head.getAllParts().forEach(ModelPart::resetPose);
        float rear = e.rear(pt), dead = death(e, pt), jaw = e.jaw(pt);
        feeler(feelerLeft, feelerTipLeft, -1.0F, e.feelerYaw(0, pt), e.feelerPitch(0, pt), rear, dead);
        feeler(feelerRight, feelerTipRight, 1.0F, e.feelerYaw(1, pt), e.feelerPitch(1, pt), rear, dead);
        mandibleLeft.yRot -= jaw * 0.7F;
        mandibleRight.yRot += jaw * 0.7F;
    }

    /** A feeler: {@code out} is the sign of a turn outward (left is -1); raised as it rears, drooping dead. */
    private static void feeler(ModelPart base, ModelPart tip, float out, float yaw, float pitch, float rear, float dead) {
        base.yRot += out * yaw;
        base.xRot += pitch - rear * 0.5F + dead * 0.6F;
        tip.yRot += out * yaw * 0.6F;
        tip.xRot += pitch * 0.5F + dead * 0.5F;
    }

    /**
     * The k-th plate: tapered to its width, its legs in their place in the wave: each planted on the rock and sweeping
     * back as the body goes over it, then lifted and swung forward (see {@link #DUTY}); spread and pressed to the rock as
     * it clings; drawn in, lifted off the rock with its front; kicking as it writhes.
     */
    private void posePlate(SkeinEntity e, float pt, Plate p, int k) {
        p.root().getAllParts().forEach(ModelPart::resetPose);
        float w = width(k), legScale = 1.0F - LEG_SHRINK * k / (PLATES - 1);
        p.shell().xScale = w / p.width();
        p.shell().yScale = 0.75F + 0.25F * w / WIDE;
        float age = e.tickCount + pt, run = e.run(pt), shudder = e.shudder(pt), dead = death(e, pt);
        float writhe = e.writhe(pt), grip = e.grip(pt), up = lifted[k + 1];
        float rest = REST_FRONT + (REST_BACK - REST_FRONT) * k / (PLATES - 1);
        float ripple = e.ripple(pt);
        float twitch = ripple < 0 ? 0.0F : Math.max(0.0F, 1.0F - Math.abs(k - ripple) / 1.5F);
        // how much it steps: not with this plate lifted off the rock (its legs drawn in then)
        float g = run * (1.0F - up);
        float sweep = SWEEP / legScale;
        for (int side = 0; side < 2; side++) {
            float sgn = side == 0 ? 1.0F : -1.0F;
            ModelPart leg = side == 0 ? p.legLeft() : p.legRight(), shin = side == 0 ? p.shinLeft() : p.shinRight();
            float ph = e.legPhase(pt) - k * WAVE_LAG + (side == 0 ? 0.0F : Mth.PI);
            float u = ph / Mth.TWO_PI;
            u -= Mth.floor(u);
            float swing, step;
            if (u < DUTY) {
                // planted: sweeping back at the pace the body goes over it
                swing = sweep * (1.0F - 2.0F * u / DUTY);
                step = 0.0F;
            } else {
                // lifted and swung forward to its next hold
                float v = (u - DUTY) / (1.0F - DUTY);
                swing = -sweep + 2.0F * sweep * smooth(v);
                step = Mth.sin(v * Mth.PI);
            }
            float kick = writhe * Mth.sin(age * 2.3F + k * 1.7F + side * 2.1F);
            float lift = step * STEP_LIFT * g + 0.45F * twitch + 0.15F * shudder * Mth.sin(age * 13.0F + k * 2.0F + side)
                    + 0.6F * dead + 0.9F * up + 0.35F * Math.abs(kick);
            leg.x = sgn * (w / 2.0F - 2.0F);
            leg.y *= legScale;
            leg.xScale = leg.yScale = leg.zScale = legScale;
            leg.yRot = sgn * (rest + swing * g + 0.25F * twitch * Mth.sin(age * 2.0F) + 0.4F * kick
                    + GRIP_SPREAD * grip * (k < PLATES / 2 ? 1.0F : -1.0F));
            leg.zRot -= sgn * lift;
            // clinging, its planted feet pressed to the rock
            leg.zRot += sgn * GRIP_PRESS * grip * (1.0F - step * g) * (1.0F - up);
            shin.zRot += sgn * (1.3F * dead + 0.7F * up);
        }
        if (p == kinds[3]) {
            float sway = Mth.sin(e.sway(pt) - PLATES * SWAY_LAG) * 0.2F * run;
            spurLeft.yRot += sway;
            spurRight.yRot += sway;
        }
    }
}
