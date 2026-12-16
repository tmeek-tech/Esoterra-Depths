package com.explorationremix.client.ragdoll;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.AllayModel;
import net.minecraft.client.model.AxolotlModel;
import net.minecraft.client.model.BeeModel;
import net.minecraft.client.model.CamelModel;
import net.minecraft.client.model.CatModel;
import net.minecraft.client.model.ChestedHorseModel;
import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.CodModel;
import net.minecraft.client.model.CowModel;
import net.minecraft.client.model.DolphinModel;
import net.minecraft.client.model.FoxModel;
import net.minecraft.client.model.FrogModel;
import net.minecraft.client.model.GoatModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.LavaSlimeModel;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.model.OcelotModel;
import net.minecraft.client.model.PandaModel;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.PolarBearModel;
import net.minecraft.client.model.PufferfishBigModel;
import net.minecraft.client.model.RabbitModel;
import net.minecraft.client.model.SalmonModel;
import net.minecraft.client.model.SheepFurModel;
import net.minecraft.client.model.SheepModel;
import net.minecraft.client.model.SlimeModel;
import net.minecraft.client.model.SnifferModel;
import net.minecraft.client.model.SnowGolemModel;
import net.minecraft.client.model.SquidModel;
import net.minecraft.client.model.StriderModel;
import net.minecraft.client.model.TadpoleModel;
import net.minecraft.client.model.TropicalFishModelA;
import net.minecraft.client.model.TurtleModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.BlazeModel;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.DrownedModel;
import net.minecraft.client.model.EndermanModel;
import net.minecraft.client.model.EndermiteModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.GhastModel;
import net.minecraft.client.model.GuardianModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HoglinModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.PhantomModel;
import net.minecraft.client.model.PiglinModel;
import net.minecraft.client.model.RavagerModel;
import net.minecraft.client.model.SilverfishModel;
import net.minecraft.client.model.SkeletonModel;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.WardenModel;
import net.minecraft.client.model.WitchModel;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A stage for the ragdolls in the tests (0.32.x): vanilla's mob models built from their layers (monsters posed as vanilla
 * would have them mid-fight, animals in their own rest pose, walking), taken apart the way the game does it ({@link Snap}, {@link RagRig}), a world of blocks for
 * them to fall on, and their bodies put back together into world-space quads for the clips.
 */
final class RagStage {
    private RagStage() {}

    enum Kind {
        ZOMBIE("zombie/zombie", 1.0F), SKELETON("skeleton/skeleton", 1.0F), ENDERMAN("enderman/enderman", 1.0F), PIGLIN("piglin/piglin", 1.0F),
        DROWNED("zombie/drowned", 1.0F), VINDICATOR("illager/vindicator", 0.9375F), WITCH("witch", 0.9375F), SPIDER("spider/spider", 1.0F),
        CAVE_SPIDER("spider/cave_spider", 0.7F), CREEPER("creeper/creeper", 1.0F), GHAST("ghast/ghast", 4.5F), BLAZE("blaze", 1.0F),
        GUARDIAN("guardian", 1.0F), ELDER_GUARDIAN("guardian_elder", 2.35F), PHANTOM("phantom", 1.0F), SILVERFISH("silverfish", 1.0F),
        ENDERMITE("endermite", 1.0F), VEX("illager/vex", 1.0F), RAVAGER("illager/ravager", 1.0F), HOGLIN("hoglin/hoglin", 1.0F),
        WARDEN("warden/warden", 1.0F),
        // every other mob: animals, villagers, golems and fish
        COW("cow/cow", 1.0F), MOOSHROOM("cow/red_mooshroom", 1.0F), PIG("pig/pig", 1.0F), SHEEP("sheep/sheep", 1.0F, "sheep/sheep_fur"),
        CHICKEN("chicken", 1.0F), HORSE("horse/horse_brown", 1.1F), DONKEY("horse/donkey", 0.87F), WOLF("wolf/wolf", 1.0F),
        FOX("fox/fox", 1.0F), CAT("cat/tabby", 0.8F), RABBIT("rabbit/brown", 1.0F), LLAMA("llama/creamy", 1.0F),
        GOAT("goat/goat", 1.0F), PANDA("panda/panda", 1.0F), POLAR_BEAR("bear/polarbear", 1.2F), TURTLE("turtle/big_sea_turtle", 1.0F),
        CAMEL("camel/camel", 1.0F), SNIFFER("sniffer/sniffer", 1.0F), STRIDER("strider/strider", 1.0F),
        IRON_GOLEM("iron_golem/iron_golem", 1.0F), SNOW_GOLEM("snow_golem", 1.0F), VILLAGER("villager/villager", 0.9375F),
        ALLAY("allay/allay", 1.0F), BEE("bee/bee", 1.0F), PARROT("parrot/parrot_red_blue", 1.0F), AXOLOTL("axolotl/axolotl_lucy", 1.0F),
        FROG("frog/temperate_frog", 1.0F), TADPOLE("tadpole/tadpole", 1.0F), SQUID("squid/squid", 1.0F), DOLPHIN("dolphin", 1.0F),
        COD("fish/cod", 1.0F), SALMON("fish/salmon", 1.0F), PUFFERFISH("fish/pufferfish", 1.0F), TROPICAL_FISH("fish/tropical_a", 1.0F),
        SLIME("slime/slime", 1.0F, "slime/slime"), MAGMA_CUBE("slime/magmacube", 1.0F);

        final String texture;
        final float scale;
        /** The texture of a second model drawn over it (a sheep's wool, a slime's skin), or null. */
        final String layer;

        Kind(String texture, float scale) {
            this(texture, scale, null);
        }

        Kind(String texture, float scale, String layer) {
            this.texture = texture;
            this.scale = scale;
            this.layer = layer;
        }

        /** One of the monsters the first build took apart (the rest are animals, villagers, golems and fish). */
        boolean monster() { return ordinal() <= WARDEN.ordinal(); }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static EntityModel<?> model(Kind k) {
        return switch (k) {
            case ZOMBIE -> new ZombieModel(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 64).bakeRoot());
            case SKELETON -> new SkeletonModel(SkeletonModel.createBodyLayer().bakeRoot());
            case ENDERMAN -> new EndermanModel(EndermanModel.createBodyLayer().bakeRoot());
            case PIGLIN -> new PiglinModel(LayerDefinition.create(PiglinModel.createMesh(CubeDeformation.NONE), 64, 64).bakeRoot());
            case DROWNED -> new DrownedModel(DrownedModel.createBodyLayer(CubeDeformation.NONE).bakeRoot());
            case VINDICATOR -> new IllagerModel(IllagerModel.createBodyLayer().bakeRoot());
            case WITCH -> new WitchModel(WitchModel.createBodyLayer().bakeRoot());
            case SPIDER, CAVE_SPIDER -> new SpiderModel(SpiderModel.createSpiderBodyLayer().bakeRoot());
            case CREEPER -> new CreeperModel(CreeperModel.createBodyLayer(CubeDeformation.NONE).bakeRoot());
            case GHAST -> new GhastModel(GhastModel.createBodyLayer().bakeRoot());
            case BLAZE -> new BlazeModel(BlazeModel.createBodyLayer().bakeRoot());
            case GUARDIAN, ELDER_GUARDIAN -> new GuardianModel(GuardianModel.createBodyLayer().bakeRoot());
            case PHANTOM -> new PhantomModel(PhantomModel.createBodyLayer().bakeRoot());
            case SILVERFISH -> new SilverfishModel(SilverfishModel.createBodyLayer().bakeRoot());
            case ENDERMITE -> new EndermiteModel(EndermiteModel.createBodyLayer().bakeRoot());
            case VEX -> new VexModel(VexModel.createBodyLayer().bakeRoot());
            case RAVAGER -> new RavagerModel(RavagerModel.createBodyLayer().bakeRoot());
            case HOGLIN -> new HoglinModel(HoglinModel.createBodyLayer().bakeRoot());
            case WARDEN -> new WardenModel(WardenModel.createBodyLayer().bakeRoot());
            case COW, MOOSHROOM -> new CowModel(CowModel.createBodyLayer().bakeRoot());
            case PIG -> new PigModel(PigModel.createBodyLayer(CubeDeformation.NONE).bakeRoot());
            case SHEEP -> new SheepModel(SheepModel.createBodyLayer().bakeRoot());
            case CHICKEN -> new ChickenModel(ChickenModel.createBodyLayer().bakeRoot());
            case HORSE -> new HorseModel(LayerDefinition.create(HorseModel.createBodyMesh(CubeDeformation.NONE), 64, 64).bakeRoot());
            case DONKEY -> new ChestedHorseModel(ChestedHorseModel.createBodyLayer().bakeRoot());
            case WOLF -> new WolfModel(WolfModel.createBodyLayer().bakeRoot());
            case FOX -> new FoxModel(FoxModel.createBodyLayer().bakeRoot());
            case CAT -> new CatModel(LayerDefinition.create(OcelotModel.createBodyMesh(CubeDeformation.NONE), 64, 32).bakeRoot());
            case RABBIT -> new RabbitModel(RabbitModel.createBodyLayer().bakeRoot());
            case LLAMA -> new LlamaModel(LlamaModel.createBodyLayer(CubeDeformation.NONE).bakeRoot());
            case GOAT -> new GoatModel(GoatModel.createBodyLayer().bakeRoot());
            case PANDA -> new PandaModel(PandaModel.createBodyLayer().bakeRoot());
            case POLAR_BEAR -> new PolarBearModel(PolarBearModel.createBodyLayer().bakeRoot());
            case TURTLE -> new TurtleModel(TurtleModel.createBodyLayer().bakeRoot());
            case CAMEL -> new CamelModel(CamelModel.createBodyLayer().bakeRoot());
            case SNIFFER -> new SnifferModel(SnifferModel.createBodyLayer().bakeRoot());
            case STRIDER -> new StriderModel(StriderModel.createBodyLayer().bakeRoot());
            case IRON_GOLEM -> new IronGolemModel(IronGolemModel.createBodyLayer().bakeRoot());
            case SNOW_GOLEM -> new SnowGolemModel(SnowGolemModel.createBodyLayer().bakeRoot());
            case VILLAGER -> new VillagerModel(LayerDefinition.create(VillagerModel.createBodyModel(), 64, 64).bakeRoot());
            case ALLAY -> new AllayModel(AllayModel.createBodyLayer().bakeRoot());
            case BEE -> new BeeModel(BeeModel.createBodyLayer().bakeRoot());
            case PARROT -> new ParrotModel(ParrotModel.createBodyLayer().bakeRoot());
            case AXOLOTL -> new AxolotlModel(AxolotlModel.createBodyLayer().bakeRoot());
            case FROG -> new FrogModel(FrogModel.createBodyLayer().bakeRoot());
            case TADPOLE -> new TadpoleModel(TadpoleModel.createBodyLayer().bakeRoot());
            case SQUID -> new SquidModel(SquidModel.createBodyLayer().bakeRoot());
            case DOLPHIN -> new DolphinModel(DolphinModel.createBodyLayer().bakeRoot());
            case COD -> new CodModel(CodModel.createBodyLayer().bakeRoot());
            case SALMON -> new SalmonModel(SalmonModel.createBodyLayer().bakeRoot());
            case PUFFERFISH -> new PufferfishBigModel(PufferfishBigModel.createBodyLayer().bakeRoot());
            case TROPICAL_FISH -> new TropicalFishModelA(TropicalFishModelA.createBodyLayer(CubeDeformation.NONE).bakeRoot());
            case SLIME -> new SlimeModel(SlimeModel.createInnerBodyLayer().bakeRoot());
            case MAGMA_CUBE -> new LavaSlimeModel(LavaSlimeModel.createBodyLayer().bakeRoot());
        };
    }

    /** The second model drawn over it, posed from the same body (a sheep's wool, a slime's skin), or null. */
    @SuppressWarnings({"rawtypes"})
    static EntityModel<?> layer(Kind k) {
        return switch (k) {
            case SHEEP -> new SheepFurModel(SheepFurModel.createFurLayer().bakeRoot());
            case SLIME -> new SlimeModel(SlimeModel.createOuterBodyLayer().bakeRoot());
            default -> null;
        };
    }

    /** The spec the game picks for this kind's model (a skeleton's own for skeletons). */
    static RagSpec spec(Kind k, EntityModel<?> m) {
        return switch (k) {
            case ZOMBIE, ENDERMAN, PIGLIN, DROWNED -> RagSpec.humanoid(false);
            case SKELETON -> RagSpec.humanoid(true);
            case VINDICATOR -> RagSpec.illager();
            case WITCH -> RagSpec.villager();
            case SPIDER, CAVE_SPIDER -> RagSpec.spider();
            case CREEPER -> RagSpec.creeper();
            case GHAST -> RagSpec.ghast();
            case BLAZE -> RagSpec.blaze();
            case GUARDIAN, ELDER_GUARDIAN -> RagSpec.guardian();
            case PHANTOM -> RagSpec.phantom();
            case SILVERFISH -> RagSpec.silverfish();
            case ENDERMITE -> RagSpec.endermite();
            case VEX -> RagSpec.vex();
            case RAVAGER -> RagSpec.ravager();
            case HOGLIN -> RagSpec.hoglin();
            case WARDEN -> RagSpec.warden();
            case VILLAGER -> RagSpec.villager();
            default -> {
                RagSpec a = RagSpec.animal(m);
                if (a == null) throw new IllegalStateException("no spec for " + k);
                yield a;
            }
        };
    }

    // ------------------------------------------------------------------------------------------------ a mob

    /** One monster on the stage: its model, where it stands, its pose as it dies, and its body once it has fallen. */
    static final class Mob {
        final Kind kind;
        final EntityModel<?> model;
        final ModelTree tree;
        RagSpec spec;
        /** Where its feet are (the world), which way it faces (degrees: 0 faces +z) and its pitch (a phantom's). */
        double x, y, z;
        float yaw, pitch;
        RagRig rig;
        /** The pose it died in (every part's fields), to put the model back as it was. */
        float[] death;
        /** A second model drawn over it (a sheep's wool), or null. */
        final EntityModel<?> layer;
        final ModelTree layerTree;

        Mob(Kind kind, double x, double y, double z, float yaw) {
            this.kind = kind;
            this.model = model(kind);
            this.model.young = false;
            this.tree = ModelTree.of(model);
            if (tree == null) throw new IllegalStateException("no tree for " + kind);
            this.spec = spec(kind, model);
            this.layer = layer(kind);
            if (layer != null) layer.young = false;
            this.layerTree = layer == null ? null : ModelTree.of(layer);
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }

        /** Its renderer's transforms before the model (from where it stands), as the game's LivingEntityRenderer applies them. */
        void frame(PoseStack ps) {
            ps.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
            if (kind == Kind.PHANTOM) ps.mulPose(Axis.XP.rotationDegrees(pitch));
            // a squid upright in the water hangs its tentacles below its feet (vanilla's SquidRenderer)
            if (kind == Kind.SQUID) ps.translate(0.0F, -0.7F, 0.0F);
            ps.scale(-1.0F, -1.0F, 1.0F);
            float s = kind.scale;
            if (s != 1.0F) ps.scale(s, s, s);
            if (kind == Kind.PHANTOM) ps.translate(0.0F, 1.3125F, 0.1875F);
            ps.translate(0.0F, -1.501F, 0.0F);
        }

        /** The model's draw frame from where it stands. */
        Xform frame() {
            PoseStack ps = new PoseStack();
            frame(ps);
            return new Xform().from(new Matrix4d().set(ps.last().pose()));
        }

        /** Vanilla's pose for it {@code age} ticks into a fight, walking ({@code walk} of a full stride) at its quarry. */
        void animate(float age, float walk) {
            RagStage.animate(this, age, walk);
        }

        /** Dies now, in the pose it is in: taken apart as the game does it (null if it cannot be). */
        RagRig die() {
            Snap s = new Snap();
            s.take(tree, frame(), false, x, y, z, 0L);
            death = s.f.clone();
            rig = RagRig.build(spec, tree, s);
            return rig;
        }

        /** Every part's place in the world as the model is posed now (from where it stands). */
        Xform[] world() {
            float[] f = new float[tree.size() * ModelTree.FIELDS];
            boolean[] vis = new boolean[tree.size()], draw = new boolean[tree.size()];
            tree.read(f, vis, draw);
            Xform[] w = ModelTree.frames(tree.size());
            tree.world(f, frame(), false, w);
            return w;
        }

        /** The model posed where the body's pieces are ({@code pt} of the way through the tick). */
        void poseFromBody(float pt) {
            rig.pose(tree, frame(), false, 0.0, 0.0, 0.0, pt, (t, i) -> {});
            if (layerTree != null) rig.pose(layerTree, frame(), false, 0.0, 0.0, 0.0, pt, (t, i) -> {});
        }

        /** The model drawn as posed now into {@code out} (world space), as its own draw does it (a rabbit drawn small). */
        void draw(Mesh out) {
            draw(model, out);
        }

        /** The model drawn over it (a sheep's wool), as posed now; nothing if it has none. */
        void drawLayer(Mesh out) {
            if (layer == null) return;
            if (rig == null) copyPose(tree, layerTree);
            draw(layer, out);
        }

        private void draw(EntityModel<?> m, Mesh out) {
            PoseStack ps = new PoseStack();
            ps.translate(x, y, z);
            frame(ps);
            m.renderToBuffer(ps, out, 0xF000F0, 0, 1.0F, 1.0F, 1.0F, 1.0F);
        }

        /** The parts the model draws from: a hierarchical model's root, an ageable one's heads and bodies, a list's parts. */
        List<ModelPart> top() {
            List<ModelPart> l = new ArrayList<>();
            if (model instanceof HierarchicalModel<?> h) l.add(h.root());
            else for (int i = 0; i < tree.size(); i++) if (tree.parent[i] < 0) l.add(tree.parts[i]);
            return l;
        }
    }

    // ------------------------------------------------------------------------------------------------ vanilla's poses

    private static void animate(Mob m, float age, float walk) {
        EntityModel<?> model = m.model;
        float pos = age * 0.9F, yaw = Mth.sin(age * 0.13F) * 20.0F, pitch = 6.0F;
        switch (m.kind) {
            case ZOMBIE, DROWNED, PIGLIN, SKELETON, ENDERMAN -> {
                HumanoidModel<?> h = (HumanoidModel<?>) model;
                humanoid(h, pos, walk, age, yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD);
                if (m.kind == Kind.ZOMBIE || m.kind == Kind.DROWNED) {
                    // arms held out at its quarry (vanilla's animateZombieArms, angry)
                    h.rightArm.xRot = -Mth.PI / 1.5F;
                    h.leftArm.xRot = -Mth.PI / 1.5F;
                    h.rightArm.yRot = -0.1F;
                    h.leftArm.yRot = 0.1F;
                } else if (m.kind == Kind.SKELETON) {
                    // its bow drawn
                    h.rightArm.yRot = -0.1F + h.head.yRot;
                    h.leftArm.yRot = 0.1F + h.head.yRot + 0.4F;
                    h.rightArm.xRot = -Mth.HALF_PI + h.head.xRot;
                    h.leftArm.xRot = -Mth.HALF_PI + h.head.xRot;
                } else if (m.kind == Kind.ENDERMAN) {
                    for (ModelPart p : new ModelPart[]{h.rightArm, h.leftArm, h.rightLeg, h.leftLeg}) p.xRot = Mth.clamp(p.xRot * 0.5F, -0.4F, 0.4F);
                    h.body.y = -14.0F;
                    h.rightLeg.y = -5.0F;
                    h.leftLeg.y = -5.0F;
                    h.rightLeg.z = 0.0F;
                    h.leftLeg.z = 0.0F;
                    h.head.y = -13.0F;
                    h.rightArm.setPos(-5.0F, -12.0F, 0.0F);
                    h.leftArm.setPos(5.0F, -12.0F, 0.0F);
                }
                h.hat.copyFrom(h.head);
                if (model instanceof net.minecraft.client.model.PlayerModel<?> p) {
                    p.leftPants.copyFrom(p.leftLeg);
                    p.rightPants.copyFrom(p.rightLeg);
                    p.leftSleeve.copyFrom(p.leftArm);
                    p.rightSleeve.copyFrom(p.rightArm);
                    p.jacket.copyFrom(p.body);
                }
            }
            case VINDICATOR -> {
                ModelPart root = ((HierarchicalModel<?>) model).root();
                ModelPart head = root.getChild("head"), ra = root.getChild("right_arm"), la = root.getChild("left_arm");
                ModelPart rl = root.getChild("right_leg"), ll = root.getChild("left_leg"), arms = root.getChild("arms");
                head.yRot = yaw * Mth.DEG_TO_RAD;
                head.xRot = pitch * Mth.DEG_TO_RAD;
                rl.xRot = Mth.cos(pos * 0.6662F) * 1.4F * walk * 0.5F;
                ll.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * walk * 0.5F;
                // its axe up between blows
                ra.yRot = 0.15707964F;
                la.yRot = -0.15707964F;
                ra.xRot = -1.8849558F + Mth.cos(age * 0.09F) * 0.15F;
                la.xRot = Mth.cos(age * 0.19F) * 0.5F;
                arms.visible = false;
                ra.visible = true;
                la.visible = true;
            }
            case WITCH -> {
                ModelPart root = ((HierarchicalModel<?>) model).root();
                ModelPart head = root.getChild("head");
                head.yRot = yaw * Mth.DEG_TO_RAD;
                head.xRot = pitch * Mth.DEG_TO_RAD;
                root.getChild("right_leg").xRot = Mth.cos(pos * 0.6662F) * 1.4F * walk * 0.5F;
                root.getChild("left_leg").xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * walk * 0.5F;
            }
            case GUARDIAN, ELDER_GUARDIAN -> {
                ModelPart head = ((GuardianModel) model).root().getChild("head");
                head.yRot = yaw * Mth.DEG_TO_RAD;
                head.xRot = pitch * Mth.DEG_TO_RAD;
                ModelPart t0 = head.getChild("tail0"), t1 = t0.getChild("tail1"), t2 = t1.getChild("tail2");
                float tail = age * 0.4F;
                t0.yRot = Mth.sin(tail) * Mth.PI * 0.05F;
                t1.yRot = Mth.sin(tail) * Mth.PI * 0.1F;
                t2.yRot = Mth.sin(tail) * Mth.PI * 0.15F;
            }
            case PHANTOM -> {
                ModelPart body = ((PhantomModel<?>) model).root().getChild("body");
                float flap = (age) * 7.448451F * Mth.DEG_TO_RAD;
                ModelPart lwb = body.getChild("left_wing_base"), rwb = body.getChild("right_wing_base");
                lwb.zRot = Mth.cos(flap) * 16.0F * Mth.DEG_TO_RAD;
                lwb.getChild("left_wing_tip").zRot = Mth.cos(flap) * 16.0F * Mth.DEG_TO_RAD;
                rwb.zRot = -lwb.zRot;
                rwb.getChild("right_wing_tip").zRot = -lwb.zRot;
                ModelPart tb = body.getChild("tail_base");
                tb.xRot = -(5.0F + Mth.cos(flap * 2.0F) * 5.0F) * Mth.DEG_TO_RAD;
                tb.getChild("tail_tip").xRot = tb.xRot;
            }
            case VEX -> {
                // its root() is the layer's own "root" part
                ModelPart root = ((VexModel) model).root();
                root.getAllParts().forEach(ModelPart::resetPose);
                ModelPart head = root.getChild("head");
                head.yRot = yaw * Mth.DEG_TO_RAD;
                head.xRot = pitch * Mth.DEG_TO_RAD;
                ModelPart body = root.getChild("body");
                body.getChild("right_arm").xRot = -1.2F;
                body.getChild("left_arm").xRot = -0.4F;
                body.getChild("right_wing").yRot = 0.6F + Mth.cos(age * 2.0F) * 0.3F;
                body.getChild("left_wing").yRot = -body.getChild("right_wing").yRot;
            }
            case HOGLIN -> {
                AgeableListModel<?> a = (AgeableListModel<?>) model;
                ModelPart head = m.tree.parts[m.tree.find("head0")];
                head.yRot = yaw * Mth.DEG_TO_RAD * 0.5F;
                head.xRot = 0.87266463F;
                for (int i = 1; i <= 4; i++) {
                    ModelPart leg = m.tree.parts[m.tree.find("part" + i)];
                    leg.xRot = Mth.cos(pos * 0.6662F + (i % 2 == 0 ? Mth.PI : 0.0F)) * 1.2F * walk;
                }
            }
            case WARDEN -> {
                ModelPart root = ((WardenModel<?>) model).root();
                root.getAllParts().forEach(ModelPart::resetPose);
                ModelPart bone = root.getChild("bone"), body = bone.getChild("body");
                body.getChild("head").yRot = yaw * Mth.DEG_TO_RAD;
                bone.getChild("right_leg").xRot = Mth.cos(pos * 0.6662F) * 1.4F * walk * 0.6F;
                bone.getChild("left_leg").xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * walk * 0.6F;
                body.getChild("right_arm").xRot = -Mth.cos(pos * 0.6662F) * walk * 0.8F;
                body.getChild("left_arm").xRot = -Mth.cos(pos * 0.6662F + Mth.PI) * walk * 0.8F;
            }
            default -> {
                if (m.kind.monster()) {
                    // these models' own animation never looks at the mob
                    @SuppressWarnings("unchecked") EntityModel<net.minecraft.world.entity.Entity> e = (EntityModel<net.minecraft.world.entity.Entity>) model;
                    e.setupAnim(null, pos, walk, age, yaw, pitch);
                } else {
                    animal(m, pos, walk, yaw);
                }
            }
        }
    }

    /** The legs a walking animal swings, by their paths (four-legged ones' list parts, the rest by name). */
    private static final String[][] LEGS = {
            {"part1", "part4", "part5", "part8", "right_hind_leg", "left_front_leg", "bone/right_hind_leg", "bone/left_front_leg", "bone/right_mid_leg",
                    "right_leg", "right_haunch"},
            {"part2", "part3", "part6", "part7", "left_hind_leg", "right_front_leg", "bone/left_hind_leg", "bone/right_front_leg", "bone/left_mid_leg",
                    "left_leg", "left_haunch"}};

    /** An animal, a golem or a fish: its model's own rest pose (their animations need the mob), its legs swinging as it walks, its head turned. */
    private static void animal(Mob m, float pos, float walk, float yaw) {
        ModelTree t = m.tree;
        for (ModelPart p : t.parts) p.resetPose();
        for (int side = 0; side < 2; side++)
            for (String leg : LEGS[side]) {
                Integer i = t.find(leg);
                if (i != null) t.parts[i].xRot += Mth.cos(pos * 0.6662F + side * Mth.PI) * 1.4F * walk * 0.5F;
            }
        for (String head : new String[]{"head0", "head", "body/head"}) {
            Integer i = t.find(head);
            if (i != null) {
                t.parts[i].yRot += yaw * Mth.DEG_TO_RAD * 0.5F;
                break;
            }
        }
        if (m.kind == Kind.HORSE || m.kind == Kind.DONKEY) {
            // a foal's legs hidden (the grown ones shown)
            for (int i = 5; i <= 8; i++) t.parts[t.find("part" + i)].visible = false;
        }
        if (m.kind == Kind.TURTLE) t.parts[t.find("part5")].visible = false;
    }

    /** Copies a model's pose onto a layer drawn over it, part by part by path (as the game's layers copy their parent's). */
    static void copyPose(ModelTree from, ModelTree to) {
        for (int i = 0; i < to.size(); i++) {
            Integer j = from.find(to.path[i]);
            if (j != null) to.parts[i].copyFrom(from.parts[j]);
        }
    }

    private static void humanoid(HumanoidModel<?> h, float pos, float walk, float age, float yaw, float pitch) {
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
        h.leftArm.zRot -= Mth.cos(age * 0.09F) * 0.05F + 0.05F;
    }

    // ------------------------------------------------------------------------------------------------ the world

    /** Blocks for a body to fall on: whole blocks, slabs and steps, and water, with the body's origin somewhere in them. */
    static final class Blocks implements RagSim.World {
        /** Each block's boxes (unit coordinates within it). */
        final Map<Long, double[][]> solid = new HashMap<>();
        final Set<Long> water = new HashSet<>();
        /** The body's origin in this world. */
        double ox, oy, oz;
        /** What each block is, for drawing (texture name), by key. */
        final Map<Long, String> look = new HashMap<>();

        static long key(int x, int y, int z) { return ((long) (x & 0x3FFFFF) << 42) | ((long) (y & 0xFFFFF) << 22) | (z & 0x3FFFFF); }

        static final double[][] FULL = {{0, 0, 0, 1, 1, 1}}, SLAB = {{0, 0, 0, 1, 0.5, 1}};

        Blocks fill(int x0, int y0, int z0, int x1, int y1, int z1, String look) { return fill(x0, y0, z0, x1, y1, z1, FULL, look); }

        Blocks fill(int x0, int y0, int z0, int x1, int y1, int z1, double[][] shape, String look) {
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) {
                        solid.put(key(x, y, z), shape);
                        this.look.put(key(x, y, z), look);
                    }
            return this;
        }

        Blocks clear(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) {
                        solid.remove(key(x, y, z));
                        look.remove(key(x, y, z));
                    }
            return this;
        }

        Blocks water(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++)
                for (int y = y0; y <= y1; y++)
                    for (int z = z0; z <= z1; z++) water.add(key(x, y, z));
            return this;
        }

        /** A flat floor of stone, its top at y 0, {@code r} blocks round the middle. */
        static Blocks floor(int r) { return new Blocks().fill(-r, -2, -r, r, -1, r, "stone"); }

        Blocks at(double ox, double oy, double oz) {
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            return this;
        }

        @Override
        public void boxes(double x0, double y0, double z0, double x1, double y1, double z1, RagSim.BoxSink sink) {
            int bx0 = Mth.floor(x0 + ox), by0 = Mth.floor(y0 + oy), bz0 = Mth.floor(z0 + oz);
            int bx1 = Mth.floor(x1 + ox), by1 = Mth.floor(y1 + oy), bz1 = Mth.floor(z1 + oz);
            if (bx1 - bx0 > 24 || by1 - by0 > 24 || bz1 - bz0 > 24) return;
            for (int x = bx0; x <= bx1; x++)
                for (int y = by0; y <= by1; y++)
                    for (int z = bz0; z <= bz1; z++) {
                        double[][] sh = solid.get(key(x, y, z));
                        if (sh == null) continue;
                        double px = x - ox, py = y - oy, pz = z - oz;
                        for (double[] b : sh) sink.box(px + b[0], py + b[1], pz + b[2], px + b[3], py + b[4], pz + b[5]);
                    }
        }

        @Override
        public int fluid(double x, double y, double z) {
            return water.contains(key(Mth.floor(x + ox), Mth.floor(y + oy), Mth.floor(z + oz))) ? 1 : 0;
        }

        /** A still pool's top: a source block's water stands eight ninths high. */
        static final double TOP = 8.0 / 9.0;

        @Override
        public double surface(double x, double y, double z) {
            int bx = Mth.floor(x + ox), by = Mth.floor(y + oy), bz = Mth.floor(z + oz);
            if (!water.contains(key(bx, by, bz))) return Double.NaN;
            int top = by;
            while (top < by + 8 && water.contains(key(bx, top + 1, bz))) top++;
            return top + (top < by + 8 ? TOP : 0.0) - oy;
        }
    }

    // ------------------------------------------------------------------------------------------------ drawing

    /** World-space quads of a model as drawn (x y z u v for each corner, then the normal and a flat colour). */
    static final class Mesh implements VertexConsumer {
        final List<float[]> quads = new ArrayList<>();
        private final float[] cur = new float[24];
        private int n;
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

    // ------------------------------------------------------------------------------------------------ checks

    /** The lowest point of any piece's boxes (the body's coordinates). */
    static double lowest(RagRig rig) {
        double lo = Double.MAX_VALUE;
        Vector3d p = new Vector3d();
        for (RagSim.Body b : rig.bodies)
            for (double[] bx : b.boxes)
                for (int c = 0; c < 8; c++) {
                    b.toWorld((c & 1) == 0 ? bx[0] : bx[3], (c & 2) == 0 ? bx[1] : bx[4], (c & 4) == 0 ? bx[2] : bx[5], p);
                    lo = Math.min(lo, p.y);
                }
        return lo;
    }

    /** The widest gap at any joint still holding (blocks). */
    static double widestGap(RagRig rig) {
        double gap = 0.0;
        Vector3d pa = new Vector3d(), pb = new Vector3d();
        for (RagSim.Joint j : rig.sim.joints) {
            if (j.broken) continue;
            j.a.toWorld(j.ra.x, j.ra.y, j.ra.z, pa);
            j.b.toWorld(j.rb.x, j.rb.y, j.rb.z, pb);
            gap = Math.max(gap, pa.distance(pb));
        }
        return gap;
    }

    /** Whether every piece's place, turn and motion are numbers. */
    static boolean finite(RagRig rig) {
        for (RagSim.Body b : rig.bodies) {
            if (!Double.isFinite(b.x.x + b.x.y + b.x.z + b.v.x + b.v.y + b.v.z + b.w.x + b.w.y + b.w.z)) return false;
            if (!Double.isFinite(b.q.x + b.q.y + b.q.z + b.q.w)) return false;
        }
        return true;
    }
}
