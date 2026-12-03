package com.explorationremix.client.combat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.combat.SwingAnim.Body;
import com.explorationremix.combat.swing.SwingKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

/**
 * Players' swings seen from outside (other players, and your own in third person): the swinging arm, the body's twist
 * and lean, set on the player's model after vanilla has posed it (HumanoidModelMixin), easing back into vanilla's pose
 * as the swing returns to rest. A sword held up in guard is held across the body as a shield is, flicked out by a
 * parry. Armour copies the pose, as it always does.
 */
public final class SwingPoses {
    private SwingPoses() {}

    /** Whether player {@code p}'s arms are posed by a timed swing, a guard or a raised Skyward tool now (their other moves leave the arms be). */
    public static boolean busy(Player p) {
        if (GuardClient.guarding(p)) return true;
        // a Skyward tool raised to the sky poses the arm and is held still (0.35.9)
        if (com.explorationremix.client.rune.skyward.SkywardPose.raising(p)) return true;
        SwingClient.Swing s = SwingClient.swing(p.getId());
        return s != null && !s.over(SwingClient.now(Minecraft.getInstance().getFrameTime()));
    }

    /** After vanilla's own setupAnim on {@code m} for {@code e}. */
    public static void apply(HumanoidModel<?> m, LivingEntity e) {
        if (!(e instanceof Player p) || e.isPassenger() || e.isFallFlying() || e.isSwimming()) return;
        // a Skyward tool raised to the sky (0.35.9)
        if (com.explorationremix.client.rune.skyward.SkywardPose.pose(m, p)) return;
        float now = SwingClient.now(Minecraft.getInstance().getFrameTime());
        if (GuardClient.guarding(p)) {
            guard(m, p, now);
            return;
        }
        SwingClient.Swing s = SwingClient.swing(p.getId());
        if (s == null) return;
        if (s.over(now)) return;
        Body b;
        float w;
        if (s.cancelAt >= 0.0F) {
            b = bodyAt(s, s.cancelAt - s.start);
            w = 1.0F - SwingAnim.smooth(Mth.clamp((now - s.cancelAt) / SwingClient.CANCEL_EASE, 0.0F, 1.0F));
        } else {
            float tau = Math.max(0.0F, now - s.start);
            b = bodyAt(s, tau);
            w = SwingAnim.bodyWeight(s.shape(), tau);
        }
        if (w <= 0.0F) return;
        boolean right = p.getMainArm() == HumanoidArm.RIGHT;
        float side = right ? 1.0F : -1.0F;
        ModelPart arm = right ? m.rightArm : m.leftArm;

        m.body.yRot = Mth.lerp(w, m.body.yRot, b.twist() * side);
        m.body.xRot += w * b.lean();
        // the shoulders turn with the body, as in vanilla's own swing
        float by = m.body.yRot;
        m.rightArm.z = Mth.sin(by) * 5.0F;
        m.rightArm.x = -Mth.cos(by) * 5.0F;
        m.leftArm.z = -Mth.sin(by) * 5.0F;
        m.leftArm.x = Mth.cos(by) * 5.0F;
        arm.xRot = Mth.lerp(w, arm.xRot, b.armX());
        arm.yRot = Mth.lerp(w, arm.yRot, b.armY() * side + by);
        arm.zRot = Mth.lerp(w, arm.zRot, b.armZ() * side);
        arm.z += w * b.armForward();
        // the other arm follows the body round
        ModelPart other = right ? m.leftArm : m.rightArm;
        other.yRot += w * by;
        if (twoHanded(s)) {
            // an axe's slam or heave: both hands on the handle, the other arm the swinging one's mirror, as far as its own
            // wind-up has risen (it began as a light swing, one-handed)
            float tau = s.cancelAt >= 0.0F ? s.cancelAt - s.start : Math.max(0.0F, now - s.start);
            float k = w * SwingAnim.easeOut(SwingAnim.risen(s.shape(), tau));
            other.xRot = Mth.lerp(k, other.xRot, arm.xRot);
            other.yRot = Mth.lerp(k, other.yRot, 2.0F * by - arm.yRot);
            other.zRot = Mth.lerp(k, other.zRot, -arm.zRot);
            other.z += k * b.armForward();
            // and as the axe comes down the body bends into the blow, as vanilla bends it to crouch (the lean is the
            // pose's own): the shoulders and head drop, the hips go back over the legs (one crouching is bent already)
            float bend = w * SwingAnim.slamBend(s.shape(), tau);
            if (bend > 0.0F && !m.crouching) {
                m.body.y += bend * BEND_BODY;
                m.head.y += bend * BEND_HEAD;
                m.hat.copyFrom(m.head);
                m.rightArm.y += bend * BEND_BODY;
                m.leftArm.y += bend * BEND_BODY;
                m.rightLeg.z += bend * BEND_HIPS;
                m.leftLeg.z += bend * BEND_HIPS;
            }
        }
    }

    /**
     * Whether swing {@code s} is held in both hands from its rise: an axe's slam, and its strong attack, the heave
     * (Taran 2026-12-02, the card "player axe strong").
     */
    static boolean twoHanded(SwingClient.Swing s) {
        return s.weapon.slam() && (s.kind == SwingKind.JUMP || s.kind == SwingKind.STRONG);
    }

    /** An axe's slam bends the body as a crouch does (model units): the body and shoulders drop, the head more, the hips go back. */
    static final float BEND_BODY = 3.2F, BEND_HEAD = 4.2F, BEND_HIPS = 3.9F;

    /**
     * Whether player {@code p} holds their axe in both hands now (its slam or its heave raised, or coming down), so that
     * whatever they hold in the other hand is put away for a moment (as it dips out of view in first person).
     */
    public static boolean bothHands(Player p) {
        if (p.isPassenger() || p.isFallFlying() || p.isSwimming() || GuardClient.guarding(p)) return false;
        SwingClient.Swing s = SwingClient.swing(p.getId());
        if (s == null || !twoHanded(s) || s.cancelAt >= 0.0F) return false;
        float now = SwingClient.now(Minecraft.getInstance().getFrameTime());
        if (s.over(now)) return false;
        float tau = Math.max(0.0F, now - s.start);
        return SwingAnim.risen(s.shape(), tau) >= 0.5F && SwingAnim.bodyWeight(s.shape(), tau) >= 0.5F;
    }

    /**
     * A sword up in guard: the arm raised and brought in across the body (still swinging a little as they walk), the
     * sword shoulder turned a touch forward; a parry flicks the arm up and out for a moment, a blow knocks it down and
     * in. The body itself squares up to where they look meanwhile (GuardClient).
     */
    private static void guard(HumanoidModel<?> m, Player p, float now) {
        boolean right = p.getMainArm() == HumanoidArm.RIGHT;
        float side = right ? 1.0F : -1.0F;
        ModelPart arm = right ? m.rightArm : m.leftArm;
        float up = GuardClient.raised(p, now);
        if (up <= 0.0F) return;
        float[] d = devGuard;
        Body b = d != null ? new Body(d[0], d[1], d[2], 0.0F, d[4], 0.0F) : SwingAnim.GUARD_BODY;
        float flick = GuardClient.flick(p, now);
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

    /**
     * How the held blade is turned in the fist of {@code e}'s {@code arm}, its arm raised {@code armX} (the model's turn),
     * into {@code out} (radians, as BladeGrip turns it: wrist, turn, roll). Its turn about the arm's own side axis: during
     * a timed swing the blade comes round towards the line of the arm (all the way for a thrust, so the point drives
     * forward; most of the way for a cut, which then reaches out along its sweep; less for the chop, which falls point
     * first). Its roll about its own length: its edge leads the cut (2026-12-02). Both ease back as the swing returns to
     * rest; nothing for anything else.
     */
    public static void grip(LivingEntity e, HumanoidArm arm, float armX, float[] out) {
        out[0] = out[1] = out[2] = 0.0F;
        if (e instanceof Player sky && !e.isPassenger() && !e.isFallFlying() && !e.isSwimming()
                && com.explorationremix.client.rune.skyward.SkywardPose.grip(sky, arm, out)) return;
        if (!(e instanceof Player p) || arm != p.getMainArm() || e.isPassenger() || e.isFallFlying() || e.isSwimming()) return;
        float now = SwingClient.now(Minecraft.getInstance().getFrameTime());
        if (GuardClient.guarding(p)) {
            // in guard the blade rises from the fist past the other shoulder, as it sits in the hand
            out[1] = GuardClient.raised(p, now) * (devGuard != null ? devGuard[3] : GUARD_GRIP);
            return;
        }
        SwingClient.Swing s = SwingClient.swing(p.getId());
        if (s == null) return;
        if (s.over(now)) return;
        float w;
        float tau = s.cancelAt >= 0.0F ? s.cancelAt - s.start : Math.max(0.0F, now - s.start);
        if (s.cancelAt >= 0.0F) {
            w = 1.0F - SwingAnim.smooth(Mth.clamp((now - s.cancelAt) / SwingClient.CANCEL_EASE, 0.0F, 1.0F));
        } else {
            w = SwingAnim.bodyWeight(s.shape(), tau);
        }
        if (w <= 0.0F) return;
        Body b = bodyAt(s, tau);
        float side = p.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        out[0] = w * side * b.wrist();
        out[2] = w * side * b.roll();
        if (twoHanded(s)) {
            // an axe's slam or heave: raised with its head back over the shoulders, then driven down into the ground ahead
            float light = (s.lightCombo >= s.weapon.chain() - 1 ? 0.55F : 0.75F) * armX;
            out[1] = w * SwingAnim.slamGrip(s.shape(), tau, light);
            return;
        }
        float k = switch (s.kind) {
            case STRONG -> 1.0F;
            // the smash falls point first, as the chop does
            case JUMP -> 0.6F;
            default -> s.combo >= s.weapon.chain() - 1 ? 0.55F : 0.75F;
        };
        out[1] = w * k * armX;
    }

    /** How far the blade turns in the fist in guard (radians, the same way as a swing's turn): held as it sits. */
    static final float GUARD_GRIP = 0.0F;

    /**
     * The body's pose {@code tau} ticks into the swing. A light wind-up that became a strong one leaves from where it
     * had got to, as the hand does in first person.
     */
    static Body bodyAt(SwingClient.Swing s, float tau) { return SwingAnim.body(s.shape(), tau); }
}
