package com.explorationremix.client.ragdoll;

import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.AllayModel;
import net.minecraft.client.model.AxolotlModel;
import net.minecraft.client.model.BeeModel;
import net.minecraft.client.model.BlazeModel;
import net.minecraft.client.model.CamelModel;
import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.CodModel;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.DolphinModel;
import net.minecraft.client.model.EndermiteModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.FoxModel;
import net.minecraft.client.model.FrogModel;
import net.minecraft.client.model.GhastModel;
import net.minecraft.client.model.GuardianModel;
import net.minecraft.client.model.HoglinModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.LavaSlimeModel;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.model.OcelotModel;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.model.PhantomModel;
import net.minecraft.client.model.PufferfishBigModel;
import net.minecraft.client.model.PufferfishMidModel;
import net.minecraft.client.model.PufferfishSmallModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.RabbitModel;
import net.minecraft.client.model.RavagerModel;
import net.minecraft.client.model.SalmonModel;
import net.minecraft.client.model.SilverfishModel;
import net.minecraft.client.model.SlimeModel;
import net.minecraft.client.model.SnifferModel;
import net.minecraft.client.model.SnowGolemModel;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.client.model.SquidModel;
import net.minecraft.client.model.StriderModel;
import net.minecraft.client.model.TadpoleModel;
import net.minecraft.client.model.TropicalFishModelA;
import net.minecraft.client.model.TropicalFishModelB;
import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.WardenModel;
import net.minecraft.client.model.WolfModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.AbstractSkeleton;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * How one kind of mob comes apart (client.ragdoll, 0.32.x): which of its model's parts move together as one piece (a
 * head with its hat, an arm with its sleeve), where the pieces are joined and how far each joint bends, and what is its
 * own about its death (a skeleton's bones and a snow golem's snow fall apart when it lands, a spider rolls onto its back
 * and curls its legs, a frog or a fish turns belly up, a blaze's rods drop loose, a ghast drifts down, a four-legged
 * animal rolls onto its side).
 * <p>
 * A joint's reach is given as a body's: for an upright bone (a neck, a shoulder, a hip) how far its far end may swing
 * forward, back, towards the mob's left and towards its right, and how far it may twist; for any other a cone. Both are
 * measured from the model's own rest pose (arms down, legs straight), or from the pose at death where that is the
 * natural rest (a spider's legs).
 */
final class RagSpec {
    enum Anchor {
        /** Where the child part turns about (its pivot) if that lies where the two pieces meet, else {@link #NEAR}. */
        AUTO,
        /** The child part's pivot. */
        PIVOT,
        /** The point of the child piece nearest the parent's middle: for parts whose pivot is off in space. */
        NEAR
    }

    static final class BodyDef {
        final String name;
        final String[] paths;
        final double density;

        BodyDef(String name, double density, String... paths) {
            this.name = name;
            this.paths = paths;
            this.density = density;
        }
    }

    static final class JointDef {
        final String parent, child;
        Anchor anchor = Anchor.AUTO;
        /** Where the joint is, on the child's main part (pixels in its own frame), when its pivot is somewhere else. */
        @Nullable double[] at;
        boolean cone;
        /** Degrees: towards the front (or up, for a bone along the body), back, towards the left (or up, for a bone out to the side), the other way, and twist. */
        double fwd, back, plus, minus, twist;

        JointDef(String parent, String child) {
            this.parent = parent;
            this.child = child;
        }
    }

    final String name;
    final List<BodyDef> bodies = new ArrayList<>();
    final List<JointDef> joints = new ArrayList<>();
    String root;
    /** Built from the model itself (a kind this does not know). */
    boolean auto;
    /** A skeleton: its bones come apart when it lands. */
    boolean breakApart;
    /** A spider: rolls onto its back and curls its legs. */
    boolean curl;
    /** A frog, a bee or a fish: turns belly up (a fish only once it is in water). */
    boolean bellyUp;
    /** A fish: floats up to the water's top (belly up) rather than sinking. */
    boolean floats;
    /** One piece, every part on it (a fish, a slime). */
    boolean whole;
    /** Pixels added round every piece's boxes (a slime's outer skin is drawn bigger than its model's cube). */
    double pad;
    /** A blaze: its rods are not joined to anything and fall where they will. */
    boolean loose;
    /** Joint rests measured from the pose at death rather than the model's own rest. */
    boolean restAtDeath;
    /** Smoke rising from the pieces for a moment (a blaze's fire going out). */
    boolean smoke;
    /** Lands with a clack of bones rather than the block's thud. */
    boolean bones;
    /** Gravity as a share of the game's. */
    double gravity = 1.0;
    /** Air drag of its own on every piece each tick (1 none): a ghast's gas bag drifts down slowly and does not slide. */
    double drag = 1.0;
    /** How much of the body's tone it keeps at the moment of death, fading over a few ticks. */
    double tone = 0.35;
    /** How far a blow tips it over backwards as a whole (an upright body: 1), and rolls it onto its side (a four-legged one). */
    double tip, roll;
    /** One of this mod's creatures, its body made from its own pose (creature.body.Limp) rather than a model's parts. */
    boolean limp;
    /** A giant: it lands with a deep thud and shakes the view of anyone near it; its pieces sample the rock coarsely. */
    boolean heavy;
    /** Its pieces each roll onto their backs on their own (a Skein's plates), this much of the way a tick. */
    double pieceRoll;
    /** How fast a piece lying on the rock stops turning (radians a second, each second; 0 not at all: {@link RagSim#groundSpinStop}). */
    double groundSpinStop;
    /** How fast the swing at a joint dies away however slow it is (radians a second, each second: {@link RagSim#jointStop}). */
    double jointStop;
    /**
     * Its grip on the rock while its pose's wants pull it round (0: as ever): a giant Skein writhing as it dies slides
     * over the rock into its loops, then lies heavy where it slumped.
     */
    double writhe;
    /** How big it is, for how hard a blow throws it (1 a zombie's size). */
    double size = 1.0;
    /** Its head's piece (a blow there tips the body backwards). */
    final List<String> headNames = new ArrayList<>();
    /** Parts drawn on their piece that touch nothing and weigh nothing (a villager's hat brim, mostly not there at all). */
    final List<String> ghosts = new ArrayList<>();

    private RagSpec(String name) {
        this.name = name;
    }

    RagSpec body(String name, double density, String... paths) {
        bodies.add(new BodyDef(name, density, paths));
        return this;
    }

    int bodyIndex(String name) {
        for (int i = 0; i < bodies.size(); i++) if (bodies.get(i).name.equals(name)) return i;
        return -1;
    }

    RagSpec cone(String parent, String child, double deg, double twist) {
        return cone(parent, child, deg, twist, Anchor.AUTO);
    }

    RagSpec cone(String parent, String child, double deg, double twist, Anchor anchor) {
        JointDef j = new JointDef(parent, child);
        j.cone = true;
        j.fwd = j.back = j.plus = j.minus = deg;
        j.twist = twist;
        j.anchor = anchor;
        joints.add(j);
        return this;
    }

    /** The last joint is at this point of its child's main part (pixels in that part's own frame). */
    RagSpec at(double x, double y, double z) {
        joints.get(joints.size() - 1).at = new double[]{x, y, z};
        return this;
    }

    /** An upright bone's joint: forward, back, towards the mob's left, towards its right, twist (degrees). */
    RagSpec upright(String parent, String child, double fwd, double back, double left, double right, double twist) {
        JointDef j = new JointDef(parent, child);
        j.fwd = fwd;
        j.back = back;
        j.plus = left;
        j.minus = right;
        j.twist = twist;
        joints.add(j);
        return this;
    }

    // a body's usual joints

    RagSpec neck(String torso, String head) { return upright(torso, head, 55, 50, 35, 35, 65); }

    /** A shoulder: an arm swings far forward and out, little in across the chest. */
    RagSpec shoulder(String torso, String arm, boolean right) {
        return right ? upright(torso, arm, 165, 55, 20, 150, 80) : upright(torso, arm, 165, 55, 150, 20, 80);
    }

    /** A hip: a leg swings well forward, a little back, out more than in. */
    RagSpec hip(String torso, String leg, boolean right) {
        return right ? upright(torso, leg, 110, 30, 12, 50, 30) : upright(torso, leg, 110, 30, 50, 12, 30);
    }

    /** A four-legged body's leg: as far forward as back. */
    RagSpec leg(String torso, String leg, double swing) { return upright(torso, leg, swing, swing, swing * 0.45, swing * 0.45, 18); }

    // ------------------------------------------------------------------------------------------------ the kinds

    /** How this mob's model comes apart, or null if it is drawn by a model this cannot follow. */
    @Nullable
    static RagSpec of(EntityModel<?> m, LivingEntity e) {
        if (m instanceof HumanoidModel<?>) return humanoid(e instanceof AbstractSkeleton);
        if (m instanceof IllagerModel<?>) return illager();
        if (m instanceof VillagerModel<?>) return villager();
        RagSpec animal = animal(m);
        if (animal != null) return animal;
        if (m instanceof SpiderModel<?>) return spider();
        if (m instanceof CreeperModel<?>) return creeper();
        if (m instanceof GhastModel<?>) return ghast();
        if (m instanceof BlazeModel<?>) return blaze();
        if (m instanceof GuardianModel) return guardian();
        if (m instanceof PhantomModel<?>) return phantom();
        if (m instanceof SilverfishModel<?>) return silverfish();
        if (m instanceof EndermiteModel<?>) return endermite();
        if (m instanceof VexModel) return vex();
        if (m instanceof RavagerModel) return ravager();
        if (m instanceof HoglinModel<?>) return hoglin();
        if (m instanceof WardenModel<?>) return warden();
        if (m instanceof AgeableListModel<?> || m instanceof net.minecraft.client.model.HierarchicalModel<?>
                || m instanceof net.minecraft.client.model.ListModel<?>) return generic();
        if (CitadelModels.is(m)) return citadel(e);
        return null;
    }

    /**
     * A mob drawn by Citadel's model (0.39.0: Alex's Mobs' creatures): taken apart from its model as any other this does
     * not know, a creature of the water floating up belly first as a fish does.
     */
    static RagSpec citadel(LivingEntity e) {
        RagSpec s = generic();
        if (e instanceof WaterAnimal || e.getMobType() == MobType.WATER) {
            s.bellyUp = true;
            s.floats = true;
        }
        return s;
    }

    /** What a body made from its model ({@link #auto}) keeps of the kind it was asked for: how it dies. */
    void carry(RagSpec from) {
        bellyUp |= from.bellyUp;
        floats |= from.floats;
    }

    /**
     * One of this mod's own creatures (0.32.8): its pieces and joints come from its pose (creature.body.Limp); this is
     * what is its own about how it dies (Taran's card: limp, each with a touch of its own). Null if it is none of them.
     */
    @Nullable
    static RagSpec limp(String kind) {
        RagSpec s = new RagSpec(kind);
        s.limp = true;
        // its pieces are long and thin (stilts, spines, plates): held by the rock, not rolling on about their length
        s.groundSpinStop = 8.0;
        switch (kind) {
            // rolls onto its back as it did before, its legs flopping
            case "mossback" -> {
                s.bellyUp = true;
                s.tone = 0.3;
                s.size = 1.4;
            }
            // its stilts fold under it (the pose's wants) and it rolls onto its side; its joints stiffen as it dies, so a
            // stilt left hanging over its body comes to hang still rather than sway on like a pendulum
            case "stilt_mantis" -> {
                s.roll = 1.0;
                s.tone = 0.3;
                s.size = 1.2;
                s.jointStop = 6.0;
            }
            // the test drops on the rock; its spines are laid flat round it by its pose
            case "chimney_lurker" -> s.tone = 0.3;
            // the ball drops and rolls a little; its spines droop round it by its pose
            case "ember_urchin" -> s.tone = 0.2;
            // a limp chain of plates, each turning over onto its back, its legs curling
            case "skein" -> {
                s.tone = 0.3;
                s.pieceRoll = 0.22;
                s.size = 1.3;
            }
            // a limp chain thirty blocks long that slumps in heavy loops (the pose's wants), landing with a deep thud
            case "giant_skein" -> {
                s.tone = 0.4;
                s.heavy = true;
                s.size = 3.0;
                s.writhe = 0.1;
            }
            default -> {
                return null;
            }
        }
        return s;
    }

    /** Zombies (husks, drowned, giants, zombie villagers), skeletons (strays, wither skeletons), endermen and piglins. */
    static RagSpec humanoid(boolean skeleton) {
        RagSpec s = new RagSpec(skeleton ? "skeleton" : "humanoid");
        s.body("torso", 1.0, "body", "jacket")
                // a mob's head is a big cube: weighed as a real one would be, it would drag the body about
                .body("head", 0.55, "head", "hat")
                .body("right_arm", 1.0, "right_arm", "right_sleeve")
                .body("left_arm", 1.0, "left_arm", "left_sleeve")
                .body("right_leg", 1.0, "right_leg", "right_pants")
                .body("left_leg", 1.0, "left_leg", "left_pants");
        s.root = "torso";
        s.headNames.add("head");
        s.tip = 1.0;
        s.neck("torso", "head")
                .shoulder("torso", "right_arm", true).shoulder("torso", "left_arm", false)
                .hip("torso", "right_leg", true).hip("torso", "left_leg", false);
        if (skeleton) {
            s.breakApart = true;
            s.bones = true;
            s.tone = 0.25;
        }
        return s;
    }

    /** Vindicators, pillagers, evokers and illusioners: arms folded or apart, and a robe on the body. */
    static RagSpec illager() {
        RagSpec s = new RagSpec("illager");
        s.tip = 1.0;
        s.body("torso", 1.0, "body")
                .body("head", 0.55, "head")
                .body("arms", 1.0, "arms")
                .body("right_arm", 1.0, "right_arm")
                .body("left_arm", 1.0, "left_arm")
                .body("right_leg", 1.0, "right_leg")
                .body("left_leg", 1.0, "left_leg");
        s.root = "torso";
        s.headNames.add("head");
        s.neck("torso", "head")
                .cone("torso", "arms", 40, 15)
                .shoulder("torso", "right_arm", true).shoulder("torso", "left_arm", false)
                .hip("torso", "right_leg", true).hip("torso", "left_leg", false);
        return s;
    }

    /** Villagers, wandering traders and witches. */
    static RagSpec villager() {
        RagSpec s = new RagSpec("villager");
        s.tip = 1.0;
        s.body("torso", 1.0, "body")
                .body("head", 0.55, "head")
                .body("arms", 1.0, "arms")
                .body("right_leg", 1.0, "right_leg")
                .body("left_leg", 1.0, "left_leg");
        s.root = "torso";
        s.headNames.add("head");
        // a hat's brim (16 pixels across) would hold the head up off the ground, the chin on the chest
        s.ghosts.add("head/hat/hat_rim");
        s.neck("torso", "head")
                .cone("torso", "arms", 40, 15)
                .hip("torso", "right_leg", true).hip("torso", "left_leg", false);
        return s;
    }

    static final String[] SPIDER_LEGS = {"right_hind_leg", "left_hind_leg", "right_middle_hind_leg", "left_middle_hind_leg",
            "right_middle_front_leg", "left_middle_front_leg", "right_front_leg", "left_front_leg"};

    /** Spiders and cave spiders: they roll onto their backs and curl their legs. */
    static RagSpec spider() {
        RagSpec s = new RagSpec("spider");
        s.body("thorax", 1.0, "body0").body("abdomen", 0.8, "body1").body("head", 0.8, "head");
        for (String l : SPIDER_LEGS) s.body(l, 1.0, l);
        s.root = "thorax";
        s.headNames.add("head");
        s.cone("thorax", "head", 25, 15, Anchor.PIVOT).cone("thorax", "abdomen", 35, 15, Anchor.NEAR);
        for (String l : SPIDER_LEGS) s.cone("thorax", l, 115, 40, Anchor.PIVOT);
        s.restAtDeath = true;
        s.curl = true;
        s.tone = 0.3;
        return s;
    }

    static RagSpec creeper() {
        RagSpec s = new RagSpec("creeper");
        s.tip = 0.8;
        s.body("torso", 1.0, "body").body("head", 0.6, "head");
        String[] legs = {"right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg"};
        for (String l : legs) s.body(l, 1.0, l);
        s.root = "torso";
        s.headNames.add("head");
        s.upright("torso", "head", 30, 30, 20, 20, 35);
        for (String l : legs) s.leg("torso", l, 65);
        return s;
    }

    /** Ghasts: a light gas bag that drifts down, its tentacles trailing. */
    static RagSpec ghast() {
        RagSpec s = new RagSpec("ghast");
        s.body("body", 0.3, "body");
        for (int i = 0; i < 9; i++) s.body("tentacle" + i, 1.0, "tentacle" + i);
        s.root = "body";
        s.headNames.add("body");
        for (int i = 0; i < 9; i++) s.cone("body", "tentacle" + i, 85, 30, Anchor.PIVOT);
        s.drag = 0.72;
        s.tone = 0.2;
        return s;
    }

    /** Blazes: the rods drop loose round the head. */
    static RagSpec blaze() {
        RagSpec s = new RagSpec("blaze");
        s.body("head", 1.0, "head");
        for (int i = 0; i < 12; i++) s.body("part" + i, 1.0, "part" + i);
        s.root = "head";
        s.headNames.add("head");
        s.loose = true;
        s.smoke = true;
        return s;
    }

    /** Guardians and elder guardians: a body and a tail of three. */
    static RagSpec guardian() {
        RagSpec s = new RagSpec("guardian");
        s.roll = 0.3;
        s.body("body", 1.0, "head").body("tail0", 1.0, "head/tail0").body("tail1", 1.0, "head/tail0/tail1").body("tail2", 1.0, "head/tail0/tail1/tail2");
        s.root = "body";
        s.headNames.add("body");
        s.cone("body", "tail0", 45, 15, Anchor.NEAR).cone("tail0", "tail1", 50, 15, Anchor.NEAR).cone("tail1", "tail2", 55, 15, Anchor.NEAR);
        return s;
    }

    static RagSpec phantom() {
        RagSpec s = new RagSpec("phantom");
        s.body("body", 1.0, "body").body("head", 0.8, "body/head")
                .body("tail_base", 1.0, "body/tail_base").body("tail_tip", 1.0, "body/tail_base/tail_tip")
                .body("left_wing_base", 0.6, "body/left_wing_base").body("left_wing_tip", 0.6, "body/left_wing_base/left_wing_tip")
                .body("right_wing_base", 0.6, "body/right_wing_base").body("right_wing_tip", 0.6, "body/right_wing_base/right_wing_tip");
        s.root = "body";
        s.headNames.add("head");
        s.cone("body", "head", 25, 15, Anchor.PIVOT)
                .cone("body", "tail_base", 35, 15).cone("tail_base", "tail_tip", 40, 15)
                .cone("body", "left_wing_base", 75, 25, Anchor.NEAR).cone("left_wing_base", "left_wing_tip", 80, 20, Anchor.NEAR)
                .cone("body", "right_wing_base", 75, 25, Anchor.NEAR).cone("right_wing_base", "right_wing_tip", 80, 20, Anchor.NEAR);
        return s;
    }

    static RagSpec silverfish() {
        RagSpec s = new RagSpec("silverfish");
        s.body("s0", 1.0, "segment0").body("s1", 1.0, "segment1", "layer2").body("s2", 1.0, "segment2", "layer0")
                .body("s3", 1.0, "segment3").body("s4", 1.0, "segment4", "layer1").body("s5", 1.0, "segment5").body("s6", 1.0, "segment6");
        s.root = "s2";
        s.headNames.add("s0");
        s.cone("s2", "s1", 35, 12, Anchor.NEAR).cone("s1", "s0", 35, 12, Anchor.NEAR)
                .cone("s2", "s3", 35, 12, Anchor.NEAR).cone("s3", "s4", 35, 12, Anchor.NEAR)
                .cone("s4", "s5", 35, 12, Anchor.NEAR).cone("s5", "s6", 35, 12, Anchor.NEAR);
        return s;
    }

    static RagSpec endermite() {
        RagSpec s = new RagSpec("endermite");
        s.body("s0", 1.0, "segment0").body("s1", 1.0, "segment1").body("s2", 1.0, "segment2").body("s3", 1.0, "segment3");
        s.root = "s1";
        s.headNames.add("s0");
        s.cone("s1", "s0", 35, 12, Anchor.NEAR).cone("s1", "s2", 35, 12, Anchor.NEAR).cone("s2", "s3", 35, 12, Anchor.NEAR);
        return s;
    }

    /** Vexes (their model's top is its own "root" part, so the names start below it). */
    static RagSpec vex() {
        RagSpec s = new RagSpec("vex");
        s.tip = 0.6;
        s.body("torso", 1.0, "body").body("head", 0.7, "head")
                .body("right_arm", 1.0, "body/right_arm").body("left_arm", 1.0, "body/left_arm")
                .body("right_wing", 0.3, "body/right_wing").body("left_wing", 0.3, "body/left_wing");
        s.root = "torso";
        s.headNames.add("head");
        s.neck("torso", "head")
                .cone("torso", "right_arm", 80, 30, Anchor.PIVOT).cone("torso", "left_arm", 80, 30, Anchor.PIVOT)
                .cone("torso", "right_wing", 45, 10, Anchor.PIVOT).cone("torso", "left_wing", 45, 10, Anchor.PIVOT);
        return s;
    }

    static RagSpec ravager() {
        RagSpec s = new RagSpec("ravager");
        s.roll = 0.8;
        s.body("torso", 1.0, "body").body("neck", 1.0, "neck").body("head", 0.7, "neck/head");
        String[] legs = {"right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg"};
        for (String l : legs) s.body(l, 1.0, l);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "neck", 30, 20).cone("neck", "head", 35, 25);
        for (String l : legs) s.leg("torso", l, 50);
        return s;
    }

    /** Hoglins and zoglins (a list model: its head is the head list's first, its body and legs the body list's). */
    static RagSpec hoglin() {
        RagSpec s = new RagSpec("hoglin");
        s.roll = 1.0;
        s.body("torso", 1.0, "part0").body("head", 0.8, "head0");
        for (int i = 1; i <= 4; i++) s.body("leg" + i, 1.0, "part" + i);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 35, 25);
        for (int i = 1; i <= 4; i++) s.leg("torso", "leg" + i, 55);
        return s;
    }

    static RagSpec warden() {
        RagSpec s = new RagSpec("warden");
        s.tip = 0.8;
        s.body("torso", 1.0, "bone/body").body("head", 0.7, "bone/body/head")
                .body("right_arm", 1.0, "bone/body/right_arm").body("left_arm", 1.0, "bone/body/left_arm")
                .body("right_leg", 1.0, "bone/right_leg").body("left_leg", 1.0, "bone/left_leg");
        s.root = "torso";
        s.headNames.add("head");
        s.upright("torso", "head", 40, 35, 25, 25, 40)
                .shoulder("torso", "right_arm", true).shoulder("torso", "left_arm", false)
                .hip("torso", "right_leg", true).hip("torso", "left_leg", false);
        return s;
    }

    // ------------------------------------------------------------------------------------------------ animals, golems, fish

    /** An animal's, a golem's or a fish's model, or null if it is none of these. */
    @Nullable
    static RagSpec animal(EntityModel<?> m) {
        if (m instanceof QuadrupedModel<?>) return quadruped();
        if (m instanceof ChickenModel<?>) return chicken();
        if (m instanceof HorseModel<?>) return horse();
        if (m instanceof WolfModel<?>) return wolf();
        if (m instanceof FoxModel<?>) return fox();
        if (m instanceof OcelotModel<?>) return cat();
        if (m instanceof RabbitModel<?>) return rabbit();
        if (m instanceof LlamaModel<?>) return llama();
        if (m instanceof IronGolemModel<?>) return ironGolem();
        if (m instanceof SnowGolemModel<?>) return snowGolem();
        if (m instanceof AllayModel) return allay();
        if (m instanceof BeeModel<?>) return bee();
        if (m instanceof ParrotModel) return parrot();
        if (m instanceof AxolotlModel<?>) return axolotl();
        if (m instanceof FrogModel<?>) return frog();
        if (m instanceof TadpoleModel<?>) return tadpole();
        if (m instanceof CamelModel<?>) return camel();
        if (m instanceof SnifferModel<?>) return sniffer();
        if (m instanceof StriderModel<?>) return strider();
        if (m instanceof SquidModel<?>) return squid();
        if (m instanceof DolphinModel<?>) return dolphin();
        if (m instanceof CodModel<?>) return cod();
        if (m instanceof SalmonModel<?>) return salmon();
        if (m instanceof PufferfishSmallModel<?> || m instanceof PufferfishMidModel<?> || m instanceof PufferfishBigModel<?>
                || m instanceof TropicalFishModelA<?> || m instanceof TropicalFishModelB<?>) return fish();
        // a slime's see-through skin is a pixel bigger all round than its model's cube
        if (m instanceof SlimeModel<?>) return slime(1.0);
        if (m instanceof LavaSlimeModel<?>) return slime(0.0);
        return null;
    }

    /** Cows, mooshrooms, pigs, sheep (and their wool), goats, pandas, polar bears and turtles: a head, a body and four legs. */
    static RagSpec quadruped() {
        RagSpec s = new RagSpec("quadruped");
        s.body("torso", 1.0, "part0").body("head", 0.7, "head0");
        for (int i = 1; i <= 4; i++) s.body("leg" + i, 1.0, "part" + i);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 40, 30);
        for (int i = 1; i <= 4; i++) s.leg("torso", "leg" + i, 55);
        s.roll = 1.0;
        return s;
    }

    static RagSpec chicken() {
        RagSpec s = new RagSpec("chicken");
        s.body("torso", 1.0, "part0").body("head", 0.7, "head0", "head1", "head2")
                .body("right_leg", 1.0, "part1").body("left_leg", 1.0, "part2")
                .body("right_wing", 0.6, "part3").body("left_wing", 0.6, "part4");
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 40, 30)
                .hip("torso", "right_leg", true).hip("torso", "left_leg", false)
                .cone("torso", "right_wing", 70, 20, Anchor.PIVOT).cone("torso", "left_wing", 70, 20, Anchor.PIVOT);
        s.tip = 0.6;
        return s;
    }

    /** Horses, donkeys, mules and the undead horses (a foal's legs are its own parts, shown in place of the grown ones). */
    static RagSpec horse() {
        RagSpec s = new RagSpec("horse");
        s.body("torso", 1.0, "part0").body("head", 0.7, "head0").body("tail", 0.6, "part0/tail");
        for (int i = 1; i <= 4; i++) s.body("leg" + i, 1.0, "part" + i, "part" + (i + 4));
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 45, 30).cone("torso", "tail", 50, 20, Anchor.PIVOT);
        for (int i = 1; i <= 4; i++) s.leg("torso", "leg" + i, 55);
        s.roll = 1.0;
        return s;
    }

    static RagSpec wolf() {
        RagSpec s = new RagSpec("wolf");
        s.body("torso", 1.0, "part0", "part6").body("head", 0.7, "head0").body("tail", 0.6, "part5");
        for (int i = 1; i <= 4; i++) s.body("leg" + i, 1.0, "part" + i);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 40, 30).cone("torso", "tail", 60, 20, Anchor.PIVOT);
        for (int i = 1; i <= 4; i++) s.leg("torso", "leg" + i, 55);
        s.roll = 1.0;
        return s;
    }

    static RagSpec fox() {
        RagSpec s = new RagSpec("fox");
        s.body("torso", 1.0, "part0").body("head", 0.7, "head0").body("tail", 0.6, "part0/tail");
        for (int i = 1; i <= 4; i++) s.body("leg" + i, 1.0, "part" + i);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 40, 30).cone("torso", "tail", 50, 20, Anchor.PIVOT);
        for (int i = 1; i <= 4; i++) s.leg("torso", "leg" + i, 55);
        s.roll = 1.0;
        return s;
    }

    /** Cats and ocelots: a tail in two. */
    static RagSpec cat() {
        RagSpec s = new RagSpec("cat");
        s.body("torso", 1.0, "part0").body("head", 0.7, "head0").body("tail1", 0.6, "part5").body("tail2", 0.6, "part6");
        for (int i = 1; i <= 4; i++) s.body("leg" + i, 1.0, "part" + i);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 40, 30).cone("torso", "tail1", 50, 20, Anchor.PIVOT).cone("tail1", "tail2", 50, 20, Anchor.PIVOT);
        for (int i = 1; i <= 4; i++) s.leg("torso", "leg" + i, 55);
        s.roll = 1.0;
        return s;
    }

    static RagSpec rabbit() {
        RagSpec s = new RagSpec("rabbit");
        s.body("torso", 1.0, "body", "tail").body("head", 0.7, "head", "right_ear", "left_ear", "nose")
                .body("right_hind", 1.0, "right_haunch", "right_hind_foot").body("left_hind", 1.0, "left_haunch", "left_hind_foot")
                .body("right_front", 1.0, "right_front_leg").body("left_front", 1.0, "left_front_leg");
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 35, 30)
                .cone("torso", "right_hind", 50, 20, Anchor.PIVOT).cone("torso", "left_hind", 50, 20, Anchor.PIVOT)
                .cone("torso", "right_front", 60, 20, Anchor.PIVOT).cone("torso", "left_front", 60, 20, Anchor.PIVOT);
        s.roll = 0.8;
        return s;
    }

    /** Llamas and traders' llamas (their chests on the body). */
    static RagSpec llama() {
        RagSpec s = new RagSpec("llama");
        s.body("torso", 1.0, "body", "right_chest", "left_chest").body("head", 0.7, "head");
        String[] legs = {"right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg"};
        for (String l : legs) s.body(l, 1.0, l);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 40, 30);
        for (String l : legs) s.leg("torso", l, 55);
        s.roll = 1.0;
        return s;
    }

    /** Iron golems: heavy, their long arms swinging from the tops of their shoulders. */
    static RagSpec ironGolem() {
        RagSpec s = new RagSpec("iron_golem");
        s.body("torso", 1.0, "body").body("head", 0.6, "head")
                .body("right_arm", 1.0, "right_arm").body("left_arm", 1.0, "left_arm")
                .body("right_leg", 1.0, "right_leg").body("left_leg", 1.0, "left_leg");
        s.root = "torso";
        s.headNames.add("head");
        s.upright("torso", "head", 30, 30, 20, 20, 40)
                .shoulder("torso", "right_arm", true).at(-11.0, -2.5, 0.0)
                .shoulder("torso", "left_arm", false).at(11.0, -2.5, 0.0)
                .hip("torso", "right_leg", true).hip("torso", "left_leg", false);
        s.tip = 0.8;
        return s;
    }

    /** Snow golems: three lumps of snow that come apart where they land, the pumpkin rolling off. */
    static RagSpec snowGolem() {
        RagSpec s = new RagSpec("snow_golem");
        s.body("lower", 1.0, "lower_body").body("upper", 1.0, "upper_body").body("head", 0.8, "head")
                .body("right_arm", 0.5, "right_arm").body("left_arm", 0.5, "left_arm");
        s.root = "lower";
        s.headNames.add("head");
        s.cone("lower", "upper", 25, 20).cone("upper", "head", 30, 30)
                .cone("upper", "right_arm", 60, 30, Anchor.PIVOT).cone("upper", "left_arm", 60, 30, Anchor.PIVOT);
        s.breakApart = true;
        s.tip = 0.9;
        return s;
    }

    static RagSpec allay() {
        RagSpec s = new RagSpec("allay");
        s.body("torso", 1.0, "body").body("head", 0.7, "head")
                .body("right_arm", 1.0, "body/right_arm").body("left_arm", 1.0, "body/left_arm")
                .body("right_wing", 0.3, "body/right_wing").body("left_wing", 0.3, "body/left_wing");
        s.root = "torso";
        s.headNames.add("head");
        s.neck("torso", "head")
                .cone("torso", "right_arm", 80, 30, Anchor.PIVOT).cone("torso", "left_arm", 80, 30, Anchor.PIVOT)
                .cone("torso", "right_wing", 45, 10, Anchor.PIVOT).cone("torso", "left_wing", 45, 10, Anchor.PIVOT);
        s.tip = 0.6;
        return s;
    }

    /** Bees: wings and three pairs of legs off the body, which it falls on its back on. */
    static RagSpec bee() {
        RagSpec s = new RagSpec("bee");
        s.body("body", 1.0, "part0/body").body("right_wing", 0.3, "part0/right_wing").body("left_wing", 0.3, "part0/left_wing")
                .body("front_legs", 0.6, "part0/front_legs").body("middle_legs", 0.6, "part0/middle_legs").body("back_legs", 0.6, "part0/back_legs");
        s.root = "body";
        s.headNames.add("body");
        s.cone("body", "right_wing", 50, 15, Anchor.PIVOT).cone("body", "left_wing", 50, 15, Anchor.PIVOT)
                .cone("body", "front_legs", 50, 15, Anchor.PIVOT).cone("body", "middle_legs", 50, 15, Anchor.PIVOT)
                .cone("body", "back_legs", 50, 15, Anchor.PIVOT);
        s.bellyUp = true;
        return s;
    }

    static RagSpec parrot() {
        RagSpec s = new RagSpec("parrot");
        s.body("torso", 1.0, "body", "right_leg", "left_leg").body("head", 0.8, "head").body("tail", 0.6, "tail")
                .body("right_wing", 0.6, "right_wing").body("left_wing", 0.6, "left_wing");
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 40, 30, Anchor.PIVOT).cone("torso", "tail", 40, 15)
                .cone("torso", "right_wing", 70, 20, Anchor.PIVOT).cone("torso", "left_wing", 70, 20, Anchor.PIVOT);
        s.tip = 0.6;
        return s;
    }

    static RagSpec axolotl() {
        RagSpec s = new RagSpec("axolotl");
        s.body("torso", 1.0, "part0").body("head", 0.8, "part0/head").body("tail", 0.6, "part0/tail");
        String[] legs = {"right_front_leg", "left_front_leg", "right_hind_leg", "left_hind_leg"};
        for (String l : legs) s.body(l, 0.6, "part0/" + l);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 30, 20, Anchor.PIVOT).cone("torso", "tail", 40, 15, Anchor.PIVOT);
        for (String l : legs) s.cone("torso", l, 60, 20, Anchor.PIVOT);
        s.roll = 0.8;
        return s;
    }

    /** Frogs: on their backs, legs in the air. */
    static RagSpec frog() {
        RagSpec s = new RagSpec("frog");
        s.body("torso", 1.0, "body").body("right_arm", 0.6, "body/right_arm").body("left_arm", 0.6, "body/left_arm")
                .body("right_leg", 0.8, "right_leg").body("left_leg", 0.8, "left_leg");
        s.root = "torso";
        s.headNames.add("torso");
        s.cone("torso", "right_arm", 60, 20, Anchor.PIVOT).cone("torso", "left_arm", 60, 20, Anchor.PIVOT)
                .cone("torso", "right_leg", 70, 20, Anchor.PIVOT).cone("torso", "left_leg", 70, 20, Anchor.PIVOT);
        s.bellyUp = true;
        return s;
    }

    /** Tadpoles: one wriggle, stiff. */
    static RagSpec tadpole() {
        RagSpec s = new RagSpec("tadpole");
        s.body("body", 1.0, "head0/body", "head0/tail", "part0");
        s.root = "body";
        s.headNames.add("body");
        s.bellyUp = true;
        s.floats = true;
        return s;
    }

    static RagSpec camel() {
        RagSpec s = new RagSpec("camel");
        s.body("torso", 1.0, "body").body("head", 0.7, "body/head").body("tail", 0.5, "body/tail");
        String[] legs = {"right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg"};
        for (String l : legs) s.body(l, 1.0, l);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 35, 30, Anchor.PIVOT).cone("torso", "tail", 40, 15, Anchor.PIVOT);
        for (String l : legs) s.leg("torso", l, 55);
        s.roll = 1.0;
        return s;
    }

    static RagSpec sniffer() {
        RagSpec s = new RagSpec("sniffer");
        s.body("torso", 1.0, "bone/body").body("head", 0.7, "bone/body/head");
        String[] legs = {"right_front_leg", "right_mid_leg", "right_hind_leg", "left_front_leg", "left_mid_leg", "left_hind_leg"};
        // stubby, solid legs (as light as the rest, the great body would drive them into the ground as it rolls)
        for (String l : legs) s.body(l, 2.0, "bone/" + l);
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 30, 20, Anchor.PIVOT);
        for (String l : legs) s.leg("torso", l, 45);
        s.roll = 0.9;
        return s;
    }

    static RagSpec strider() {
        RagSpec s = new RagSpec("strider");
        s.body("torso", 1.0, "body").body("right_leg", 1.0, "right_leg").body("left_leg", 1.0, "left_leg");
        s.root = "torso";
        s.headNames.add("torso");
        s.upright("torso", "right_leg", 80, 80, 30, 45, 20).upright("torso", "left_leg", 80, 80, 45, 30, 20);
        s.tip = 0.8;
        return s;
    }

    /** Squid and glow squid: eight tentacles going limp, the body keeling over on them. */
    static RagSpec squid() {
        RagSpec s = new RagSpec("squid");
        s.body("body", 1.0, "body");
        for (int i = 0; i < 8; i++) s.body("tentacle" + i, 0.6, "tentacle" + i);
        s.root = "body";
        s.headNames.add("body");
        for (int i = 0; i < 8; i++) s.cone("body", "tentacle" + i, 100, 20, Anchor.PIVOT);
        s.tone = 0.1;
        s.tip = 0.8;
        return s;
    }

    static RagSpec dolphin() {
        RagSpec s = new RagSpec("dolphin");
        s.body("torso", 1.0, "body").body("head", 0.8, "body/head").body("tail", 0.8, "body/tail").body("fluke", 0.6, "body/tail/tail_fin")
                .body("right_fin", 0.4, "body/right_fin").body("left_fin", 0.4, "body/left_fin");
        s.root = "torso";
        s.headNames.add("head");
        s.cone("torso", "head", 20, 10, Anchor.PIVOT).cone("torso", "tail", 35, 15, Anchor.PIVOT).cone("tail", "fluke", 35, 15, Anchor.PIVOT)
                .cone("torso", "right_fin", 40, 15, Anchor.PIVOT).cone("torso", "left_fin", 40, 15, Anchor.PIVOT);
        s.bellyUp = true;
        s.floats = true;
        return s;
    }

    static RagSpec cod() {
        RagSpec s = new RagSpec("cod");
        s.body("body", 1.0, "body", "head", "nose", "top_fin", "right_fin", "left_fin").body("tail", 0.6, "tail_fin");
        s.root = "body";
        s.headNames.add("body");
        s.cone("body", "tail", 40, 15, Anchor.PIVOT);
        s.bellyUp = true;
        s.floats = true;
        return s;
    }

    static RagSpec salmon() {
        RagSpec s = new RagSpec("salmon");
        s.body("front", 1.0, "body_front", "head", "right_fin", "left_fin").body("back", 1.0, "body_back").body("tail", 0.6, "body_back/back_fin");
        s.root = "front";
        s.headNames.add("front");
        s.cone("front", "back", 35, 15, Anchor.PIVOT).cone("back", "tail", 35, 15, Anchor.PIVOT);
        s.bellyUp = true;
        s.floats = true;
        return s;
    }

    /** Pufferfish and tropical fish: one stiff body, belly up. */
    static RagSpec fish() {
        RagSpec s = new RagSpec("fish");
        s.body("body", 1.0);
        s.root = "body";
        s.headNames.add("body");
        s.whole = true;
        s.bellyUp = true;
        s.floats = true;
        return s;
    }

    /** The smallest slimes and magma cubes (the bigger ones split instead): one cube. */
    static RagSpec slime(double pad) {
        RagSpec s = new RagSpec("slime");
        s.body("body", 1.0);
        s.root = "body";
        s.headNames.add("body");
        s.whole = true;
        s.pad = pad;
        return s;
    }

    /** Any other model: its parts with cubes as pieces, joined to the biggest (worked out from the model when it falls). */
    static RagSpec generic() {
        RagSpec s = new RagSpec("generic");
        s.auto = true;
        return s;
    }

    /** A generic body's pieces, once {@link RagRig} has looked at the model. */
    static RagSpec auto(List<String[]> groups, List<String> names, String root, List<String[]> joints) {
        RagSpec s = new RagSpec("generic");
        for (int i = 0; i < groups.size(); i++) s.body(names.get(i), 1.0, groups.get(i));
        s.root = root;
        for (String[] j : joints) s.cone(j[0], j[1], 50, 25);
        return s;
    }
}
