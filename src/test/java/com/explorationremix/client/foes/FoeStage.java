package com.explorationremix.client.foes;

import com.explorationremix.client.combat.BladeGrip;

import com.explorationremix.combat.foes.FoeKind;
import com.explorationremix.combat.foes.FoeMove;
import com.explorationremix.creature.body.SoftRaster;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.EndermanModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.PiglinModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.SkeletonModel;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.client.model.WitchModel;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A stage for the foes' poses in the tests (0.29.3): vanilla's models built from their layers, vanilla's own animation
 * of them (as their setupAnim does it, without an entity), a mob's state as a script moves it, and its body posed (the
 * new way or the old) and drawn into world-space quads, as the game's renderer would place them.
 */
final class FoeStage {
    private FoeStage() {}

    // ------------------------------------------------------------------------------------------------ bodies

    /** A kind's model as vanilla builds it, the parts drawn, its texture and its renderer's scale. */
    static final class Body {
        final FoeKind kind;
        final EntityModel<?> model;
        final ModelPart[] drawn;
        final String texture;
        final float scale;

        Body(FoeKind kind, EntityModel<?> model, ModelPart[] drawn, String texture, float scale) {
            this.kind = kind;
            this.model = model;
            this.drawn = drawn != null ? drawn : parts((HumanoidModel<?>) model);
            this.texture = texture;
            this.scale = scale;
            model.young = false;
        }

        ModelPart root() { return model instanceof HierarchicalModel<?> h ? h.root() : null; }

        ModelPart part(String name) {
            if (model instanceof HumanoidModel<?> h) {
                return switch (name) {
                    case "right_arm" -> h.rightArm;
                    case "left_arm" -> h.leftArm;
                    case "right_leg" -> h.rightLeg;
                    case "left_leg" -> h.leftLeg;
                    case "head" -> h.head;
                    default -> h.body;
                };
            }
            return root().getChild(name);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static Body build(FoeKind k) {
        return switch (k) {
            case ZOMBIE -> humanoid(k, new ZombieModel(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 64).bakeRoot()), "zombie/zombie");
            case SKELETON -> humanoid(k, new SkeletonModel(SkeletonModel.createBodyLayer().bakeRoot()), "skeleton/skeleton");
            case WITHER_SKELETON -> new Body(k, new SkeletonModel(SkeletonModel.createBodyLayer().bakeRoot()), null, "skeleton/wither_skeleton", 1.2F);
            case PIGLIN, PIGLIN_BRUTE, ZOMBIFIED_PIGLIN -> humanoid(k, new PiglinModel(LayerDefinition.create(PiglinModel.createMesh(CubeDeformation.NONE), 64, 64).bakeRoot()),
                    k == FoeKind.PIGLIN ? "piglin/piglin" : k == FoeKind.PIGLIN_BRUTE ? "piglin/piglin_brute" : "piglin/zombified_piglin");
            case ENDERMAN -> humanoid(k, new EndermanModel(EndermanModel.createBodyLayer().bakeRoot()), "enderman/enderman");
            case VINDICATOR, PILLAGER -> {
                IllagerModel m = new IllagerModel(IllagerModel.createBodyLayer().bakeRoot());
                yield new Body(k, m, new ModelPart[]{m.root()}, k == FoeKind.VINDICATOR ? "illager/vindicator" : "illager/pillager", 0.9375F);
            }
            case WITCH -> {
                WitchModel m = new WitchModel(WitchModel.createBodyLayer().bakeRoot());
                yield new Body(k, m, new ModelPart[]{m.root()}, "witch", 0.9375F);
            }
            case SPIDER, CAVE_SPIDER -> {
                SpiderModel m = new SpiderModel(SpiderModel.createSpiderBodyLayer().bakeRoot());
                yield new Body(k, m, new ModelPart[]{m.root()}, k == FoeKind.SPIDER ? "spider/spider" : "spider/cave_spider", k == FoeKind.CAVE_SPIDER ? 0.7F : 1.0F);
            }
            case CREEPER -> {
                CreeperModel m = new CreeperModel(CreeperModel.createBodyLayer(CubeDeformation.NONE).bakeRoot());
                yield new Body(k, m, new ModelPart[]{m.root()}, "creeper/creeper", 1.0F);
            }
            case SLIME -> throw new IllegalArgumentException("slimes are not staged");
        };
    }

    private static Body humanoid(FoeKind k, HumanoidModel<?> h, String texture) {
        return new Body(k, h, parts(h), texture, 1.0F);
    }

    /** A humanoid's parts that are drawn: a piglin's outer layer (sleeves, trousers, jerkin) too. */
    private static ModelPart[] parts(HumanoidModel<?> h) {
        if (h instanceof PlayerModel<?> p) {
            return new ModelPart[]{h.head, h.hat, h.body, h.rightArm, h.leftArm, h.rightLeg, h.leftLeg, p.jacket, p.rightSleeve, p.leftSleeve,
                    p.rightPants, p.leftPants};
        }
        return new ModelPart[]{h.head, h.hat, h.body, h.rightArm, h.leftArm, h.rightLeg, h.leftLeg};
    }

    // ------------------------------------------------------------------------------------------------ vanilla's own animation

    /** Vanilla's setupAnim of the mob's model, for what it is doing (an adult, with nothing in its off hand). */
    static void vanilla(Mob m) {
        Body b = m.body;
        FoePoses.Drive d = m.d;
        float pos = d.pos, walk = d.walk, age = m.age, yaw = m.headYaw * Mth.DEG_TO_RAD, pitch = m.headPitch * Mth.DEG_TO_RAD;
        FoeKind body = FoePoses.bodyOf(b.kind);
        switch (body) {
            case ZOMBIE, SKELETON, ENDERMAN, PIGLIN -> {
                HumanoidModel<?> h = (HumanoidModel<?>) b.model;
                boolean bow = body == FoeKind.SKELETON && d.aggressive && d.bow;
                humanoid(h, pos, walk, age, yaw, pitch, bow);
                if (body == FoeKind.ZOMBIE) raisedArms(h.rightArm, h.leftArm, -Mth.PI / (d.aggressive ? 1.5F : 2.25F), age);
                if (body == FoeKind.SKELETON && d.aggressive && !d.bow) raisedArms(h.rightArm, h.leftArm, -Mth.HALF_PI, age);
                if (body == FoeKind.ENDERMAN) enderman(h);
                if (body == FoeKind.PIGLIN && d.aggressive && d.armed != 0) {
                    // its blade up (vanilla's swingWeaponDown, between blows)
                    h.rightArm.zRot = 0.0F;
                    h.leftArm.zRot = 0.0F;
                    h.rightArm.yRot = 0.15707964F;
                    h.leftArm.yRot = -0.15707964F;
                    h.rightArm.xRot = -1.8849558F + Mth.cos(age * 0.09F) * 0.15F;
                    h.leftArm.xRot = Mth.cos(age * 0.19F) * 0.5F;
                    bobArms(h.rightArm, h.leftArm, age);
                }
                if (h instanceof PlayerModel<?> p) {
                    p.leftSleeve.copyFrom(h.leftArm);
                    p.rightSleeve.copyFrom(h.rightArm);
                    p.leftPants.copyFrom(h.leftLeg);
                    p.rightPants.copyFrom(h.rightLeg);
                    p.jacket.copyFrom(h.body);
                }
            }
            case VINDICATOR, PILLAGER -> {
                ModelPart root = b.root(), head = root.getChild("head");
                ModelPart ra = root.getChild("right_arm"), la = root.getChild("left_arm"), rl = root.getChild("right_leg"), ll = root.getChild("left_leg");
                ModelPart arms = root.getChild("arms");
                head.yRot = yaw;
                head.xRot = pitch;
                float c = Mth.cos(pos * 0.6662F), cp = Mth.cos(pos * 0.6662F + Mth.PI);
                ra.xRot = cp * 2.0F * walk * 0.5F;
                ra.yRot = 0.0F;
                ra.zRot = 0.0F;
                la.xRot = c * 2.0F * walk * 0.5F;
                la.yRot = 0.0F;
                la.zRot = 0.0F;
                rl.xRot = c * 1.4F * walk * 0.5F;
                rl.yRot = 0.0F;
                rl.zRot = 0.0F;
                ll.xRot = cp * 1.4F * walk * 0.5F;
                ll.yRot = 0.0F;
                ll.zRot = 0.0F;
                boolean crossed = !d.aggressive;
                if (d.aggressive && b.kind == FoeKind.VINDICATOR) {
                    // its axe up (vanilla's swingWeaponDown, between blows)
                    ra.zRot = 0.0F;
                    la.zRot = 0.0F;
                    ra.yRot = 0.15707964F;
                    la.yRot = -0.15707964F;
                    ra.xRot = -1.8849558F + Mth.cos(age * 0.09F) * 0.15F;
                    la.xRot = Mth.cos(age * 0.19F) * 0.5F;
                    bobArms(ra, la, age);
                } else if (d.aggressive) {
                    // a crossbow held up at its quarry
                    ra.yRot = -0.3F + head.yRot;
                    la.yRot = 0.6F + head.yRot;
                    ra.xRot = -Mth.HALF_PI + head.xRot + 0.1F;
                    la.xRot = -1.5F + head.xRot;
                }
                arms.visible = crossed;
                ra.visible = !crossed;
                la.visible = !crossed;
            }
            case WITCH -> {
                ModelPart root = b.root(), head = root.getChild("head");
                ModelPart rl = root.getChild("right_leg"), ll = root.getChild("left_leg");
                head.yRot = yaw;
                head.xRot = pitch;
                head.zRot = 0.0F;
                rl.xRot = Mth.cos(pos * 0.6662F) * 1.4F * walk * 0.5F;
                ll.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * walk * 0.5F;
                rl.yRot = 0.0F;
                ll.yRot = 0.0F;
            }
            case SPIDER, CAVE_SPIDER -> spider(b.root(), pos, walk, yaw, pitch);
            case CREEPER -> {
                ModelPart root = b.root(), head = root.getChild("head");
                head.yRot = yaw;
                head.xRot = pitch;
                float c = Mth.cos(pos * 0.6662F), cp = Mth.cos(pos * 0.6662F + Mth.PI);
                root.getChild("right_hind_leg").xRot = c * 1.4F * walk;
                root.getChild("left_hind_leg").xRot = cp * 1.4F * walk;
                root.getChild("right_front_leg").xRot = cp * 1.4F * walk;
                root.getChild("left_front_leg").xRot = c * 1.4F * walk;
            }
            default -> {}
        }
    }

    private static void humanoid(HumanoidModel<?> h, float pos, float walk, float age, float yaw, float pitch, boolean bow) {
        h.head.yRot = yaw;
        h.head.xRot = pitch;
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
        if (bow) {
            h.rightArm.yRot = -0.1F + h.head.yRot;
            h.leftArm.yRot = 0.1F + h.head.yRot + 0.4F;
            h.rightArm.xRot = -Mth.HALF_PI + h.head.xRot;
            h.leftArm.xRot = -Mth.HALF_PI + h.head.xRot;
        }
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
    }

    /** A zombie's arms held out at its quarry (and a skeleton's with nothing to shoot with), between blows. */
    private static void raisedArms(ModelPart right, ModelPart left, float x, float age) {
        right.zRot = 0.0F;
        left.zRot = 0.0F;
        right.yRot = -0.1F;
        left.yRot = 0.1F;
        right.xRot = x;
        left.xRot = x;
        bobArms(right, left, age);
    }

    private static void bobArms(ModelPart right, ModelPart left, float age) {
        right.zRot += Mth.cos(age * 0.09F) * 0.05F + 0.05F;
        left.zRot -= Mth.cos(age * 0.09F) * 0.05F + 0.05F;
        right.xRot += Mth.sin(age * 0.067F) * 0.05F;
        left.xRot -= Mth.sin(age * 0.067F) * 0.05F;
    }

    private static void enderman(HumanoidModel<?> h) {
        h.head.visible = true;
        h.body.xRot = 0.0F;
        h.body.y = -14.0F;
        h.body.z = -0.0F;
        h.rightArm.xRot *= 0.5F;
        h.leftArm.xRot *= 0.5F;
        h.rightLeg.xRot *= 0.5F;
        h.leftLeg.xRot *= 0.5F;
        for (ModelPart p : new ModelPart[]{h.rightArm, h.leftArm, h.rightLeg, h.leftLeg}) p.xRot = Mth.clamp(p.xRot, -0.4F, 0.4F);
        h.rightArm.z = 0.0F;
        h.leftArm.z = 0.0F;
        h.rightLeg.z = 0.0F;
        h.leftLeg.z = 0.0F;
        h.rightLeg.y = -5.0F;
        h.leftLeg.y = -5.0F;
        h.head.z = -0.0F;
        h.head.y = -13.0F;
        h.hat.copyFrom(h.head);
        h.rightArm.setPos(-5.0F, -12.0F, 0.0F);
        h.leftArm.setPos(5.0F, -12.0F, 0.0F);
    }

    private static void spider(ModelPart root, float pos, float walk, float yaw, float pitch) {
        ModelPart head = root.getChild("head");
        head.yRot = yaw;
        head.xRot = pitch;
        ModelPart rh = root.getChild("right_hind_leg"), lh = root.getChild("left_hind_leg");
        ModelPart rmh = root.getChild("right_middle_hind_leg"), lmh = root.getChild("left_middle_hind_leg");
        ModelPart rmf = root.getChild("right_middle_front_leg"), lmf = root.getChild("left_middle_front_leg");
        ModelPart rf = root.getChild("right_front_leg"), lf = root.getChild("left_front_leg");
        float q = Mth.PI / 4.0F;
        rh.zRot = -q;
        lh.zRot = q;
        rmh.zRot = -0.58119464F;
        lmh.zRot = 0.58119464F;
        rmf.zRot = -0.58119464F;
        lmf.zRot = 0.58119464F;
        rf.zRot = -q;
        lf.zRot = q;
        rh.yRot = q;
        lh.yRot = -q;
        rmh.yRot = 0.3926991F;
        lmh.yRot = -0.3926991F;
        rmf.yRot = -0.3926991F;
        lmf.yRot = 0.3926991F;
        rf.yRot = -q;
        lf.yRot = q;
        float a = pos * 0.6662F;
        float f3 = -(Mth.cos(a * 2.0F) * 0.4F) * walk;
        float f4 = -(Mth.cos(a * 2.0F + Mth.PI) * 0.4F) * walk;
        float f5 = -(Mth.cos(a * 2.0F + Mth.HALF_PI) * 0.4F) * walk;
        float f6 = -(Mth.cos(a * 2.0F + Mth.PI * 1.5F) * 0.4F) * walk;
        float f7 = Math.abs(Mth.sin(a) * 0.4F) * walk;
        float f8 = Math.abs(Mth.sin(a + Mth.PI) * 0.4F) * walk;
        float f9 = Math.abs(Mth.sin(a + Mth.HALF_PI) * 0.4F) * walk;
        float f10 = Math.abs(Mth.sin(a + Mth.PI * 1.5F) * 0.4F) * walk;
        rh.yRot += f3;
        lh.yRot += -f3;
        rmh.yRot += f4;
        lmh.yRot += -f4;
        rmf.yRot += f5;
        lmf.yRot += -f5;
        rf.yRot += f6;
        lf.yRot += -f6;
        rh.zRot += f7;
        lh.zRot += -f7;
        rmh.zRot += f8;
        lmh.zRot += -f8;
        rmf.zRot += f9;
        lmf.zRot += -f9;
        rf.zRot += f10;
        lf.zRot += -f10;
    }

    // ------------------------------------------------------------------------------------------------ a mob on the stage

    /** One mob: its model, what it is doing, where it is, and its poses' state (new or old). */
    static final class Mob {
        final Body body;
        final boolean old;
        final FoeMotion motion;
        /** What it is doing: the new poses read the motion's own drive; the old ones a drive of their own. */
        final FoePoses.Drive d;
        double x, y, z;
        /** Its body's turn (degrees; 0 faces +z), its head's turn from its body and pitch (degrees). */
        float yaw, headYaw, headPitch;
        float age;

        Mob(FoeKind k, long seed, boolean old) {
            this.body = build(k);
            this.old = old;
            this.motion = new FoeMotion(new FoeMotion.Traits(FoeMotion.Traits.mix(seed)));
            this.d = old ? new FoePoses.Drive() : motion.d;
            d.kind = FoePoses.bodyOf(k);
            d.hipPx = FoePoses.hipPx(d.kind);
            d.legPx = FoePoses.legPx(d.kind);
            d.footPx = FoePoses.footPx(d.kind);
            d.px = body.scale / 16.0F;
        }

        /** Where its model's parts hang from, as last posed (world space). */
        PoseStack ps;

        /** Posed for now (vanilla's animation, then the poses) and drawn into {@code out} (world space), if given. */
        void draw(Mesh out) {
            PoseStack ps = this.ps = new PoseStack();
            ps.translate(x, y, z);
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
            if (old) OldPoses.body(d, ps);
            else FoePoses.bodyFrame(motion, ps);
            ps.scale(-1.0F, -1.0F, 1.0F);
            if (body.scale != 1.0F) ps.scale(body.scale, body.scale, body.scale);
            ps.translate(0.0F, -1.501F, 0.0F);
            vanilla(this);
            if (old) OldPoses.parts(d, body.model);
            else FoePoses.partsFrame(body.model, motion);
            if (out == null) return;
            for (ModelPart p : body.drawn) p.render(ps, out, 0xF000F0, 0);
        }
    }

    // ------------------------------------------------------------------------------------------------ scripts

    /** Puts {@code d} in its move at {@code t}: started at {@code start}, its phases as long as given (a 0 strike skipped). */
    static boolean move(FoePoses.Drive d, float t, float start, FoeMove mv, int windup, int strike, int recover) {
        float e = t - start;
        if (e < 0.0F) return false;
        if (e < windup) return set(d, mv, FoeMove.Phase.WINDUP, e, windup);
        e -= windup;
        if (strike > 0) {
            if (e < strike) return set(d, mv, FoeMove.Phase.STRIKE, e, strike);
            e -= strike;
        }
        if (e < recover) return set(d, mv, FoeMove.Phase.RECOVER, e, recover);
        return false;
    }

    private static boolean set(FoePoses.Drive d, FoeMove mv, FoeMove.Phase ph, float el, int len) {
        d.move = mv;
        d.phase = ph;
        d.el = el;
        d.len = len;
        return true;
    }

    static void idle(FoePoses.Drive d) {
        d.move = FoeMove.NONE;
        d.phase = FoeMove.Phase.IDLE;
        d.el = 0.0F;
        d.len = 1.0F;
    }

    /** Copies what a mob is doing from one drive to another (the old poses' and the new's). */
    static void copy(FoePoses.Drive from, FoePoses.Drive to) {
        to.kind = from.kind;
        to.now = from.now;
        to.move = from.move;
        to.phase = from.phase;
        to.el = from.el;
        to.len = from.len;
        to.held = from.held;
        to.walk = from.walk;
        to.pos = from.pos;
        to.ground = from.ground;
        to.water = from.water;
        to.riding = from.riding;
        to.dead = from.dead;
        to.aggressive = from.aggressive;
        to.bow = from.bow;
        to.using = from.using;
        to.leftHanded = from.leftHanded;
        to.hurt = from.hurt;
        to.hurtTime = from.hurtTime;
        to.hitFront = from.hitFront;
        to.hitSide = from.hitSide;
        to.hitKnown = from.hitKnown;
        to.reel = from.reel;
        to.swell = from.swell;
        to.hipPx = from.hipPx;
        to.legPx = from.legPx;
        to.footPx = from.footPx;
        to.px = from.px;
        to.id = from.id;
        to.armed = from.armed;
        to.guardFlick = from.guardFlick;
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

    /** The lowest point of a part as it was last posed (world y), drawn on its own. */
    static float lowest(Mob mob, ModelPart p) {
        Mesh m = new Mesh();
        p.render(mob.ps, m, 0xF000F0, 0);
        return m.lowest();
    }

    /**
     * An item held in a hand, placed as vanilla's ItemInHandLayer and a handheld item's third-person transform place it
     * (item/handheld: turned 0, -90 and 55 degrees, 4 px out of the fist, at 0.85): its sprite a pixel deep, each pixel
     * a box of its own colour, in the hand of {@code arm} as last posed.
     */
    static void held(Mob mob, ModelPart arm, boolean left, SoftRaster.Tex sprite, Mesh out) { held(mob, arm, left, sprite, out, new float[3]); }

    /**
     * The same, the item turned in the fist as ItemInHandLayerMixin turns a swinging blade ({@code grip}: wrist, turn and
     * roll, radians; BladeGrip). Either hand's item is placed alike: vanilla mirrors the left hand's transform
     * (item/handheld's thirdperson_lefthand, 0, 90, -55) back to the right's as it applies it.
     */
    static void held(Mob mob, ModelPart arm, boolean left, SoftRaster.Tex sprite, Mesh out, float[] grip) {
        PoseStack ps = mob.ps;
        ps.pushPose();
        arm.translateAndRotate(ps);
        ps.mulPose(Axis.XP.rotationDegrees(-90.0F));
        ps.mulPose(Axis.YP.rotationDegrees(180.0F));
        ps.translate((left ? -1.0F : 1.0F) / 16.0F, 0.125F, -0.625F);
        BladeGrip.apply(ps, grip[0], grip[1], grip[2]);
        ps.translate(0.0F, 4.0F / 16.0F, 0.5F / 16.0F);
        ps.mulPose(new Quaternionf().rotationXYZ(0.0F, -90.0F * Mth.DEG_TO_RAD, 55.0F * Mth.DEG_TO_RAD));
        ps.scale(0.85F, 0.85F, 0.85F);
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

    /** A box's six faces, through {@code m}. */
    private static void box(Matrix4f m, Matrix3f nm, Mesh out, float x0, float y0, float z0, float x1, float y1, float z1) {
        float[][] c = new float[8][];
        for (int i = 0; i < 8; i++) {
            Vector3f p = m.transformPosition(new Vector3f((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1));
            c[i] = new float[]{p.x, p.y, p.z};
        }
        // each face by its corners (bit 1: x1, 2: y1, 4: z1), around, and its normal
        int[][] faces = {{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
        float[][] normals = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
        for (int f = 0; f < 6; f++) {
            Vector3f n = nm.transform(new Vector3f(normals[f][0], normals[f][1], normals[f][2])).normalize();
            for (int k : faces[f]) out.vertex(c[k][0], c[k][1], c[k][2], 1.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0, 0xF000F0, n.x, n.y, n.z);
        }
    }

    /** The middle of a part's corners as it was last posed (world x, y, z). */
    static double[] centre(Mob mob, ModelPart p) {
        Mesh m = new Mesh();
        p.render(mob.ps, m, 0xF000F0, 0);
        double[] c = new double[3];
        int n = 0;
        for (float[] q : m.quads)
            for (int i = 0; i < 4; i++, n++)
                for (int a = 0; a < 3; a++) c[a] += q[i * 5 + a];
        for (int a = 0; a < 3; a++) c[a] /= Math.max(1, n);
        return c;
    }
}
