package com.explorationremix.client.combat;

import com.explorationremix.combat.swing.SwingKind;
import com.explorationremix.combat.swing.WeaponProfile;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The swings as the tests drive them (2026-12-03): a swing run on its own clock, its pose seen from outside as 0.36.5
 * shows it ({@link SwingStance}, through {@link SwingPoses}), and as 0.36.4 did (the arm and the chest alone), for the
 * clips' side by side.
 */
public final class SwingBench {
    private SwingBench() {}

    /** One swing, on the test's clock (ticks). */
    public static final class Run {
        final SwingClient.Swing s;

        Run(SwingClient.Swing s) { this.s = s; }

        /** It turns heavy {@code at} (the test's clock). */
        public Run upgrade(SwingKind kind, float at) {
            s.upgradeAt = at - s.start;
            s.was = s.kind;
            s.kind = kind;
            return this;
        }

        /** A jump attack comes down {@code at}. */
        public Run land(float at) {
            s.landAt = Math.max(0.0F, at - s.start);
            return this;
        }

        /** It is dropped {@code at}. */
        public Run cancel(float at) {
            s.cancelAt = at;
            return this;
        }

        public boolean over(float now) { return s.over(now); }

        public float start() { return s.start; }

        /** Ticks in when it lands (a jump attack's once it has come down). */
        public float land() { return s.land(); }

        public SwingKind kind() { return s.kind; }

        public boolean jump() { return s.kind == SwingKind.JUMP; }

        /** Whether it is in its lunge {@code now} (a strong attack's, the three ticks after it lands). */
        public boolean lunging(float now) {
            float t = now - s.start - s.land();
            return s.kind == SwingKind.STRONG && t >= 0.0F && t < s.weapon.lungeTicks();
        }
    }

    /** A swing of {@code kind} pressed {@code at} with weapon {@code w}, {@code combo} in its chain, from {@code from}. */
    public static Run swing(WeaponProfile w, int combo, float at, SwingStance.From from) {
        SwingClient.Swing s = new SwingClient.Swing(0, SwingKind.LIGHT, combo, w, at, SwingAnim.Hand.REST);
        s.stanceFrom = from;
        return new Run(s);
    }

    /** Swing {@code r}'s pose {@code now} as 0.36.5 shows it (finished), into {@code v} and {@code w}; whether any of it shows. */
    public static boolean stance(Run r, float now, SwingStance.Context cx, float[] v, float[] w) {
        if (r == null || r.over(now)) {
            java.util.Arrays.fill(w, 0.0F);
            return false;
        }
        SwingPoses.raw(r.s, now, cx, v, w);
        SwingStance.finish(v, cx);
        for (float x : w) if (x > 0.001F) return true;
        return false;
    }

    /** Where swing {@code r} has the body {@code now}, for the next to start from (before its last touches). */
    public static SwingStance.From from(Run r, float now, SwingStance.Context cx) {
        if (r == null || r.over(now)) return SwingStance.From.NONE;
        float[] v = new float[SwingStance.N], w = new float[5];
        SwingPoses.raw(r.s, now, cx, v, w);
        return new SwingStance.From(v, w);
    }

    /** How far the other hand is on an axe's handle {@code now} (0 to 1), of {@code armWeight} shown. */
    public static float both(Run r, float now, float armWeight) {
        if (r == null || r.over(now) || !SwingPoses.twoHanded(r.s)) return 0.0F;
        float tau = r.s.cancelAt >= 0.0F ? r.s.cancelAt - r.s.start : Math.max(0.0F, now - r.s.start);
        return armWeight * SwingAnim.easeOut(SwingAnim.risen(r.s.shape(), tau));
    }

    /** The blade's turn in the fist from a pose (as SwingPoses.grip): wrist, turn, roll. */
    public static void grip(float[] v, float[] w, float armX, float side, float[] out) {
        float wb = w[SwingStance.G_BLADE];
        out[0] = wb * side * v[SwingStance.WRIST];
        out[1] = wb * (v[SwingStance.GRIP] * armX + v[SwingStance.TURN]);
        out[2] = wb * side * v[SwingStance.ROLL];
    }

    // ------------------------------------------------------------------------------------------------ 0.36.4

    /**
     * A third-person pose as 0.36.4 held it (SwingAnim.Body then): the swinging arm's turns, its pivot pushed forward or
     * back, the body's twist and lean, the blade's roll about its own length and its wrist turn (radians).
     */
    record OldBody(float armX, float armY, float armZ, float armForward, float twist, float lean, float roll, float wrist) {
        static final OldBody REST = new OldBody(0, 0, 0, 0, 0, 0, 0, 0);

        static OldBody of(float armX, float armY, float armZ, float armForward, float twist, float lean, float rollDegrees) {
            return new OldBody(armX, armY, armZ, armForward, twist, lean, rollDegrees * Mth.DEG_TO_RAD, 0.0F);
        }

        OldBody lerp(OldBody o, float k) {
            return new OldBody(Mth.lerp(k, armX, o.armX), Mth.lerp(k, armY, o.armY), Mth.lerp(k, armZ, o.armZ),
                    Mth.lerp(k, armForward, o.armForward), Mth.lerp(k, twist, o.twist), Mth.lerp(k, lean, o.lean),
                    Mth.lerp(k, roll, o.roll), Mth.lerp(k, wrist, o.wrist));
        }
    }

    /** 0.36.4's drawn-back and end-of-cut poses of each swing (by its first-person keys). */
    static OldBody[] oldKeys(SwingAnim.Keys k) {
        if (k == SwingAnim.SLASH) return new OldBody[]{OldBody.of(-1.45F, 0.95F, -0.25F, 0.0F, 0.45F, 0.0F, 53.0F),
                OldBody.of(-1.35F, -1.05F, 0.2F, -1.0F, -0.4F, 0.08F, 79.0F)};
        if (k == SwingAnim.BACKHAND) return new OldBody[]{OldBody.of(-1.3F, -1.1F, 0.25F, 0.0F, -0.45F, 0.0F, 42.0F),
                OldBody.of(-1.7F, 0.95F, -0.2F, -0.5F, 0.4F, 0.05F, 93.0F)};
        if (k == SwingAnim.CHOP) return new OldBody[]{OldBody.of(-2.95F, 0.1F, 0.0F, 0.0F, 0.1F, -0.12F, 3.0F),
                OldBody.of(-0.55F, -0.15F, 0.0F, -1.5F, -0.05F, 0.28F, 14.0F)};
        if (k == SwingAnim.THRUST) return new OldBody[]{OldBody.of(0.45F, -0.55F, 0.12F, 2.0F, 0.55F, -0.05F, 0.0F),
                OldBody.of(-1.55F, 0.35F, 0.0F, -3.0F, -0.35F, 0.16F, 0.0F)};
        if (k == SwingAnim.SMASH) return new OldBody[]{OldBody.of(-2.95F, 0.15F, 0.0F, 0.0F, 0.1F, -0.15F, 5.0F),
                OldBody.of(-0.45F, -0.1F, 0.0F, -1.8F, -0.05F, 0.38F, 14.0F)};
        // an axe's slam, and its heave (the slam's poses)
        return new OldBody[]{OldBody.of(-2.9F, 0.0F, 0.42F, 0.0F, 0.0F, -0.12F, -11.0F), OldBody.of(-0.65F, -0.42F, 0.0F, -1.6F, 0.0F, 0.5F, 13.0F)};
    }

    /** 0.36.4's third-person pose of a swing {@code tau} ticks in (a light wind-up that turned heavy leaving from where it had got to). */
    static OldBody oldBody(SwingAnim.Shape s, float tau) {
        SwingAnim.Phase ph = SwingAnim.phase(s, tau);
        OldBody b;
        if (s.kind().heavy() && s.upgradeAt() >= 0.0F) {
            SwingAnim.Shape was = new SwingAnim.Shape(s.was(), s.wasKeys(), s.was(), s.wasKeys(), s.wasLand(), -1.0F, s.wasLand(), 0.0F);
            OldBody mid = OldBody.REST.lerp(oldKeys(s.wasKeys())[0], SwingAnim.easeOut(SwingAnim.phase(was, Math.min(tau, s.upgradeAt())).windup()));
            float k2 = Mth.clamp((tau - s.upgradeAt()) / Math.max(0.5F, SwingAnim.riseEnd(s) - s.upgradeAt()), 0.0F, 1.0F);
            b = mid.lerp(oldKeys(s.keys())[0], SwingAnim.easeOut(k2));
        } else {
            b = OldBody.REST.lerp(oldKeys(s.keys())[0], SwingAnim.easeOut(ph.windup()));
        }
        if (ph.cut() > 0.0F) b = b.lerp(oldKeys(s.keys())[1], SwingAnim.easeInOut(ph.cut()));
        return b;
    }

    /** How much 0.36.4's pose held: all of it until the way back. */
    static float oldWeight(SwingAnim.Shape s, float tau) { return 1.0F - SwingAnim.smooth(SwingAnim.phase(s, tau).back()); }

    /** How far 0.36.4 bent the body into an axe's slam or heave: as far as its cut had come. */
    static float oldBend(SwingAnim.Shape s, float tau) { return SwingAnim.easeInOut(SwingAnim.phase(s, tau).cut()); }

    /** 0.36.4's turn of the axe in the fists through its slam: from the light swing's, raised, then down into the ground. */
    static float oldSlamGrip(SwingAnim.Shape s, float tau, float lightTurn) {
        float raised = Mth.lerp(SwingAnim.easeOut(SwingAnim.risen(s, tau)), lightTurn, -0.6F);
        return Mth.lerp(SwingAnim.easeInOut(SwingAnim.phase(s, tau).cut()), raised, -1.3F);
    }

    /** Whether swing {@code r} shows {@code now} as 0.36.4 drew it. */
    public static boolean oldOn(Run r, float now) {
        if (r == null) return false;
        float tau = Math.max(0.0F, now - r.s.start);
        return tau <= SwingAnim.length(r.s.shape()) && r.s.cancelAt < 0.0F;
    }

    /** 0.36.4's pose of swing {@code r} {@code now} on {@code m} (after vanilla's setupAnim), a right-handed player. */
    public static void oldApply(HumanoidModel<?> m, Run r, float now) {
        if (!oldOn(r, now)) return;
        SwingClient.Swing s = r.s;
        float tau = Math.max(0.0F, now - s.start);
        OldBody b = oldBody(s.shape(), tau);
        float w = oldWeight(s.shape(), tau);
        if (w <= 0.0F) return;
        ModelPart arm = m.rightArm;
        m.body.yRot = Mth.lerp(w, m.body.yRot, b.twist());
        m.body.xRot += w * b.lean();
        float by = m.body.yRot;
        m.rightArm.z = Mth.sin(by) * 5.0F;
        m.rightArm.x = -Mth.cos(by) * 5.0F;
        m.leftArm.z = -Mth.sin(by) * 5.0F;
        m.leftArm.x = Mth.cos(by) * 5.0F;
        arm.xRot = Mth.lerp(w, arm.xRot, b.armX());
        arm.yRot = Mth.lerp(w, arm.yRot, b.armY() + by);
        arm.zRot = Mth.lerp(w, arm.zRot, b.armZ());
        arm.z += w * b.armForward();
        ModelPart other = m.leftArm;
        other.yRot += w * by;
        if (SwingPoses.twoHanded(s)) {
            float k = w * SwingAnim.easeOut(SwingAnim.risen(s.shape(), tau));
            other.xRot = Mth.lerp(k, other.xRot, arm.xRot);
            other.yRot = Mth.lerp(k, other.yRot, 2.0F * by - arm.yRot);
            other.zRot = Mth.lerp(k, other.zRot, -arm.zRot);
            other.z += k * b.armForward();
            float bend = w * oldBend(s.shape(), tau);
            if (bend > 0.0F) {
                m.body.y += bend * 3.2F;
                m.head.y += bend * 4.2F;
                m.hat.copyFrom(m.head);
                m.rightArm.y += bend * 3.2F;
                m.leftArm.y += bend * 3.2F;
                m.rightLeg.z += bend * 3.9F;
                m.leftLeg.z += bend * 3.9F;
            }
        }
    }

    /** 0.36.4's turn of the blade in the fist (wrist, turn, roll), the arm raised {@code armX}. */
    public static void oldGrip(Run r, float now, float armX, float[] out) {
        out[0] = out[1] = out[2] = 0.0F;
        if (!oldOn(r, now)) return;
        SwingClient.Swing s = r.s;
        float tau = Math.max(0.0F, now - s.start);
        float w = oldWeight(s.shape(), tau);
        if (w <= 0.0F) return;
        OldBody b = oldBody(s.shape(), tau);
        out[0] = w * b.wrist();
        out[2] = w * b.roll();
        if (SwingPoses.twoHanded(s)) {
            float light = (s.lightCombo >= s.weapon.chain() - 1 ? 0.55F : 0.75F) * armX;
            out[1] = w * oldSlamGrip(s.shape(), tau, light);
            return;
        }
        float k = switch (s.kind) {
            case STRONG -> 1.0F;
            case JUMP -> 0.6F;
            default -> s.combo >= s.weapon.chain() - 1 ? 0.55F : 0.75F;
        };
        out[1] = w * k * armX;
    }
}
