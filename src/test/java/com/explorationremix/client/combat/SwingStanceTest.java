package com.explorationremix.client.combat;

import com.explorationremix.combat.swing.SwingKind;
import com.explorationremix.combat.swing.WeaponProfile;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.explorationremix.client.combat.SwingStance.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Players' swings seen from outside (2026-12-03): each cut one clean arc, edge first, and nothing that jumps. */
class SwingStanceTest {
    private static final Context CX = Context.PLAIN;
    private static final Keys[] CUTS = {SLASH, BACKHAND, CHOP, SMASH, HEAVE, PICK, SWAT};
    /**
     * Poses are sampled this often (ticks), and none may move further than {@link #JUMP} between two samples (radians, or
     * radians' worth): the quickest moves (a blow's wind-up, a thrust going out) come to about half that.
     */
    private static final float STEP = 0.01F, JUMP = 0.12F;

    /** Every cut sweeps one plane: once it is drawn back, the arm keeps its plane's own y and z to the end of the settle. */
    @Test
    void eachCutSweepsOnePlane() {
        for (WeaponProfile w : new WeaponProfile[]{WeaponProfile.SWORD, WeaponProfile.AXE}) {
            for (int combo = 0; combo < w.chain(); combo++) {
                SwingBench.Run r = SwingBench.swing(w, combo, 0.0F, From.NONE);
                Keys k = keys(SwingKind.LIGHT, combo, w.chain(), w.slam());
                float[] v = new float[N], wt = new float[5];
                int seen = 0;
                for (float t = 0.0F; t < 40.0F; t += 0.05F) {
                    if (!SwingBench.stance(r, t, CX, v, wt) || wt[G_ARM] < 1.0F) continue;
                    assertEquals(k.drawn().get(ARM_Y), v[ARM_Y], 1.0E-5F, w + " " + combo + " at " + t);
                    assertEquals(k.drawn().get(ARM_Z), v[ARM_Z], 1.0E-5F, w + " " + combo + " at " + t);
                    seen++;
                }
                assertTrue(seen > 20, "posed long enough to see");
            }
        }
    }

    /**
     * Each cut's blade lies along the arm turned in the fist: cocked back behind it as it is drawn, whipped through
     * ahead of it at the end, flat in the plane all along (so the edge leads).
     */
    @Test
    void theBladeIsCockedThenWhippedThrough() {
        for (Keys k : CUTS) {
            float sweep = Math.signum(k.follow().get(ARM_X) - k.drawn().get(ARM_X));
            assertTrue((k.drawn().get(TURN) - IN_LINE) * sweep > 0.3F, "cocked back");
            assertTrue((k.follow().get(TURN) - IN_LINE) * sweep < -0.2F, "whipped through");
            for (Pose p : new Pose[]{k.drawn(), k.mid(), k.follow(), k.settled()}) {
                assertEquals(0.0F, p.get(GRIP), 0.0F);
                assertEquals(0.0F, p.get(ROLL), 0.0F);
                assertEquals(0.0F, p.get(WRIST), 0.0F);
            }
        }
    }

    /** A thrust's point stays level, straight out ahead as the player looks, however the body bends behind it. */
    @Test
    void aThrustsPointStaysLevel() {
        for (Keys k : new Keys[]{THRUST, THRUST_SHORT}) {
            for (Pose p : new Pose[]{k.drawn(), k.mid(), k.follow(), k.settled()}) {
                assertEquals(1.0F, p.get(GRIP), 0.0F);
                // the blade's angle in the arm's plane (0 hanging down, -pi/2 straight ahead), the hips' lean on it
                float x = p.get(ARM_X);
                float blade = x - (p.get(GRIP) * x + p.get(TURN) - IN_LINE) + p.get(LEAN) * Mth.DEG_TO_RAD;
                assertEquals(-Mth.HALF_PI, blade, 1.0E-5F);
            }
        }
    }

    /** Nothing jumps: a sword's chain pressed as fast as it goes, an axe's, the strong attacks, and every blow. */
    @Test
    void nothingJumps() {
        for (WeaponProfile w : new WeaponProfile[]{WeaponProfile.SWORD, WeaponProfile.AXE}) {
            // the chain, each swing started from where the one before had the body
            float gap = w.lightWindup() + w.lightRecover();
            SwingBench.Run[] runs = new SwingBench.Run[w.chain()];
            float[] prev = null;
            float[] v = new float[N], wt = new float[5];
            for (float t = 0.0F; t < 60.0F; t += STEP) {
                for (int i = 0; i < runs.length; i++) {
                    if (runs[i] == null && t >= i * gap) {
                        SwingBench.Run before = i > 0 ? runs[i - 1] : null;
                        runs[i] = SwingBench.swing(w, i, t, SwingBench.from(before, t, CX));
                    }
                }
                SwingBench.Run now = null;
                for (SwingBench.Run r : runs) if (r != null && !r.over(t)) now = r;
                prev = step(now, t, v, wt, prev, w + " chain");
            }
            // the strong attack: a light wind-up that turns heavy
            SwingBench.Run strong = SwingBench.swing(w, 0, 0.0F, From.NONE).upgrade(SwingKind.STRONG, w.holdAt());
            prev = null;
            for (float t = 0.0F; t < 50.0F; t += STEP) prev = step(strong, t, v, wt, prev, w + " strong");
        }
        for (Strike st : Strike.values()) {
            // from rest, and again from the same blow under way
            float[] prev = null;
            float[] v = new float[N], w = new float[5], fv = new float[N], fw = new float[5];
            for (float t = 0.0F; t < 24.0F; t += STEP) {
                From from = From.NONE;
                float tau = t;
                if (t >= 3.0F) {
                    strike(st, From.NONE, 3.0F, CX, fv, fw);
                    from = new From(fv.clone(), fw.clone());
                    tau = t - 3.0F;
                } else {
                    tau = t;
                }
                strike(st, from, tau, CX, v, w);
                float[] shown = shown(v, w);
                if (prev != null) for (int c = 0; c < N; c++) assertTrue(Math.abs(shown[c] - prev[c]) < JUMP, st + " channel " + c + " jumps at " + t);
                prev = shown;
            }
        }
    }

    /** A swing is back at rest by its end: nothing of it shows. */
    @Test
    void backAtRestByTheEnd() {
        float[] v = new float[N], w = new float[5];
        for (WeaponProfile wp : new WeaponProfile[]{WeaponProfile.SWORD, WeaponProfile.AXE}) {
            SwingBench.Run r = SwingBench.swing(wp, 0, 0.0F, From.NONE);
            float end = length(r.s.shape());
            SwingBench.stance(r, end - 0.01F, CX, v, w);
            for (float x : w) assertTrue(x < 0.01F, "nearly gone just before the end");
        }
        for (Strike st : Strike.values()) {
            strike(st, From.NONE, length(st), CX, v, w);
            for (float x : w) assertEquals(0.0F, x, 1.0E-4F);
        }
    }

    /**
     * An axe held in both hands: the other hand takes the handle just above the blade hand's, wherever the axe is but over
     * the head (a straight arm can't reach it there without going through the head): there it goes up beside the head.
     */
    @Test
    void theOtherHandTakesTheHandle() {
        ModelPart arm = part(-5.0F, 2.0F, 0.0F), other = part(5.0F, 2.0F, 0.0F), head = part(0.0F, 0.0F, 0.0F);
        int reached = 0, raised = 0;
        for (Keys k : new Keys[]{HEAVE, SLAM}) {
            for (Pose p : new Pose[]{k.drawn(), k.mid(), k.follow(), k.settled()}) {
                arm.setRotation(p.get(ARM_X), p.get(ARM_Y), p.get(ARM_Z));
                float[] r = new float[3];
                SwingPoses.onHandle(arm, other, head, p.get(TURN), 1.0F, 1.0F, r);
                // never through the head
                assertTrue(SwingPoses.inHead(turns(r), other, head, 1.0F) < 0.35F, "kept out of the head: " + SwingPoses.inHead(turns(r), other, head, 1.0F));
                // where the handle is, and where the other hand is put
                float t = p.get(TURN), sin = Mth.sin(t), cos = Mth.cos(t);
                Vector3f handle = new Vector3f(-1.0F, 10.0F, -2.0F).add(0.0F, -(0.98481F * sin - 0.17365F * cos) * SwingPoses.HANDLE_REACH,
                        -(0.98481F * cos + 0.17365F * sin) * SwingPoses.HANDLE_REACH);
                turns(new float[]{arm.xRot, arm.yRot, arm.zRot}).transform(handle).add(arm.x, arm.y, arm.z);
                Vector3f hand = turns(r).transform(new Vector3f(1.0F, 10.0F, -2.0F)).add(other.x, other.y, other.z);
                if (handle.y > -0.5F) {
                    // below the chin: the hand aims straight at the handle and holds it
                    Vector3f toHandle = new Vector3f(handle).sub(other.x, other.y, other.z).normalize();
                    Vector3f toHand = new Vector3f(hand).sub(other.x, other.y, other.z).normalize();
                    assertTrue(toHandle.angle(toHand) < 1.0E-3F, "aimed at the handle: " + toHandle.angle(toHand));
                    assertTrue(hand.distance(handle) < 4.5F, "near the handle: " + hand.distance(handle));
                    reached++;
                } else if (handle.y < -4.0F && Math.abs(handle.z) < 4.0F) {
                    // over the head: up beside it
                    assertTrue(hand.y < -6.0F && hand.x > 4.0F, "up beside the head: " + hand);
                    raised++;
                }
            }
        }
        assertTrue(reached >= 4 && raised >= 2, "both seen: " + reached + " " + raised);
    }

    /** The other arm on an axe's handle never jumps either: a heave, and a slam that lands 12 ticks in. */
    @Test
    void theOtherArmNeverJumps() {
        PlayerModel<?> m = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot(), false);
        WeaponProfile w = WeaponProfile.AXE;
        for (SwingKind kind : new SwingKind[]{SwingKind.STRONG, SwingKind.JUMP}) {
            SwingBench.Run r = SwingBench.swing(w, 0, 0.0F, From.NONE).upgrade(kind, w.holdAt());
            if (kind == SwingKind.JUMP) r.land(12.0F);
            float[] v = new float[N], wt = new float[5], prev = null;
            for (float t = 0.0F; t < 30.0F; t += STEP) {
                float[] now = {0.0F, 0.0F, 0.0F};
                if (SwingBench.stance(r, t, CX, v, wt)) {
                    for (ModelPart q : new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg}) q.setRotation(0.0F, 0.0F, 0.0F);
                    m.rightArm.setPos(-5.0F, 2.0F, 0.0F);
                    m.leftArm.setPos(5.0F, 2.0F, 0.0F);
                    SwingPoses.pose(m, v, wt, 1.0F, 1.0F, true, true, SwingBench.both(r, t, wt[G_ARM]));
                    now = new float[]{m.leftArm.xRot, m.leftArm.yRot, m.leftArm.zRot};
                    assertTrue(SwingPoses.inHead(turns(now), m.leftArm, m.head, 1.0F) < 0.35F, kind + " in the head at " + t + ": " + SwingPoses.inHead(turns(now), m.leftArm, m.head, 1.0F));
                }
                if (prev != null) {
                    for (int c = 0; c < 3; c++) assertTrue(Math.abs(now[c] - prev[c]) < JUMP, kind + ": the other arm's " + c + " jumps at " + t + " by " + (now[c] - prev[c]));
                }
                prev = now;
            }
        }
    }

    private static ModelPart part(float x, float y, float z) {
        ModelPart p = new ModelPart(List.of(), Map.of());
        p.setPos(x, y, z);
        return p;
    }

    /** A part's turns (x, y, z) as the rotation ModelPart makes of them. */
    private static Quaternionf turns(float[] r) { return new Quaternionf().rotationZYX(r[2], r[1], r[0]); }

    /** What a pose shows of each channel over vanilla's rest: its value, as much as its group shows. */
    private static float[] shown(float[] v, float[] w) {
        float[] s = new float[N];
        for (int c = 0; c < N; c++) {
            // (the body's bend in degrees, the shoulder's push in pixels: both as radians' worth)
            float unit = c == LEAN || c == TWIST || c == TILT ? Mth.DEG_TO_RAD : c == ARM_FWD ? 1.0F / 16.0F : 1.0F;
            s[c] = v[c] * w[groupOf(c)] * unit;
        }
        return s;
    }

    private static float[] step(SwingBench.Run r, float t, float[] v, float[] w, float[] prev, String what) {
        if (r == null || !SwingBench.stance(r, t, CX, v, w)) {
            java.util.Arrays.fill(v, 0.0F);
            java.util.Arrays.fill(w, 0.0F);
        }
        float[] s = shown(v, w);
        if (prev != null) {
            for (int c = 0; c < N; c++) assertTrue(Math.abs(s[c] - prev[c]) < JUMP, what + ": channel " + c + " jumps at " + t + " by " + (s[c] - prev[c]));
        }
        return s;
    }
}
