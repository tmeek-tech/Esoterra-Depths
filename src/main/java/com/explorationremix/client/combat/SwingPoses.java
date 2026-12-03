package com.explorationremix.client.combat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.combat.SwingAnim.Body;
import com.explorationremix.client.player.PlayerMotion;
import com.explorationremix.client.ragdoll.PlayerBodies;
import com.explorationremix.client.ragdoll.Ragdolls;
import com.explorationremix.client.rune.skyward.SkywardPose;
import com.explorationremix.combat.swing.SwingKind;
import com.explorationremix.config.ERClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import static com.explorationremix.client.combat.SwingStance.*;

/**
 * Players' swings seen from outside (other players, and your own in third person). Since 2026-12-03 (Taran: "make the
 * player attack animations look more natural in third person") the whole body swings ({@link SwingStance}): the chest
 * and both arms, the legs stepping, the head nodding into the blow, and the hips (bent by PlayerMotion, on its springs);
 * posed as the player is drawn, after vanilla and before the layers that copy the body (armour, the held item), so
 * first person never sees it. A blow with anything else (a fist, a tool) strikes its own way in place of vanilla's swing
 * of the arm. A sword held up in guard is held across the body as a shield is, flicked out by a parry, eased up from
 * whatever the swing before had the arm doing and eased down again; a swing starts from wherever the body was.
 */
public final class SwingPoses {
    private SwingPoses() {}

    // ------------------------------------------------------------------------------------------------ what shows

    /** A player's swing or blow as their body shows it this frame (worked out once a frame). */
    public static final class Stance {
        /** Every channel ({@link SwingStance}, finished), and how much of each group of them shows (0 to 1). */
        public final float[] v = new float[N], w = new float[5];
        /** Whether anything shows, and whether it is a jump attack (its legs ride in the air). */
        public boolean on, jump;
        /** How far the other hand is on an axe's handle (0 to 1): its slam and its heave. */
        public float both;
        private int frame = Integer.MIN_VALUE;
        private float at = Float.NaN;

        void clear() {
            java.util.Arrays.fill(v, 0.0F);
            java.util.Arrays.fill(w, 0.0F);
            on = jump = false;
            both = 0.0F;
        }
    }

    private static final Map<Player, Stance> STANCES = new WeakHashMap<>();
    /** Each player whose guard was seen up: how far it was raised, when it went down (or -1, still up), and when last seen. */
    private static final Map<Integer, float[]> GUARDS = new HashMap<>();

    private static float frameTime() { return Minecraft.getInstance().getFrameTime(); }

    /** Whether the whole body swings (the client's config, {@code players.swings}); off, the arm and the chest alone. */
    static boolean whole() {
        try {
            return ERClientConfig.INSTANCE.playerSwings.get();
        } catch (IllegalStateException | NullPointerException notLoaded) {
            return true;
        }
    }

    private static float scale() {
        try {
            return (float) (double) ERClientConfig.INSTANCE.playerMotionScale.get();
        } catch (IllegalStateException | NullPointerException notLoaded) {
            return 1.0F;
        }
    }

    /** Whether player {@code p} shows no swing at all now: asleep, swimming, gliding, a spectator, dead or a body. */
    static boolean hidden(Player p) {
        return !p.isAlive() || p.isSleeping() || p.isFallFlying() || p.isSwimming() || p.isVisuallySwimming() || p.isAutoSpinAttack()
                || p.isSpectator() || PlayerBodies.isPuppet(p) || Ragdolls.isCorpse(p);
    }

    /** Player {@code p}'s swing or blow as their body shows it this frame. */
    public static Stance stance(Player p, float pt) {
        Stance st = STANCES.computeIfAbsent(p, k -> new Stance());
        float now = SwingClient.now(pt);
        int frame = PlayerMotion.frame();
        if (st.frame == frame && st.at == now) return st;
        st.frame = frame;
        st.at = now;
        st.clear();
        if (hidden(p)) return st;
        Context cx = new Context(p.getViewXRot(pt) * Mth.DEG_TO_RAD, now, scale());
        SwingClient.Swing s = SwingClient.swing(p.getId());
        if (s != null && !s.over(now)) {
            raw(s, now, cx, st.v, st.w);
            st.jump = s.kind == SwingKind.JUMP;
            if (twoHanded(s)) {
                float tau = s.cancelAt >= 0.0F ? s.cancelAt - s.start : Math.max(0.0F, now - s.start);
                st.both = st.w[G_ARM] * SwingAnim.easeOut(SwingAnim.risen(s.shape(), tau));
            }
        } else {
            SwingClient.Strike k = SwingClient.strike(p.getId());
            if (k == null || k.over(now) || !whole()) return st;
            strike(k.style, k.from, now - k.start, cx, st.v, st.w);
        }
        finish(st.v, cx);
        if (!whole()) {
            // the arm and the chest alone, as before 0.36.5
            st.w[G_CORE] = st.w[G_LEGS] = 0.0F;
            st.v[NOD] = st.v[OFF_X] = st.v[OFF_Y] = st.v[OFF_Z] = 0.0F;
        }
        // a guard going up over it (or on its way down) takes the arms
        float up = guardUp(p, now);
        if (up > 0.0F) {
            for (int g = 0; g < 5; g++) st.w[g] *= 1.0F - up;
            st.both *= 1.0F - up;
        }
        for (float x : st.w) st.on |= x > 0.001F;
        return st;
    }

    /**
     * Timed swing {@code s}'s pose {@code now}, before its last touches ({@link SwingStance#finish}): a dropped one held
     * where it was dropped and let go of.
     */
    static void raw(SwingClient.Swing s, float now, Context cx, float[] v, float[] w) {
        SwingAnim.Shape sh = s.shape();
        boolean axe = s.weapon.slam();
        int chain = s.weapon.chain();
        if (s.cancelAt >= 0.0F) {
            swing(sh, axe, chain, s.combo, s.lightCombo, s.stanceFrom, s.cancelAt - s.start, cx, v, w);
            float k = 1.0F - SwingAnim.smooth(Mth.clamp((now - s.cancelAt) / SwingClient.CANCEL_EASE, 0.0F, 1.0F));
            for (int g = 0; g < 5; g++) w[g] *= k;
        } else {
            swing(sh, axe, chain, s.combo, s.lightCombo, s.stanceFrom, Math.max(0.0F, now - s.start), cx, v, w);
        }
    }

    /**
     * Where player {@code player}'s body is {@code now}, as a new swing or blow starts from it: the swing or blow under
     * way, a guard on its way down, or nothing (vanilla's pose). The guard's way down ends here (the swing takes over).
     */
    static From from(int player, float now) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(player);
        if (!(e instanceof Player p) || hidden(p)) return From.NONE;
        Context cx = new Context(p.getViewXRot(frameTime()) * Mth.DEG_TO_RAD, now, scale());
        float[] v = new float[N], w = new float[5];
        SwingClient.Swing s = SwingClient.swing(player);
        if (s != null && !s.over(now)) {
            raw(s, now, cx, v, w);
        } else {
            SwingClient.Strike k = SwingClient.strike(player);
            if (k != null && !k.over(now)) strike(k.style, k.from, now - k.start, cx, v, w);
        }
        float up = GuardClient.guarding(p) ? 0.0F : guardUp(p, now);
        if (up > 0.0F) {
            // the guard (posed under the swing, which shows 1 - up of itself over it) as one pose to start from
            From gd = SwingStance.guard(up);
            for (int g = 0; g < 5; g++) {
                float a = gd.weight(g), b = w[g] * (1.0F - up);
                float shown = 1.0F - (1.0F - a) * (1.0F - b);
                for (int c = 0; c < N; c++) {
                    if (groupOf(c) != g) continue;
                    v[c] = shown > 0.0F ? ((1.0F - b) * a * gd.v()[c] + b * v[c]) / shown : v[c];
                }
                w[g] = shown;
            }
            GUARDS.remove(player);
        }
        return new From(v, w);
    }

    /**
     * How far {@code p}'s guard is up now (0 to 1): rising as it goes up, and, once it is let down, falling over
     * {@link SwingAnim#GUARD_DOWN} from as far as it had got (seen from outside; a guard last seen long ago is gone).
     */
    static float guardUp(Player p, float now) {
        int id = p.getId();
        float[] g = GUARDS.get(id);
        if (GuardClient.guarding(p)) {
            if (g == null) GUARDS.put(id, g = new float[3]);
            g[0] = GuardClient.raised(p, now);
            g[1] = -1.0F;
            g[2] = now;
            return g[0];
        }
        if (g == null) return 0.0F;
        if (g[1] < 0.0F) {
            if (now - g[2] > 2.0F || now < g[2]) {
                GUARDS.remove(id);
                return 0.0F;
            }
            g[1] = now;
        }
        float k = 1.0F - SwingAnim.smooth(Mth.clamp((now - g[1]) / SwingAnim.GUARD_DOWN, 0.0F, 1.0F));
        if (k <= 0.0F || now < g[1]) {
            GUARDS.remove(id);
            return 0.0F;
        }
        return g[0] * k;
    }

    /** Forgets everyone's guard (a world left). */
    static void reset() {
        GUARDS.clear();
        STANCES.clear();
    }

    /** Whether player {@code p}'s arms are posed by a timed swing or a blow, a guard or a raised Skyward tool now (their other moves leave the arms be). */
    public static boolean busy(Player p) {
        if (GuardClient.guarding(p)) return true;
        // a Skyward tool raised to the sky poses the arm and is held still (0.35.9)
        if (SkywardPose.raising(p)) return true;
        float pt = frameTime();
        if (guardUp(p, SwingClient.now(pt)) > 0.0F) return true;
        return stance(p, pt).on;
    }

    /** Whether {@code e} strikes a blow of its own now: vanilla's swing of the arm is then left out (HumanoidModelMixin). */
    public static boolean striking(LivingEntity e) {
        if (!(e instanceof Player p) || !whole() || hidden(p)) return false;
        SwingClient.Strike k = SwingClient.strike(p.getId());
        return k != null && !k.over(SwingClient.now(frameTime()));
    }

    // ------------------------------------------------------------------------------------------------ the model

    /** After vanilla's own setupAnim on {@code m} for {@code e}: a raised Skyward tool, or a guard (up, or on its way down). */
    public static void apply(HumanoidModel<?> m, LivingEntity e) {
        if (!(e instanceof Player p) || e.isPassenger() || e.isFallFlying() || e.isSwimming()) return;
        // a Skyward tool raised to the sky (0.35.9)
        if (SkywardPose.pose(m, p)) return;
        float now = SwingClient.now(frameTime());
        float up = guardUp(p, now);
        if (up > 0.0F) guard(m, p, now, up);
    }

    /**
     * A swing's or a blow's pose on the parts of {@code h} (after vanilla, and PlayerMotion's own moves), for a player
     * swinging with their {@code side} hand (1 the right, -1 the left): the chest turned on the hips and the shoulders
     * with it, the blade arm, the free arm countering it (when it holds nothing in use: {@code offFree}) or both hands on
     * an axe's handle ({@code both}), the legs stepping ({@code legs} of the way: none walking, or riding), the head
     * nodding. {@code core}: the hips' bend is PlayerMotion's (on its springs); without it, the body leans a little on
     * its own.
     */
    public static void pose(HumanoidModel<?> h, float[] v, float[] w, float side, float legs, boolean offFree, boolean core, float both) {
        boolean right = side > 0.0F;
        ModelPart arm = right ? h.rightArm : h.leftArm, other = right ? h.leftArm : h.rightArm;
        ModelPart legMain = right ? h.rightLeg : h.leftLeg, legOff = right ? h.leftLeg : h.rightLeg;
        float wc = w[G_CHEST], wa = w[G_ARM], wl = w[G_LEGS] * legs;
        // the chest turned on the hips, the shoulders round with it (as vanilla's own swing turns them)
        h.body.yRot = Mth.lerp(wc, h.body.yRot, v[CHEST] * side);
        float by = h.body.yRot;
        h.rightArm.z = Mth.sin(by) * 5.0F;
        h.rightArm.x = -Mth.cos(by) * 5.0F;
        h.leftArm.z = -Mth.sin(by) * 5.0F;
        h.leftArm.x = Mth.cos(by) * 5.0F;
        if (!core) h.body.xRot += w[G_CORE] * v[LEAN] * Mth.DEG_TO_RAD * 0.5F;
        // the blade arm, set on the hips: the chest's turn carries its shoulder round, its aim stays on its cut's plane
        arm.xRot = Mth.lerp(wa, arm.xRot, v[ARM_X]);
        arm.yRot = Mth.lerp(wa, arm.yRot, v[ARM_Y] * side);
        arm.zRot = Mth.lerp(wa, arm.zRot, v[ARM_Z] * side);
        arm.z += wa * v[ARM_FWD];
        // the free arm: countering the blade (a little of its walk swing kept), or just round with the chest
        if (offFree) {
            other.xRot = Mth.lerp(wc, other.xRot, v[OFF_X] + 0.35F * other.xRot);
            other.yRot = Mth.lerp(wc, other.yRot, v[OFF_Y] * side + by);
            other.zRot = Mth.lerp(wc, other.zRot, v[OFF_Z] * side);
        } else {
            other.yRot += wc * by;
        }
        if (both > 0.0F) {
            // an axe's slam or heave: the other hand on the handle just above the blade hand's, as far as the axe has
            // risen (it began as a light swing, one-handed)
            other.z += both * v[ARM_FWD];
            float[] r = new float[3];
            onHandle(arm, other, w[G_BLADE] * (v[GRIP] * arm.xRot + v[TURN]), side, r);
            other.xRot = Mth.lerp(both, other.xRot, r[0]);
            other.yRot = Mth.lerp(both, other.yRot, r[1]);
            other.zRot = Mth.lerp(both, other.zRot, r[2]);
        }
        // the legs: the weight rocked back onto the blade side's foot, then a short step through
        if (wl > 0.0F) {
            legMain.xRot = Mth.lerp(wl, legMain.xRot, v[LEG_MAIN]);
            legOff.xRot = Mth.lerp(wl, legOff.xRot, v[LEG_OFF]);
            h.rightLeg.zRot += wl * v[LEG_OUT];
            h.leftLeg.zRot -= wl * v[LEG_OUT];
        }
        // the head nods into the blow (PlayerMotion keeps it on what it looks at as the hips bend)
        h.head.xRot += wa * v[NOD];
    }

    /** How far up the handle from the blade hand the other hand takes an axe held in both (model pixels): right beside it. */
    static final float HANDLE_REACH = 1.0F;

    /**
     * The other arm's turns (x, y and z into {@code out}) that put its hand on the handle of the axe in {@code arm}'s hand,
     * just above it: the blade arm's mirror, turned the least that aims the hand there (a straight arm: a handle out of
     * its reach is reached for). {@code turn} is the axe's turn in the fist ({@link BladeGrip}), {@code side} the blade
     * hand's (1 the right).
     */
    static void onHandle(ModelPart arm, ModelPart other, float turn, float side, float[] out) {
        // the handle above the blade hand: the hand (as ItemInHandLayer puts it on the arm) and up the axe's length from
        // there (BladeGrip's axis, turned in the fist)
        float sin = Mth.sin(turn), cos = Mth.cos(turn);
        Vector3f handle = new Vector3f(-side, 10.0F, -2.0F).add(0.0F,
                -(BladeGrip.AXIS_Y * sin + BladeGrip.AXIS_Z * cos) * HANDLE_REACH, -(BladeGrip.AXIS_Y * cos - BladeGrip.AXIS_Z * sin) * HANDLE_REACH);
        new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(handle).add(arm.x - other.x, arm.y - other.y, arm.z - other.z);
        // the other arm as the blade arm's mirror, then turned so its hand points at the handle
        Quaternionf mirror = new Quaternionf().rotationZYX(-arm.zRot, -arm.yRot, arm.xRot);
        Vector3f hand = mirror.transform(new Vector3f(side, 10.0F, -2.0F));
        Quaternionf q = new Quaternionf().rotationTo(hand.normalize(), handle.normalize()).mul(mirror);
        // back to the part's turns (z, y, x, as ModelPart turns them), the branch nearest the mirror's
        Vector3f ex = q.transform(new Vector3f(1.0F, 0.0F, 0.0F)), ey = q.transform(new Vector3f(0.0F, 1.0F, 0.0F)),
                ez = q.transform(new Vector3f(0.0F, 0.0F, 1.0F));
        out[0] = near((float) Mth.atan2(ey.z, ez.z), arm.xRot);
        out[1] = (float) Math.asin(Mth.clamp(-ex.z, -1.0F, 1.0F));
        out[2] = near((float) Mth.atan2(ex.y, ex.x), -arm.zRot);
    }

    /** Angle {@code a} a whole turn round to within half a turn of {@code ref}. */
    static float near(float a, float ref) {
        while (a - ref > Mth.PI) a -= Mth.TWO_PI;
        while (a - ref < -Mth.PI) a += Mth.TWO_PI;
        return a;
    }

    /**
     * A player PlayerMotion doesn't move (its moves are off, or they ride): their swing's arms and chest alone, the hips
     * leaning a little, the legs as they are.
     */
    public static void alone(Player p, HumanoidModel<?> h, float pt) {
        Stance st = stance(p, pt);
        if (!st.on) return;
        float side = p.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        HumanoidModel.ArmPose off = side > 0.0F ? h.leftArmPose : h.rightArmPose;
        pose(h, st.v, st.w, side, 0.0F, plain(off), false, st.both);
        h.hat.copyFrom(h.head);
        if (h instanceof PlayerModel<?> pm) {
            pm.leftSleeve.copyFrom(h.leftArm);
            pm.rightSleeve.copyFrom(h.rightArm);
            pm.leftPants.copyFrom(h.leftLeg);
            pm.rightPants.copyFrom(h.rightLeg);
            pm.jacket.copyFrom(h.body);
        }
    }

    /** Whether vanilla poses an arm for its walk alone (nothing in it, or something just held), not a bow, a shield or the like. */
    public static boolean plain(HumanoidModel.ArmPose pose) {
        return pose == HumanoidModel.ArmPose.EMPTY || pose == HumanoidModel.ArmPose.ITEM;
    }

    /**
     * Whether swing {@code s} is held in both hands from its rise: an axe's slam, and its strong attack, the heave
     * (Taran 2026-12-02, the card "player axe strong").
     */
    static boolean twoHanded(SwingClient.Swing s) {
        return s.weapon.slam() && (s.kind == SwingKind.JUMP || s.kind == SwingKind.STRONG);
    }

    /**
     * Whether player {@code p} holds their axe in both hands now (its slam or its heave raised, or coming down), so that
     * whatever they hold in the other hand is put away for a moment (as it dips out of view in first person).
     */
    public static boolean bothHands(Player p) {
        if (p.isFallFlying() || p.isSwimming() || GuardClient.guarding(p)) return false;
        return stance(p, frameTime()).both >= 0.5F;
    }

    /**
     * A sword up in guard ({@code up} of the way raised): the arm raised and brought in across the body (still swinging a
     * little as they walk), the sword shoulder turned a touch forward; a parry flicks the arm up and out for a moment, a
     * blow knocks it down and in. The body itself squares up to where they look meanwhile (GuardClient).
     */
    private static void guard(HumanoidModel<?> m, Player p, float now, float up) {
        boolean right = p.getMainArm() == HumanoidArm.RIGHT;
        float side = right ? 1.0F : -1.0F;
        ModelPart arm = right ? m.rightArm : m.leftArm;
        float[] d = devGuard;
        Body b = d != null ? new Body(d[0], d[1], d[2], 0.0F, d[4], 0.0F) : SwingAnim.GUARD_BODY;
        float flick = GuardClient.guarding(p) ? GuardClient.flick(p, now) : 0.0F;
        m.body.yRot = Mth.lerp(up, m.body.yRot, b.twist() * side);
        float by = m.body.yRot;
        m.rightArm.z = Mth.sin(by) * 5.0F;
        m.rightArm.x = -Mth.cos(by) * 5.0F;
        m.leftArm.z = -Mth.sin(by) * 5.0F;
        m.leftArm.x = Mth.cos(by) * 5.0F;
        float armX = (d != null ? 0.0F : arm.xRot * 0.3F) + b.armX() - 0.55F * flick;
        arm.xRot = Mth.lerp(up, arm.xRot, armX);
        arm.yRot = Mth.lerp(up, arm.yRot, (b.armY() + 0.45F * flick) * side + by);
        arm.zRot = Mth.lerp(up, arm.zRot, b.armZ() * side);
        ModelPart other = right ? m.leftArm : m.rightArm;
        other.yRot += up * by;
        if (devLogSet) {
            devLogSet = false;
            ExplorationRemix.LOGGER.info("[pose] guard set: up {} flick {} arm x {} y {} z {} at {} {} {}, body y {}", up, flick, arm.xRot,
                    arm.yRot, arm.zRot, arm.x, arm.y, arm.z, m.body.yRot);
        }
    }

    // ------------------------------------------------------------------------------------------------ dev pictures

    /** The guard's pose seen from outside set outright (arm x, y, z, grip turn, body twist), or null. */
    @Nullable private static float[] devGuard;
    /** Whether to write the next guard pose set, and the next arm drawn with its item, to the log. */
    private static boolean devLogSet, devLogDrawn;

    public static void devGuard(@Nullable float[] pose) { devGuard = pose; }

    public static void devLog() { devLogSet = devLogDrawn = true; }

    /** The arm as the held item is drawn on it (ItemInHandLayerMixin), once after {@link #devLog}. */
    public static void devDrawn(ModelPart arm, float turn) {
        if (!devLogDrawn) return;
        devLogDrawn = false;
        ExplorationRemix.LOGGER.info("[pose] drawn: arm x {} y {} z {} at {} {} {}, grip turn {}", arm.xRot, arm.yRot, arm.zRot, arm.x,
                arm.y, arm.z, turn);
    }

    // ------------------------------------------------------------------------------------------------ the blade

    /**
     * How the held blade is turned in the fist of {@code e}'s {@code arm}, its arm raised {@code armX} (the model's turn),
     * into {@code out} (radians, as BladeGrip turns it: wrist, turn, roll). Its turn about the arm's own side axis: during
     * a swing the blade comes round towards the line of the arm (all the way for a thrust, so the point drives forward;
     * most of the way for a cut, which then reaches out along its sweep; less for the chop, which falls point first; an
     * axe's slam its own). Its roll about its own length: its edge leads the cut (2026-12-02). All of it eases back as
     * the swing returns to rest; nothing for anything else.
     */
    public static void grip(LivingEntity e, HumanoidArm arm, float armX, float[] out) {
        out[0] = out[1] = out[2] = 0.0F;
        if (!(e instanceof Player p)) return;
        if (!p.isPassenger() && !p.isFallFlying() && !p.isSwimming() && SkywardPose.grip(p, arm, out)) return;
        if (arm != p.getMainArm() || hidden(p)) return;
        float pt = frameTime();
        float now = SwingClient.now(pt);
        // in guard the blade rises from the fist past the other shoulder, as it sits in the hand
        out[1] = guardUp(p, now) * (devGuard != null ? devGuard[3] : GUARD_GRIP);
        Stance st = stance(p, pt);
        float wb = st.on ? st.w[G_BLADE] : 0.0F;
        if (wb <= 0.0F) return;
        float side = p.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        out[0] += wb * side * st.v[WRIST];
        out[1] += wb * (st.v[GRIP] * armX + st.v[TURN]);
        out[2] += wb * side * st.v[ROLL];
    }

    /** How far the blade turns in the fist in guard (radians, the same way as a swing's turn): held as it sits. */
    static final float GUARD_GRIP = 0.0F;
}
