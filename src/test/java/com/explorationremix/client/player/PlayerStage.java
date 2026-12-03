package com.explorationremix.client.player;

import com.explorationremix.creature.body.SoftRaster;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A stage for players' moves in the tests (2026-12-03): vanilla's player model built from its layer, vanilla's own
 * animation of it (as its setupAnim does it, without an entity), and the body posed by {@link PlayerMotion} (or left as
 * vanilla has it) and drawn into world-space quads, as the game's player renderer places them.
 */
final class PlayerStage {
    private PlayerStage() {}

    /** One player: their model, what they are doing, where they are, and whether the new moves are on them. */
    static final class Actor {
        final PlayerModel<?> model = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot(), false);
        final PlayerMotion.Motion motion = new PlayerMotion.Motion();
        /** Drawn as vanilla has it (none of the new moves). */
        final boolean vanilla;
        double x, y, z;
        /** Its body's turn (degrees; 0 faces +z), its head's turn from its body and its pitch (degrees, down positive). */
        float yaw, headYaw, headPitch;
        /** Vanilla's walk (0 to 1) and stride. */
        float walk, pos;
        /** Something held in its right hand (vanilla's ITEM pose). */
        boolean holdRight;
        /** Vanilla's swing of the arm (0 to 1 through it; 0 none). */
        float attack;
        /** Whether PlayerMotion moves it (a vanilla actor never). */
        boolean motionOn = true;
        /** Posed after vanilla's own animation and before the moves (a swing as 0.36.4 posed it), or null. */
        java.util.function.Consumer<PlayerModel<?>> setup;
        /** Where its parts hang from, as last posed (world space). */
        PoseStack ps;

        Actor(boolean vanilla, long seed) {
            this.vanilla = vanilla;
            motion.d.seed = seed;
            model.young = false;
        }

        PlayerMotion.Drive d() { return motion.d; }

        ModelPart[] parts() {
            PlayerModel<?> h = model;
            return new ModelPart[]{h.head, h.hat, h.body, h.rightArm, h.leftArm, h.rightLeg, h.leftLeg, h.jacket, h.rightSleeve, h.leftSleeve,
                    h.rightPants, h.leftPants};
        }

        /** Posed for now (vanilla's animation, then the moves) and drawn into {@code out} (world space), if given. */
        void draw(Mesh out, float age) {
            PoseStack ps = this.ps = new PoseStack();
            ps.translate(x, y, z);
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
            if (!vanilla && motionOn) PlayerMotion.bodyFrame(motion, ps);
            ps.scale(-1.0F, -1.0F, 1.0F);
            ps.scale(0.9375F, 0.9375F, 0.9375F);
            ps.translate(0.0F, -1.501F, 0.0F);
            vanilla(model, this, age);
            if (setup != null) setup.accept(model);
            if (!vanilla && motionOn) PlayerMotion.partsFrame(model, motion);
            if (out == null) return;
            for (ModelPart p : parts()) p.render(ps, out, 0xF000F0, 0);
        }
    }

    /** Vanilla's setupAnim of a player's model for what they do (standing up, nothing in the off hand). */
    static void vanilla(HumanoidModel<?> h, Actor a, float age) {
        float pos = a.pos, walk = a.walk;
        h.head.yRot = a.headYaw * Mth.DEG_TO_RAD;
        h.head.xRot = a.headPitch * Mth.DEG_TO_RAD;
        h.body.yRot = 0.0F;
        h.rightArm.z = 0.0F;
        h.rightArm.x = -5.0F;
        h.leftArm.z = 0.0F;
        h.leftArm.x = 5.0F;
        h.rightArm.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 2.0F * walk * 0.5F;
        h.leftArm.xRot = Mth.cos(pos * 0.6662F) * 2.0F * walk * 0.5F;
        h.rightArm.zRot = 0.0F;
        h.leftArm.zRot = 0.0F;
        h.rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * walk;
        h.leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * walk;
        h.rightLeg.yRot = 0.005F;
        h.leftLeg.yRot = -0.005F;
        h.rightLeg.zRot = 0.005F;
        h.leftLeg.zRot = -0.005F;
        h.rightArm.yRot = 0.0F;
        h.leftArm.yRot = 0.0F;
        h.rightArmPose = a.holdRight ? HumanoidModel.ArmPose.ITEM : HumanoidModel.ArmPose.EMPTY;
        h.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        if (a.holdRight) {
            h.rightArm.xRot = h.rightArm.xRot * 0.5F - Mth.PI / 10.0F;
            h.rightArm.yRot = 0.0F;
        }
        h.attackTime = a.attack;
        if (a.attack > 0.0F) {
            // vanilla's setupAttackAnimation (a right-handed player)
            ModelPart arm = h.rightArm;
            float f = a.attack;
            h.body.yRot = Mth.sin(Mth.sqrt(f) * Mth.TWO_PI) * 0.2F;
            h.rightArm.z = Mth.sin(h.body.yRot) * 5.0F;
            h.rightArm.x = -Mth.cos(h.body.yRot) * 5.0F;
            h.leftArm.z = -Mth.sin(h.body.yRot) * 5.0F;
            h.leftArm.x = Mth.cos(h.body.yRot) * 5.0F;
            h.rightArm.yRot += h.body.yRot;
            h.leftArm.yRot += h.body.yRot;
            h.leftArm.xRot += h.body.yRot;
            f = 1.0F - a.attack;
            f *= f;
            f *= f;
            f = 1.0F - f;
            float f1 = Mth.sin(f * Mth.PI);
            float f2 = Mth.sin(a.attack * Mth.PI) * -(h.head.xRot - 0.7F) * 0.75F;
            arm.xRot -= f1 * 1.2F + f2;
            arm.yRot += h.body.yRot * 2.0F;
            arm.zRot += Mth.sin(a.attack * Mth.PI) * -0.4F;
        }
        h.crouching = false;
        h.body.xRot = 0.0F;
        h.rightLeg.z = 0.1F;
        h.leftLeg.z = 0.1F;
        h.rightLeg.y = 12.0F;
        h.leftLeg.y = 12.0F;
        h.head.y = 0.0F;
        h.body.y = 0.0F;
        h.leftArm.y = 2.0F;
        h.rightArm.y = 2.0F;
        h.rightArm.zRot += Mth.cos(age * 0.09F) * 0.05F + 0.05F;
        h.rightArm.xRot += Mth.sin(age * 0.067F) * 0.05F;
        h.leftArm.zRot -= Mth.cos(age * 0.09F) * 0.05F + 0.05F;
        h.leftArm.xRot -= Mth.sin(age * 0.067F) * 0.05F;
        h.hat.copyFrom(h.head);
        if (h instanceof PlayerModel<?> p) {
            p.leftSleeve.copyFrom(h.leftArm);
            p.rightSleeve.copyFrom(h.rightArm);
            p.leftPants.copyFrom(h.leftLeg);
            p.rightPants.copyFrom(h.rightLeg);
            p.jacket.copyFrom(h.body);
        }
    }

    // ------------------------------------------------------------------------------------------------ drawing

    /** The quads a body is drawn with (world space): four corners (x, y, z, u, v), then the face's normal and its colour (0: textured). */
    static final class Mesh implements VertexConsumer {
        final List<float[]> quads = new ArrayList<>();
        private final float[] cur = new float[24];
        private int n;
        /** The colour of what is drawn next (0: its texture). */
        int flat;

        void clear() {
            quads.clear();
            n = 0;
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            cur[n * 5] = x;
            cur[n * 5 + 1] = y;
            cur[n * 5 + 2] = z;
            cur[n * 5 + 3] = u;
            cur[n * 5 + 4] = v;
            if (++n == 4) {
                cur[20] = nx;
                cur[21] = ny;
                cur[22] = nz;
                cur[23] = Float.intBitsToFloat(flat);
                quads.add(cur.clone());
                n = 0;
            }
        }

        /** The lowest point drawn (world y). */
        float lowest() {
            float lo = Float.MAX_VALUE;
            for (float[] q : quads) for (int i = 0; i < 4; i++) lo = Math.min(lo, q[i * 5 + 1]);
            return lo;
        }

        /** The middle of the corners drawn (world x, y, z). */
        double[] centre() {
            double[] c = new double[3];
            int k = 0;
            for (float[] q : quads)
                for (int i = 0; i < 4; i++, k++)
                    for (int a = 0; a < 3; a++) c[a] += q[i * 5 + a];
            for (int a = 0; a < 3; a++) c[a] /= Math.max(1, k);
            return c;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }

    /** Part {@code p} as last posed, drawn on its own. */
    static Mesh drawn(Actor a, ModelPart p) {
        Mesh m = new Mesh();
        p.render(a.ps, m, 0xF000F0, 0);
        return m;
    }

    /** Where a point of part {@code p} (model pixels in the part's own frame) is as last posed (world x, y, z). */
    static Vector3f at(Actor a, ModelPart p, float x, float y, float z) {
        a.ps.pushPose();
        p.translateAndRotate(a.ps);
        Vector3f v = a.ps.last().pose().transformPosition(new Vector3f(x / 16.0F, y / 16.0F, z / 16.0F));
        a.ps.popPose();
        return v;
    }

    /**
     * A flat item held in a hand (food, a bottle), placed as vanilla's ItemInHandLayer and item/generated's
     * third-person transform place it (3 px up, 1 px out, at 0.55): its sprite a pixel deep, each pixel a box of its own
     * colour, in the hand of {@code arm} as last posed.
     */
    static void held(Actor a, ModelPart arm, boolean left, SoftRaster.Tex sprite, Mesh out) {
        PoseStack ps = a.ps;
        ps.pushPose();
        arm.translateAndRotate(ps);
        ps.mulPose(Axis.XP.rotationDegrees(-90.0F));
        ps.mulPose(Axis.YP.rotationDegrees(180.0F));
        ps.translate((left ? -1.0F : 1.0F) / 16.0F, 0.125F, -0.625F);
        ps.translate(0.0F, 3.0F / 16.0F, 1.0F / 16.0F);
        ps.scale(0.55F, 0.55F, 0.55F);
        ps.translate(-0.5F, -0.5F, -0.5F);
        Matrix4f m = ps.last().pose();
        Matrix3f nm = ps.last().normal();
        int w = sprite.tw(), h = sprite.th();
        for (int v = 0; v < h; v++)
            for (int u = 0; u < w; u++) {
                int c = sprite.argb()[v * w + u];
                if ((c >>> 24) < 128) continue;
                out.flat = c | 0xFF000000;
                box(m, nm, out, u / (float) w, (h - 1 - v) / (float) h, 7.5F / 16.0F, (u + 1) / (float) w, (h - v) / (float) h, 8.5F / 16.0F);
            }
        out.flat = 0;
        ps.popPose();
    }

    /**
     * A handheld item (a sword, an axe, a tool, a stick) in a hand, placed as vanilla's ItemInHandLayer and item/handheld's
     * third-person transform place it (turned 0, -90 and 55 degrees, 4 px out of the fist, at 0.85), turned in the fist
     * as ItemInHandLayerMixin turns a swinging blade ({@code grip}: wrist, turn and roll, radians; BladeGrip): its sprite
     * a pixel deep, each pixel a box of its own colour, in the hand of {@code arm} as last posed.
     */
    static void handheld(Actor a, ModelPart arm, boolean left, SoftRaster.Tex sprite, Mesh out, float[] grip) {
        PoseStack ps = a.ps;
        ps.pushPose();
        handFrame(ps, arm, left, grip);
        Matrix4f m = ps.last().pose();
        Matrix3f nm = ps.last().normal();
        int w = sprite.tw(), h = sprite.th();
        for (int v = 0; v < h; v++)
            for (int u = 0; u < w; u++) {
                int c = sprite.argb()[v * w + u];
                if ((c >>> 24) < 128) continue;
                out.flat = c | 0xFF000000;
                box(m, nm, out, u / (float) w, (h - 1 - v) / (float) h, 7.5F / 16.0F, (u + 1) / (float) w, (h - v) / (float) h, 8.5F / 16.0F);
            }
        out.flat = 0;
        ps.popPose();
    }

    /** Into a handheld item's own frame (its sprite from 0 to 1 in x and y, its flat at z 0.5). */
    private static void handFrame(PoseStack ps, ModelPart arm, boolean left, float[] grip) {
        arm.translateAndRotate(ps);
        ps.mulPose(Axis.XP.rotationDegrees(-90.0F));
        ps.mulPose(Axis.YP.rotationDegrees(180.0F));
        ps.translate((left ? -1.0F : 1.0F) / 16.0F, 0.125F, -0.625F);
        com.explorationremix.client.combat.BladeGrip.apply(ps, grip[0], grip[1], grip[2]);
        ps.translate(0.0F, 4.0F / 16.0F, 0.5F / 16.0F);
        ps.mulPose(new org.joml.Quaternionf().rotationXYZ(0.0F, -90.0F * Mth.DEG_TO_RAD, 55.0F * Mth.DEG_TO_RAD));
        ps.scale(0.85F, 0.85F, 0.85F);
        ps.translate(-0.5F, -0.5F, -0.5F);
    }

    /**
     * A handheld blade as last posed (world): the middle of its handle (the sprite's pixel 3, 11), its tip (pixel 14, 1),
     * and the normal of its flat.
     */
    static Vector3f[] blade(Actor a, ModelPart arm, boolean left, float[] grip) {
        PoseStack ps = a.ps;
        ps.pushPose();
        handFrame(ps, arm, left, grip);
        Matrix4f m = ps.last().pose();
        Vector3f handle = m.transformPosition(new Vector3f(3.5F / 16.0F, 4.5F / 16.0F, 0.5F));
        Vector3f tip = m.transformPosition(new Vector3f(14.5F / 16.0F, 14.5F / 16.0F, 0.5F));
        Vector3f flat = m.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).normalize();
        ps.popPose();
        return new Vector3f[]{handle, tip, flat};
    }

    /** A box's six faces, through {@code m}. */
    private static void box(Matrix4f m, Matrix3f nm, Mesh out, float x0, float y0, float z0, float x1, float y1, float z1) {
        float[][] c = new float[8][];
        for (int i = 0; i < 8; i++) {
            Vector3f p = m.transformPosition(new Vector3f((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1));
            c[i] = new float[]{p.x, p.y, p.z};
        }
        int[][] faces = {{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
        float[][] normals = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
        for (int f = 0; f < 6; f++) {
            Vector3f n = nm.transform(new Vector3f(normals[f][0], normals[f][1], normals[f][2])).normalize();
            for (int k : faces[f]) out.vertex(c[k][0], c[k][1], c[k][2], 1.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0, 0xF000F0, n.x, n.y, n.z);
        }
    }
}
