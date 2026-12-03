package com.explorationremix.client.combat;

import com.explorationremix.combat.swing.SwingKind;
import net.minecraft.util.Mth;

/**
 * Players' swings seen from outside, the whole body behind each one (2026-12-03, Taran: "make the player attack animations
 * look more natural in third person"), with no drawing in it. Where 0.36.4 turned only the chest and the swinging arm
 * between two poses, every swing now moves the body as a fighter's does:
 * <ul>
 * <li>the wind-up coils it: hips and shoulders turned back behind the blade, the weight rocked onto the back foot;</li>
 * <li>the cut uncoils it from the ground up, the hips first, then the chest, then the arm, the blade last, a short step
 * going through with it;</li>
 * <li>the free hand counters the blade, reaching forward as it is drawn back and pulled back as it goes through;</li>
 * <li>the blade carries on past the end of the cut, and the body settles back from there while the chain waits for the
 * next press;</li>
 * <li>the head stays on what the player looks at, nodding into the blow, and a blow aimed low bends the body to it.</li>
 * </ul>
 * The sword's light chain sweeps as first person shows it: a slash down from over the blade shoulder to the other hip, a
 * backhand rising back across, an overhead chop. Its strong attack is a lunge, the back leg long behind it; an axe's is
 * its two-handed heave, bent deep into the blow; a jump attack rides with the knees drawn up and lands into a crouch.
 * Bare hands and other items (which keep vanilla's attack) strike their own way: a jab, a pick's chop, a shovel's or a
 * trident's thrust, a short forehand.
 *
 * <p>A pose is a set of channels ({@link #N}): parts of the model (radians, for a right-handed player; the left-handed
 * mirror them) and the whole body bent at its hips (degrees, and blocks for the sink), which PlayerMotion carries on its
 * springs. Each swing's poses are keyed (drawn back, the middle of the cut as it lands, the end of the cut, settled) and
 * each group of channels runs a little ahead of or behind the arm ({@link #lead}), so the body moves in a chain rather
 * than all at once.
 */
public final class SwingStance {
    private SwingStance() {}

    // ------------------------------------------------------------------------------------------------ channels

    /**
     * The blade arm (radians, the right arm's own turns for a right-handed player: x below 0 raises it forward, y below 0
     * brings it in across the body, z above 0 out to the side; as the hips are bent, not the chest, whose turn carries the
     * shoulder round and leaves the arm's aim be), and its shoulder pushed back (model pixels, below 0 forward).
     */
    public static final int ARM_X = 0, ARM_Y = 1, ARM_Z = 2, ARM_FWD = 3;
    /** The free arm, in its own turns (the left arm's for a right-handed player: y above 0 brings it in, z below 0 out). */
    public static final int OFF_X = 4, OFF_Y = 5, OFF_Z = 6;
    /** The chest turned on the hips (radians, the body's yRot; above 0 turns the blade shoulder back). */
    public static final int CHEST = 7;
    /** The legs: the blade side's and the other's swing (radians, above 0 the foot goes back), and both spread apart. */
    public static final int LEG_MAIN = 8, LEG_OFF = 9, LEG_OUT = 10;
    /** The head's nod (radians, above 0 the chin goes down), on top of where it looks. */
    public static final int NOD = 11;
    /**
     * The blade in the fist (BladeGrip): its wrist and its roll about its own length (radians), and its turn about the
     * arm's side axis, a share of the arm's raise ({@link #GRIP}, so a raised arm's blade comes round toward its line) and
     * a turn of its own ({@link #TURN}).
     */
    public static final int WRIST = 12, GRIP = 13, TURN = 14, ROLL = 15;
    /**
     * The whole body bent at its hips (degrees, as PlayerMotion bends it): forward, turned toward the blade side (a
     * forehand's coil) and leaning over toward the free side; and let down (blocks), the knees giving.
     */
    public static final int LEAN = 16, TWIST = 17, TILT = 18, SINK = 19;
    public static final int N = 20;

    /** The channels' groups, by how far ahead of the arm they move. */
    public static final int G_CORE = 0, G_LEGS = 1, G_CHEST = 2, G_ARM = 3, G_BLADE = 4;
    private static final int[] GROUP = new int[N];

    static {
        for (int c : new int[]{LEAN, TWIST, TILT, SINK}) GROUP[c] = G_CORE;
        for (int c : new int[]{LEG_MAIN, LEG_OFF, LEG_OUT}) GROUP[c] = G_LEGS;
        for (int c : new int[]{CHEST, OFF_X, OFF_Y, OFF_Z}) GROUP[c] = G_CHEST;
        for (int c : new int[]{ARM_X, ARM_Y, ARM_Z, ARM_FWD, NOD}) GROUP[c] = G_ARM;
        for (int c : new int[]{WRIST, GRIP, TURN, ROLL}) GROUP[c] = G_BLADE;
    }

    /**
     * How far ahead of the arm each group moves (ticks): the hips lead (and ride PlayerMotion's springs, which lag them
     * back about a tick), the legs step just before the blow, the chest and the free arm a little before the blade arm,
     * and the blade's own turn in the fist comes last, whipping through.
     */
    static final float[] LEAD = {1.5F, 1.0F, 0.5F, 0.0F, -0.3F};

    static float lead(int channel) { return LEAD[GROUP[channel]]; }

    /** The group channel {@code c} moves with. */
    public static int groupOf(int c) { return GROUP[c]; }

    // ------------------------------------------------------------------------------------------------ poses

    /** One keyed pose: every channel's value. */
    public static final class Pose {
        final float[] v = new float[N];

        Pose() {}

        Pose(Pose o) { System.arraycopy(o.v, 0, v, 0, N); }

        public float get(int c) { return v[c]; }

        Pose set(int c, float x) {
            v[c] = x;
            return this;
        }

        /**
         * The blade arm raised {@code x}, pointing {@code yaw} off straight ahead (radians, above 0 out to the blade side)
         * and out {@code z}, as the player looks, however the hips are bent (set them first): its own turns are worked out
         * from the hips' twist and lean, so a jab or a thrust drives straight at what the player looks at.
         */
        Pose arm(float x, float yaw, float z) {
            v[ARM_X] = x - v[LEAN] * Mth.DEG_TO_RAD;
            v[ARM_Y] = yaw - v[TWIST] * Mth.DEG_TO_RAD;
            v[ARM_Z] = z;
            return this;
        }

        /**
         * The blade arm on cut {@code c}'s plane, swept round to {@code x} in it, the blade in the fist {@code beta} degrees
         * behind the arm's line on the sweep (below 0 ahead of it, whipped through): flat in the plane, so its edge leads.
         */
        Pose cut(Cut c, float x, float beta) {
            v[ARM_X] = x;
            v[ARM_Y] = c.y;
            v[ARM_Z] = c.z;
            v[GRIP] = v[ROLL] = v[WRIST] = 0.0F;
            v[TURN] = IN_LINE + beta * Mth.DEG_TO_RAD * c.sweep;
            return this;
        }

        /** The blade held straight out ahead as the player looks, wherever the arm is (set the hips first): a thrust's point. */
        Pose point() {
            v[GRIP] = 1.0F;
            v[TURN] = POINT + v[LEAN] * Mth.DEG_TO_RAD;
            v[ROLL] = v[WRIST] = 0.0F;
            return this;
        }

        Pose off(float x, float y, float z) {
            v[OFF_X] = x;
            v[OFF_Y] = y;
            v[OFF_Z] = z;
            return this;
        }

        Pose legs(float main, float other, float out) {
            v[LEG_MAIN] = main;
            v[LEG_OFF] = other;
            v[LEG_OUT] = out;
            return this;
        }

        Pose core(float lean, float twist, float tilt, float sink) {
            v[LEAN] = lean;
            v[TWIST] = twist;
            v[TILT] = tilt;
            v[SINK] = sink;
            return this;
        }

        Pose blade(float grip, float turn, float roll, float wrist) {
            v[GRIP] = grip;
            v[TURN] = turn;
            v[ROLL] = roll * Mth.DEG_TO_RAD;
            v[WRIST] = wrist;
            return this;
        }

        /** A copy, then changed. */
        Pose with(int c, float x) { return new Pose(this).set(c, x); }
    }

    /** One swing's keys: drawn back, the middle of its cut (as it lands), the end of the cut, and settled after it. */
    record Keys(Pose drawn, Pose mid, Pose follow, Pose settled) {}

    /**
     * The blade's turn in the fist that lays it along the arm (radians, as BladeGrip turns it; 0 is vanilla's, the blade
     * standing out ahead of the fist), and the turn that points it straight ahead of a hanging arm.
     */
    static final float IN_LINE = -1.44385F, POINT = IN_LINE + Mth.HALF_PI;

    /**
     * One cut's plane: the blade arm's own y and z turns (radians), which it keeps all through the cut while it sweeps
     * round about its own x, so the hand, and the blade flat in the plane with it, sweep one clean arc edge first (the arm's
     * x axis is the plane's normal however far round it is); and which way it sweeps (1: its x rising, the arm coming
     * down from overhead; -1 rising).
     */
    record Cut(float y, float z, float sweep) {}

    /** A pose being built: every channel at rest, the chest and hips first (the arm's yaw is worked out from them). */
    private static Pose p(float chest, float lean, float twist, float tilt, float sink) {
        Pose q = new Pose();
        q.v[CHEST] = chest;
        return q.core(lean, twist, tilt, sink);
    }

    // The sword's light chain, as first person shows it: a slash from over the blade shoulder down across to the other
    // hip, the step going through with it; a backhand rising from there back up across to high on the blade side; an
    // overhead chop down the middle, lunging in. Each sweeps one plane (worked out from where the hand should be at each
    // key as the player sees it, through the hips' bend there), the blade cocked back behind the arm as it is drawn and
    // whipped through ahead of it at the end, flat in the plane so its edge leads (Taran 2026-12-02).
    static final Cut SLASH_CUT = new Cut(-0.107F, -0.489F, 1.0F);
    static final Keys SLASH = new Keys(
            p(0.5F, -3.0F, 14.0F, -2.0F, 0.0F).cut(SLASH_CUT, -3.231F, 60.0F).off(-0.85F, 0.1F, -0.12F).legs(0.18F, -0.12F, 0.0F)
                    .set(NOD, -0.04F),
            p(0.0F, 5.0F, -5.0F, 1.0F, 0.0F).cut(SLASH_CUT, -1.731F, 12.0F).off(-0.35F, -0.15F, -0.2F).legs(-0.12F, 0.08F, 0.0F)
                    .set(NOD, 0.05F),
            p(-0.55F, 10.0F, -20.0F, 3.0F, 0.02F).cut(SLASH_CUT, -1.046F, -30.0F).off(0.45F, -0.2F, -0.3F)
                    .legs(-0.32F, 0.25F, 0.0F).set(ARM_FWD, -1.0F).set(NOD, 0.12F),
            p(-0.45F, 8.0F, -15.0F, 2.0F, 0.015F).cut(SLASH_CUT, -1.134F, -18.0F).off(0.3F, -0.15F, -0.25F)
                    .legs(-0.3F, 0.24F, 0.0F).set(ARM_FWD, -0.8F).set(NOD, 0.07F));
    static final Cut BACKHAND_CUT = new Cut(-0.031F, -0.680F, -1.0F);
    static final Keys BACKHAND = new Keys(
            p(-0.6F, 4.0F, -18.0F, 2.0F, 0.01F).cut(BACKHAND_CUT, -0.946F, 55.0F).off(0.3F, -0.1F, -0.25F)
                    .legs(-0.3F, 0.24F, 0.0F).set(ARM_FWD, -0.5F).set(NOD, 0.06F),
            p(0.05F, 2.0F, 0.0F, 0.0F, 0.0F).cut(BACKHAND_CUT, -1.668F, 12.0F).off(-0.3F, 0.1F, -0.15F).legs(-0.28F, 0.22F, 0.0F)
                    .set(NOD, 0.02F),
            p(0.5F, -4.0F, 16.0F, -2.0F, 0.0F).cut(BACKHAND_CUT, -2.370F, -28.0F).off(-0.7F, 0.25F, -0.05F)
                    .legs(-0.22F, 0.2F, 0.0F).set(NOD, -0.06F),
            p(0.4F, -2.0F, 12.0F, -1.5F, 0.0F).cut(BACKHAND_CUT, -2.237F, -16.0F).off(-0.6F, 0.2F, -0.05F)
                    .legs(-0.22F, 0.2F, 0.0F).set(NOD, -0.03F));
    static final Cut CHOP_CUT = new Cut(-0.171F, 0.035F, 1.0F);
    static final Keys CHOP = new Keys(
            p(0.2F, -7.0F, 6.0F, 0.0F, 0.0F).cut(CHOP_CUT, -3.486F, 60.0F).off(-1.0F, 0.15F, -0.05F).legs(-0.2F, 0.18F, 0.0F)
                    .set(NOD, -0.08F),
            p(0.0F, 6.0F, 0.0F, 0.0F, 0.0F).cut(CHOP_CUT, -1.934F, 10.0F).off(-0.3F, 0.0F, -0.15F).legs(-0.3F, 0.26F, 0.0F)
                    .set(NOD, 0.06F),
            p(-0.1F, 16.0F, -4.0F, 0.0F, 0.05F).cut(CHOP_CUT, -0.995F, -35.0F).off(0.55F, -0.1F, -0.25F)
                    .legs(-0.42F, 0.36F, 0.0F).set(ARM_FWD, -1.5F).set(NOD, 0.18F),
            p(-0.08F, 12.0F, -3.0F, 0.0F, 0.035F).cut(CHOP_CUT, -1.137F, -25.0F).off(0.4F, -0.08F, -0.2F)
                    .legs(-0.4F, 0.34F, 0.0F).set(ARM_FWD, -1.2F).set(NOD, 0.12F));

    // A sword's strong attack: drawn back low at the hip, its point on the quarry, the free hand reaching for it and the
    // weight back on the blade side's foot, trembling as it fills; then driven straight out in a lunge, the back leg long
    // behind, the free arm thrown back. The arm and the point stay on where the player looks however the body bends, and
    // the arm drives straight out (its middle key half way, so the cut has no swing of its own to whip it faster).
    static final Keys THRUST = new Keys(
            p(0.6F, -4.0F, 22.0F, -3.0F, 0.0F).arm(0.3F, -0.1F, 0.15F).off(-1.25F, 0.15F, 0.0F).legs(0.36F, -0.34F, 0.0F)
                    .set(ARM_FWD, 2.0F).set(NOD, 0.06F).point(),
            p(-0.1F, 12.0F, -6.0F, 1.0F, 0.03F).arm(-0.556F, 0.0F, 0.04F).off(-0.3F, 0.0F, -0.15F).legs(0.5F, -0.55F, 0.0F)
                    .set(ARM_FWD, -1.5F).set(NOD, 0.05F).point(),
            p(-0.4F, 20.0F, -16.0F, 3.0F, 0.06F).arm(-1.55F, 0.0F, 0.0F).off(0.65F, -0.1F, -0.35F).legs(0.6F, -0.62F, 0.0F)
                    .set(ARM_FWD, -3.0F).set(NOD, 0.05F).point(),
            p(-0.35F, 16.0F, -13.0F, 2.0F, 0.05F).arm(-1.5F, 0.0F, 0.0F).off(0.5F, -0.08F, -0.3F).legs(0.58F, -0.6F, 0.0F)
                    .set(ARM_FWD, -2.6F).set(NOD, 0.04F).point());

    // An axe's two-handed heave (its strong attack) and slam (its jump attack): the axe up overhead, leaning back under it,
    // then brought down before the body as it bends deep into the blow, the legs set wide. The blade arm keeps in toward
    // the middle all through, so the other hand can take the handle beside it (SwingPoses aims its arm there).
    static final Cut HEAVE_CUT = new Cut(-0.415F, 0.348F, 1.0F);
    static final Keys HEAVE = new Keys(
            p(0.0F, -12.0F, 4.0F, 0.0F, 0.0F).cut(HEAVE_CUT, -3.204F, 60.0F).legs(0.25F, -0.3F, 0.08F).set(NOD, -0.06F),
            p(0.0F, 10.0F, 0.0F, 0.0F, 0.03F).cut(HEAVE_CUT, -2.056F, 10.0F).legs(0.38F, -0.42F, 0.09F).set(NOD, 0.08F),
            p(0.0F, 32.0F, -3.0F, 0.0F, 0.07F).cut(HEAVE_CUT, -1.414F, -35.0F).legs(0.45F, -0.5F, 0.1F)
                    .set(ARM_FWD, -1.6F).set(NOD, 0.25F),
            p(0.0F, 27.0F, -2.0F, 0.0F, 0.06F).cut(HEAVE_CUT, -1.476F, -30.0F).legs(0.44F, -0.48F, 0.1F)
                    .set(ARM_FWD, -1.3F).set(NOD, 0.2F));

    // A sword's jump attack: the blade raised high over the blade shoulder while the knees are drawn up in the air, the
    // free arm out for balance; brought straight down as the player lands, into a deep crouch, the blade in the ground
    // just ahead.
    static final Cut SMASH_CUT = new Cut(-0.114F, -0.001F, 1.0F);
    static final Keys SMASH = new Keys(
            p(0.1F, -8.0F, 4.0F, 0.0F, 0.0F).cut(SMASH_CUT, -3.413F, 60.0F).off(-0.55F, 0.0F, -0.5F).legs(-0.55F, -0.3F, 0.05F)
                    .set(NOD, -0.05F),
            p(0.0F, 12.0F, 0.0F, 0.0F, 0.04F).cut(SMASH_CUT, -1.981F, 10.0F).off(-0.1F, 0.0F, -0.45F).legs(-0.4F, 0.3F, 0.04F)
                    .set(NOD, 0.1F),
            p(-0.1F, 30.0F, -4.0F, 0.0F, 0.08F).cut(SMASH_CUT, -1.161F, -40.0F).off(0.4F, -0.1F, -0.45F)
                    .legs(-0.45F, 0.4F, 0.05F).set(ARM_FWD, -1.8F).set(NOD, 0.25F),
            p(-0.08F, 26.0F, -3.0F, 0.0F, 0.07F).cut(SMASH_CUT, -1.168F, -35.0F).off(0.3F, -0.1F, -0.4F)
                    .legs(-0.44F, 0.38F, 0.05F).set(ARM_FWD, -1.5F).set(NOD, 0.2F));
    static final Keys SLAM = new Keys(
            HEAVE.drawn().with(LEG_MAIN, -0.5F).with(LEG_OFF, -0.32F).with(LEG_OUT, 0.06F),
            HEAVE.mid(), HEAVE.follow(), HEAVE.settled());

    /** The keys of a timed swing: its kind, its place in the chain, and whether it is an axe's. */
    static Keys keys(SwingKind kind, int combo, int chain, boolean axe) {
        if (kind == SwingKind.JUMP) return axe ? SLAM : SMASH;
        if (kind == SwingKind.STRONG) return axe ? HEAVE : THRUST;
        if (combo >= chain - 1) return CHOP;
        return combo % 2 == 0 ? SLASH : BACKHAND;
    }

    // ------------------------------------------------------------------------------------------------ strikes

    /**
     * A blow with anything but a sword or an axe (vanilla's own attack, which lands the moment it is pressed): a jab with
     * a bare fist, a pickaxe's or a hoe's chop, a shovel's or a trident's thrust, any other item's short forehand.
     */
    public enum Strike {
        PUNCH, CHOP, JAB, FOREHAND;

        public static Strike of(int ordinal) { return values()[Math.max(0, Math.min(values().length - 1, ordinal))]; }
    }

    /** A strike's times (ticks): drawn back by, landing (the middle of its blow), the end of its blow, held to, back by. */
    record StrikeTimes(float drawn, float land, float end, float hold, float back) {}

    static final StrikeTimes PUNCH_T = new StrikeTimes(0.8F, 1.6F, 2.4F, 3.6F, 8.0F);
    static final StrikeTimes CHOP_T = new StrikeTimes(1.4F, 2.4F, 3.4F, 4.8F, 9.5F);
    static final StrikeTimes JAB_T = new StrikeTimes(1.0F, 1.8F, 2.8F, 4.0F, 8.5F);
    static final StrikeTimes FOREHAND_T = new StrikeTimes(1.2F, 2.2F, 3.2F, 4.4F, 9.0F);

    // A jab: the fist cocked by the chin, then driven straight out from the shoulder with the chest turning in behind it,
    // the other fist kept up by the chin all along.
    static final Keys PUNCH = new Keys(
            p(0.2F, -1.0F, 4.0F, 0.0F, 0.0F).arm(-1.05F, -0.05F, 0.0F).off(-1.2F, 0.55F, 0.0F).legs(0.04F, -0.04F, 0.0F)
                    .set(ARM_FWD, 0.8F),
            p(-0.15F, 3.0F, -4.0F, 0.0F, 0.0F).arm(-1.45F, -0.1F, 0.0F).off(-1.25F, 0.55F, 0.0F).legs(-0.02F, 0.02F, 0.0F)
                    .set(ARM_FWD, -1.0F).set(NOD, 0.03F),
            p(-0.35F, 5.0F, -10.0F, 1.0F, 0.0F).arm(-1.55F, -0.12F, 0.0F).off(-1.3F, 0.6F, -0.05F).legs(-0.06F, 0.05F, 0.0F)
                    .set(ARM_FWD, -2.4F).set(NOD, 0.05F),
            p(-0.28F, 4.0F, -8.0F, 1.0F, 0.0F).arm(-1.45F, -0.1F, 0.0F).off(-1.25F, 0.58F, -0.05F).legs(-0.05F, 0.04F, 0.0F)
                    .set(ARM_FWD, -1.8F).set(NOD, 0.04F));
    // A pickaxe's or a hoe's chop: raised over the shoulder, its head back, and brought down on what is before it.
    static final Cut PICK_CUT = new Cut(-0.085F, -0.080F, 1.0F);
    static final Keys PICK = new Keys(
            p(0.3F, -3.0F, 8.0F, -1.0F, 0.0F).cut(PICK_CUT, -3.604F, 50.0F).off(-0.6F, 0.05F, -0.1F).legs(0.1F, -0.08F, 0.0F)
                    .set(NOD, -0.03F),
            p(0.0F, 4.0F, 0.0F, 0.0F, 0.0F).cut(PICK_CUT, -1.885F, 10.0F).off(-0.2F, 0.0F, -0.15F).legs(-0.05F, 0.04F, 0.0F)
                    .set(NOD, 0.04F),
            p(-0.25F, 10.0F, -8.0F, 1.0F, 0.02F).cut(PICK_CUT, -1.159F, -25.0F).off(0.3F, -0.05F, -0.2F)
                    .legs(-0.14F, 0.12F, 0.0F).set(ARM_FWD, -1.0F).set(NOD, 0.1F),
            p(-0.2F, 8.0F, -6.0F, 1.0F, 0.015F).cut(PICK_CUT, -1.240F, -15.0F).off(0.2F, -0.05F, -0.15F)
                    .legs(-0.12F, 0.1F, 0.0F).set(ARM_FWD, -0.8F).set(NOD, 0.07F));
    // A shovel's or a trident's thrust: drawn back at the hip, driven out, its point forward.
    static final Keys THRUST_SHORT = new Keys(
            p(0.35F, -2.0F, 10.0F, -1.0F, 0.0F).arm(0.2F, -0.1F, 0.12F).off(-0.9F, 0.15F, 0.0F).legs(0.15F, -0.15F, 0.0F)
                    .set(ARM_FWD, 1.5F).point(),
            p(-0.05F, 6.0F, -4.0F, 0.0F, 0.0F).arm(-1.3F, 0.0F, 0.02F).off(-0.3F, 0.0F, -0.1F).legs(0.05F, -0.08F, 0.0F)
                    .set(ARM_FWD, -1.2F).point(),
            p(-0.3F, 10.0F, -10.0F, 1.0F, 0.02F).arm(-1.5F, 0.0F, 0.0F).off(0.35F, -0.05F, -0.25F).legs(-0.12F, 0.1F, 0.0F)
                    .set(ARM_FWD, -2.4F).set(NOD, 0.04F).point(),
            p(-0.25F, 8.0F, -8.0F, 1.0F, 0.015F).arm(-1.45F, 0.0F, 0.0F).off(0.25F, -0.05F, -0.2F).legs(-0.1F, 0.08F, 0.0F)
                    .set(ARM_FWD, -2.0F).set(NOD, 0.03F).point());
    // Anything else: a short forehand, from beside the blade shoulder across to the other side.
    static final Cut SWAT_CUT = new Cut(-0.084F, -1.181F, 1.0F);
    static final Keys SWAT = new Keys(
            p(0.3F, -2.0F, 8.0F, -1.0F, 0.0F).cut(SWAT_CUT, -3.354F, 40.0F).off(-0.6F, 0.1F, -0.1F).legs(0.08F, -0.06F, 0.0F),
            p(0.0F, 3.0F, -2.0F, 0.0F, 0.0F).cut(SWAT_CUT, -1.688F, 10.0F).off(-0.25F, 0.0F, -0.15F).legs(-0.04F, 0.03F, 0.0F)
                    .set(NOD, 0.03F),
            p(-0.3F, 6.0F, -10.0F, 1.0F, 0.0F).cut(SWAT_CUT, -1.027F, -20.0F).off(0.3F, -0.1F, -0.2F).legs(-0.1F, 0.08F, 0.0F)
                    .set(ARM_FWD, -0.6F).set(NOD, 0.06F),
            p(-0.25F, 5.0F, -8.0F, 1.0F, 0.0F).cut(SWAT_CUT, -1.049F, -12.0F).off(0.2F, -0.08F, -0.15F)
                    .legs(-0.08F, 0.06F, 0.0F).set(ARM_FWD, -0.5F).set(NOD, 0.04F));

    static Keys keys(Strike s) {
        return switch (s) {
            case PUNCH -> PUNCH;
            case CHOP -> PICK;
            case JAB -> THRUST_SHORT;
            default -> SWAT;
        };
    }

    static StrikeTimes times(Strike s) {
        return switch (s) {
            case PUNCH -> PUNCH_T;
            case CHOP -> CHOP_T;
            case JAB -> JAB_T;
            default -> FOREHAND_T;
        };
    }

    // ------------------------------------------------------------------------------------------------ timing

    /** After the swing's hold, the body is back to rest in this long (ticks): a little longer than the hand's in first person. */
    static final float BACK = 5.5F;
    /** A swing that starts from rest blends in from vanilla's pose over at most this long (ticks), as fast as its wind-up. */
    static final float BLEND_IN = 3.0F;

    /** How far through each part of a swing it is at one moment: the wind-up, the cut, the settle after it, the way back. */
    record Phase(float windup, float cut, float settle, float back) {}

    /** The phases of timed swing {@code s} {@code tau} ticks in. */
    static Phase phase(SwingAnim.Shape s, float tau) {
        SwingAnim.Phase ph = SwingAnim.phase(s, tau);
        float cutEnd, holdEnd;
        if (s.kind() == SwingKind.JUMP) {
            if (s.waiting()) return new Phase(ph.windup(), 0.0F, 0.0F, 0.0F);
            cutEnd = s.land() + SwingAnim.JUMP_TAIL;
            holdEnd = s.land() + Math.max(SwingAnim.JUMP_TAIL, s.hold());
        } else {
            cutEnd = s.land() + SwingAnim.tail(s);
            holdEnd = Math.max(cutEnd, s.land() + s.hold());
        }
        float settle = holdEnd > cutEnd ? Mth.clamp((tau - cutEnd) / (holdEnd - cutEnd), 0.0F, 1.0F) : (tau >= cutEnd ? 1.0F : 0.0F);
        float back = Mth.clamp((tau - holdEnd) / BACK, 0.0F, 1.0F);
        return new Phase(ph.windup(), ph.cut(), settle, back);
    }

    /**
     * From a timed swing's start until its body is back at rest (ticks): its blade group, which runs last, too; a jump
     * attack still waiting: never.
     */
    public static float length(SwingAnim.Shape s) {
        if (s.waiting()) return Float.MAX_VALUE;
        float cutEnd = s.land() + (s.kind() == SwingKind.JUMP ? SwingAnim.JUMP_TAIL : SwingAnim.tail(s));
        return Math.max(cutEnd, s.land() + s.hold()) + BACK - LEAD[G_BLADE];
    }

    /** The phases of a strike {@code tau} ticks in. */
    static Phase phase(StrikeTimes t, float tau) {
        float w = Mth.clamp(tau / t.drawn, 0.0F, 1.0F);
        float c = Mth.clamp((tau - t.drawn) / (t.end - t.drawn), 0.0F, 1.0F);
        float s = Mth.clamp((tau - t.end) / Math.max(0.5F, t.hold - t.end), 0.0F, 1.0F);
        float b = Mth.clamp((tau - t.hold) / (t.back - t.hold), 0.0F, 1.0F);
        return new Phase(w, c, s, b);
    }

    // ------------------------------------------------------------------------------------------------ evaluation

    /** The groups' leads come in over this long from a swing's start (ticks), so nothing jumps ahead the moment it starts. */
    static final float LEAD_IN = 2.0F;

    /**
     * Where a swing started from: the pose shown when it began (every channel, and how much of each group showed), or
     * nothing (it blends in from vanilla's pose as it winds up).
     */
    public record From(float[] v, float[] weights) {
        public static final From NONE = new From(new float[N], new float[5]);

        public float weight(int group) { return weights[group]; }
    }

    /**
     * What else shapes a pose: how far the player looks down (radians, below 0 up; a blow aimed low bends the body to it
     * and the arm cuts lower), the game's time (ticks, for a strong attack's tremble and a jump attack's sway in the air)
     * and how big the body's part in it is (the client's motion scale).
     */
    public record Context(float aim, float time, float scale) {
        public static final Context PLAIN = new Context(0.0F, 0.0F, 1.0F);
    }

    /** Group {@code g}'s own time {@code tau} ticks in: ahead of the arm or behind it by its lead, once the swing is under way. */
    static float groupTime(int g, float tau, float leadScale) {
        return Math.max(0.0F, tau + LEAD[g] * leadScale * Math.min(1.0F, tau / LEAD_IN));
    }

    /**
     * Timed swing {@code s}'s pose {@code tau} ticks in, from where the one before it left off: every channel into
     * {@code out} (the first {@link #N}), and how much of it shows, by group ({@code weights}, 0 to 1 each: vanilla's own
     * pose shows the rest). {@code combo} is its place in the chain now, {@code lightCombo} the light swing's it began
     * as (a light swing that turned heavy leaves from where its own wind-up had got to). Before {@link #finish}.
     */
    public static void swing(SwingAnim.Shape s, boolean axe, int chain, int combo, int lightCombo, From from, float tau, Context cx,
                             float[] out, float[] weights) {
        Keys k = keys(s.kind(), s.kind().heavy() ? 0 : combo, chain, axe);
        Keys was = keys(s.was(), lightCombo, chain, axe);
        boolean turned = s.kind().heavy() && s.upgradeAt() >= 0.0F;
        SwingAnim.Shape light = turned ? new SwingAnim.Shape(s.was(), null, s.was(), null, s.wasLand(), -1.0F, s.wasLand(), 0.0F) : null;
        for (int g = 0; g < 5; g++) {
            float t = groupTime(g, tau, 1.0F);
            Phase ph = phase(s, t);
            // the wind-up: from where it started to drawn back (a heavy one by way of the light wind-up it began as)
            float w;
            if (turned) {
                float before = SwingAnim.easeOut(phase(light, Math.min(t, s.upgradeAt())).windup());
                float k2 = t >= s.upgradeAt() ? SwingAnim.easeOut(SwingAnim.risen(s, t)) : 0.0F;
                fill(g, out, from, was.drawn, before);
                lerpTo(g, out, k.drawn, k2);
                w = Mth.lerp(Math.min(1.0F, before * fastIn(light)), from.weights[g], 1.0F);
            } else {
                float e = SwingAnim.easeOut(ph.windup());
                fill(g, out, from, k.drawn, e);
                w = Mth.lerp(Math.min(1.0F, e * fastIn(s)), from.weights[g], 1.0F);
            }
            if (ph.cut() <= 0.0F) {
                if (s.kind() == SwingKind.STRONG) tremble(g, out, t, s.land(), cx.time, axe);
                else if (s.kind() == SwingKind.JUMP) sway(g, out, t, s.upgradeAt(), cx.time);
            } else {
                float c = switch (s.kind()) {
                    case LIGHT -> SwingAnim.easeInOut(ph.cut());
                    case STRONG -> SwingAnim.heave(s) ? 1.0F - (1.0F - ph.cut()) * (1.0F - ph.cut()) : SwingAnim.easeOut(ph.cut());
                    case JUMP -> 1.0F - (1.0F - ph.cut()) * (1.0F - ph.cut());
                };
                curve(g, out, k.mid, k.follow, c);
                if (ph.settle() > 0.0F) lerpTo(g, out, k.settled, SwingAnim.smooth(ph.settle()));
                // a blow aimed low comes down onto it
                aim(g, out, cx.aim, c);
                w = 1.0F;
            }
            weights[g] = w * (1.0F - SwingAnim.smooth(ph.back()));
        }
    }

    /**
     * How quickly a swing from rest blends in from vanilla's pose: within {@link #BLEND_IN} ticks however long its wind-up
     * (a strong attack's draw is long, and its arm must still be seen to start up at once).
     */
    private static float fastIn(SwingAnim.Shape s) {
        float windup = s.kind() == SwingKind.JUMP ? SwingAnim.JUMP_RISE : Math.max(0.5F, s.land() - SwingAnim.lead(s));
        return Math.max(1.0F, windup / BLEND_IN);
    }

    /** A strike's pose {@code tau} ticks in (as {@link #swing}). */
    public static void strike(Strike st, From from, float tau, Context cx, float[] out, float[] weights) {
        Keys k = keys(st);
        StrikeTimes tt = times(st);
        for (int g = 0; g < 5; g++) {
            // a strike is quick: its parts run only a little ahead of one another
            float t = groupTime(g, tau, 0.5F);
            Phase ph = phase(tt, t);
            float e = SwingAnim.easeOut(ph.windup());
            fill(g, out, from, k.drawn, e);
            float w = Mth.lerp(e, from.weights[g], 1.0F);
            if (ph.cut() > 0.0F) {
                float c = SwingAnim.easeOut(ph.cut());
                curve(g, out, k.mid, k.follow, c);
                if (ph.settle() > 0.0F) lerpTo(g, out, k.settled, SwingAnim.smooth(ph.settle()));
                aim(g, out, cx.aim, c);
                w = 1.0F;
            }
            weights[g] = w * (1.0F - SwingAnim.smooth(ph.back()));
        }
    }

    /** From a strike's start until the body is back at rest (ticks): its blade group, which runs last, too. */
    public static float length(Strike st) { return times(st).back - LEAD[G_BLADE] * 0.5F; }

    /** When a strike's blow lands (ticks in): the middle of its blow. */
    static float land(Strike st) { return times(st).land; }

    /**
     * A sword held up in guard (SwingPoses), as a swing's pose to start from, {@code up} of the way raised: the chest
     * turned a touch, the arm raised and brought in across the body (its yRot turned with the chest, as the guard poses
     * it), the blade as it sits in the fist.
     */
    public static From guard(float up) {
        float[] v = new float[N], w = new float[5];
        v[CHEST] = SwingAnim.GUARD_BODY.twist();
        v[ARM_X] = SwingAnim.GUARD_BODY.armX();
        v[ARM_Y] = SwingAnim.GUARD_BODY.armY() + SwingAnim.GUARD_BODY.twist();
        v[ARM_Z] = SwingAnim.GUARD_BODY.armZ();
        w[G_CHEST] = w[G_ARM] = w[G_BLADE] = Mth.clamp(up, 0.0F, 1.0F);
        return new From(v, w);
    }

    /** Channels of group {@code g} from {@code from} to {@code to}, {@code k} of the way (from nothing: straight to it). */
    private static void fill(int g, float[] out, From from, Pose to, float k) {
        boolean none = from.weights[g] <= 0.0F;
        for (int c = 0; c < N; c++) {
            if (GROUP[c] != g) continue;
            out[c] = none ? to.v[c] : Mth.lerp(k, from.v[c], to.v[c]);
        }
    }

    private static void lerpTo(int g, float[] out, Pose to, float k) {
        for (int c = 0; c < N; c++) if (GROUP[c] == g) out[c] = Mth.lerp(k, out[c], to.v[c]);
    }

    /**
     * Group {@code g} on its cut, {@code k} of the way: from where the wind-up left it ({@code out}) through {@code mid}
     * (at the half way, as the swing lands) to {@code end}, on a curve, so the blade sweeps an arc and not a line.
     */
    private static void curve(int g, float[] out, Pose mid, Pose end, float k) {
        float w0 = (1.0F - k) * (1.0F - k), w1 = 2.0F * k * (1.0F - k), w2 = k * k;
        for (int c = 0; c < N; c++) {
            if (GROUP[c] != g) continue;
            float a = out[c], m = mid.v[c], b = end.v[c];
            out[c] = w0 * a + w1 * (2.0F * m - (a + b) * 0.5F) + w2 * b;
        }
    }

    /** A strong attack's draw trembles, more as it fills: the arm, the free hand reaching out, the hips. */
    private static void tremble(int g, float[] out, float t, float land, float time, boolean axe) {
        float k = Mth.clamp((t - land * 0.45F) / (land * 0.55F), 0.0F, 1.0F);
        k *= k;
        if (k <= 0.0F) return;
        switch (g) {
            case G_ARM -> {
                out[ARM_X] += 0.05F * k * Mth.sin(time * 2.7F);
                out[ARM_Z] += 0.03F * k * Mth.sin(time * 3.4F + 0.7F);
            }
            case G_CHEST -> {
                out[OFF_X] += (axe ? 0.05F : 0.04F) * k * Mth.sin(time * 2.9F + 1.3F);
                out[CHEST] += 0.02F * k * Mth.sin(time * 2.3F + 0.4F);
            }
            case G_CORE -> {
                out[TILT] += 1.4F * k * Mth.sin(time * 2.9F);
                out[LEAN] += 0.8F * k * Mth.sin(time * 2.3F + 1.0F);
            }
            default -> {}
        }
    }

    /** A jump attack held high in the air sways a little as the player hangs there. */
    private static void sway(int g, float[] out, float t, float upgradeAt, float time) {
        float k = Mth.clamp((t - Math.max(0.0F, upgradeAt) - SwingAnim.JUMP_RISE) / 2.0F, 0.0F, 1.0F);
        if (k <= 0.0F) return;
        switch (g) {
            case G_ARM -> out[ARM_X] += 0.05F * k * Mth.sin(time * 0.9F);
            case G_LEGS -> {
                out[LEG_MAIN] += 0.06F * k * Mth.sin(time * 0.7F + 0.5F);
                out[LEG_OFF] += 0.06F * k * Mth.sin(time * 0.8F + 2.0F);
            }
            case G_CORE -> out[LEAN] += 1.5F * k * Mth.sin(time * 0.8F);
            default -> {}
        }
    }

    /**
     * Last touches to a pose: a blow aimed low bends the body down to it and drops the arm's cut (looking up raises it a
     * little); the body's part scaled (the client's motion scale; the arm and the blade keep theirs, they carry the swing).
     */
    public static void finish(float[] out, Context cx) {
        float aim = Mth.clamp(cx.aim, -0.7F, 0.9F);
        if (aim > 0.0F) {
            out[LEAN] += 14.0F * aim;
            out[SINK] += 0.03F * aim;
        } else {
            out[LEAN] += 4.0F * aim;
        }
        float s = cx.scale;
        if (s != 1.0F) {
            for (int c : new int[]{LEAN, TWIST, TILT, SINK, LEG_MAIN, LEG_OFF, LEG_OUT, NOD}) out[c] *= s;
            // the free arm and the chest toward rest (their rest is 0 too)
            out[CHEST] *= s;
            out[OFF_X] *= s;
            out[OFF_Y] *= s;
            out[OFF_Z] *= s;
        }
    }

    /**
     * A blow aimed low ({@code aim}, {@code cut} of the way through it) comes down onto it: the arm's cut drops (on a cut's
     * plane, so it only sweeps on further), a point held level by the grip drops with it, and a cut's blade half as far
     * (so it reaches down at the quarry rather than past it).
     */
    private static void aim(int g, float[] out, float aim, float cut) {
        if (g == G_ARM) out[ARM_X] += armAim(aim, cut);
        else if (g == G_BLADE) out[TURN] += (0.5F - 1.5F * out[GRIP]) * armAim(aim, cut);
    }

    /**
     * How far the arm's cut drops for a blow aimed {@code aim} down (radians): added to the arm's raise wherever it is
     * past its wind-up, so the draw still goes up as high but the blade comes down onto a low quarry.
     */
    static float armAim(float aim, float cut) {
        float a = Mth.clamp(aim, -0.7F, 0.9F);
        return (a > 0.0F ? 0.6F : 0.45F) * a * cut;
    }
}
