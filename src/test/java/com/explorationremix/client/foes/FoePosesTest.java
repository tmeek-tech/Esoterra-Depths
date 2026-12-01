package com.explorationremix.client.foes;

import com.explorationremix.combat.foes.FoeKind;
import com.explorationremix.combat.foes.FoeMove;
import com.explorationremix.combat.foes.FoeRules;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The vanilla foes' natural motion (0.29.3): its springs and its bend maths, and its poses on vanilla's own models (see
 * {@link FoeStage}): feet that stay on the ground as a body bends and walks, no jumps when a move is broken off, a
 * picture that holds still, a blow that rocks it away from where it came from, nothing that ever runs off to NaN; and
 * (0.31.8) wind-ups a little smaller than their full pose, with the blows unchanged.
 */
class FoePosesTest {
    /** Frames a second the tests are drawn at (a tick is 50 ms). */
    private static final float FPS = 60.0F, DT = 20.0F / FPS;

    // ------------------------------------------------------------------------------------------------ springs

    @Test
    void springSettlesTheSameHoweverItIsStepped() {
        FoeSpring a = new FoeSpring(), b = new FoeSpring();
        a.snap(0.0F);
        b.snap(0.0F);
        float peak = 0.0F;
        for (int i = 0; i < 20; i++) {
            a.step(1.0F, 1.0F, 1.4F, 0.62F);
            peak = Math.max(peak, a.x);
        }
        for (int i = 0; i < 200; i++) b.step(1.0F, 0.1F, 1.4F, 0.62F);
        assertEquals(a.x, b.x, 0.02F, "a spring stepped in ticks or in tenths ends up alike");
        assertEquals(1.0F, a.x, 0.02F, "and settles where it is aimed");
        assertTrue(peak > 1.02F, "under-damped, it swings past its aim before it settles: " + peak);
        FoeSpring c = new FoeSpring();
        c.snap(0.0F);
        float over = 0.0F;
        for (int i = 0; i < 40; i++) over = Math.max(over, c.step(1.0F, 0.5F, 1.9F, 1.0F));
        assertTrue(over <= 1.0005F, "fully damped it never overshoots: " + over);
        FoeSpring d = new FoeSpring();
        assertEquals(3.0F, d.step(3.0F, 1.0F, 1.0F, 0.5F), "an unset spring starts at its aim");
        d.step(3.0F, 1.0E6F, 1.0F, 0.5F);
        assertTrue(Float.isFinite(d.x), "a huge step never blows up");
    }

    // ------------------------------------------------------------------------------------------------ bend maths

    @Test
    void bendMatchesHowAModelPartTurns() {
        Random r = new Random(7);
        float[] m = new float[9], ang = new float[3];
        for (int i = 0; i < 500; i++) {
            float x = (r.nextFloat() - 0.5F) * 6.0F, y = (r.nextFloat() - 0.5F) * 3.0F, z = (r.nextFloat() - 0.5F) * 6.0F;
            FoeBend.matrix(x, y, z, m);
            Vector3f v = new Quaternionf().rotationZYX(z, y, x).transform(new Vector3f(0.3F, -1.1F, 0.7F));
            float mx = m[0] * 0.3F + m[1] * -1.1F + m[2] * 0.7F, my = m[3] * 0.3F + m[4] * -1.1F + m[5] * 0.7F, mz = m[6] * 0.3F + m[7] * -1.1F + m[8] * 0.7F;
            // (the game's sines come from a table: good to a ten thousandth or so)
            assertEquals(v.x, mx, 1.0E-3F);
            assertEquals(v.y, my, 1.0E-3F);
            assertEquals(v.z, mz, 1.0E-3F);
            if (Math.abs(y) < 1.5F) {
                // taken apart again, the angles give the same turn
                FoeBend.angles(m, ang);
                Vector3f w = new Quaternionf().rotationZYX(ang[2], ang[1], ang[0]).transform(new Vector3f(0.3F, -1.1F, 0.7F));
                assertEquals(v.x, w.x, 1.0E-3F);
                assertEquals(v.y, w.y, 1.0E-3F);
                assertEquals(v.z, w.z, 1.0E-3F);
            }
        }
        // straight up its middle the angles still give the turn
        FoeBend.matrix(0.4F, Mth.HALF_PI, 0.2F, m);
        FoeBend.angles(m, ang);
        Vector3f a = new Quaternionf().rotationZYX(0.2F, Mth.HALF_PI, 0.4F).transform(new Vector3f(1.0F, 2.0F, 3.0F));
        Vector3f b = new Quaternionf().rotationZYX(ang[2], ang[1], ang[0]).transform(new Vector3f(1.0F, 2.0F, 3.0F));
        assertEquals(a.x, b.x, 1.0E-3F);
        assertEquals(a.y, b.y, 1.0E-3F);
        assertEquals(a.z, b.z, 1.0E-3F);
    }

    // ------------------------------------------------------------------------------------------------ on vanilla's models

    /** A zombie on its own, standing (the new poses unless {@code old}). */
    private static FoeStage.Mob zombie(long seed, boolean old) {
        FoeStage.Mob m = new FoeStage.Mob(FoeKind.ZOMBIE, seed, old);
        m.d.aggressive = true;
        return m;
    }

    /** Draws it at {@code t} (ticks). */
    private static void at(FoeStage.Mob m, float t) {
        m.d.now = t;
        m.age = t;
        m.draw(null);
    }

    @Test
    void feetStayPlantedUnderADeepBend() {
        // bent double over its fists after a missed slam, held still for a picture
        FoeStage.Mob m = zombie(1L, false);
        m.d.held = true;
        FoeStage.move(m.d, 2.0F, 0.0F, FoeMove.SLAM, 0, 0, FoeRules.ZOMBIE.whiff());
        at(m, 2.0F);
        assertTrue(m.motion.lean.x > 35.0F, "it is bent well over: " + m.motion.lean.x);
        HumanoidModel<?> h = (HumanoidModel<?>) m.body.model;
        double stance = 0.0;
        float lowest = Float.MAX_VALUE;
        for (ModelPart leg : new ModelPart[]{h.rightLeg, h.leftLeg}) {
            lowest = Math.min(lowest, FoeStage.lowest(m, leg));
            stance += FoeStage.centre(m, leg)[2] / 2.0;
        }
        assertEquals(0.0F, lowest, 0.02F, "its feet stay on the ground under the bend");
        // (one foot forward and one back, spread: a body tipped about its hips would swing both back)
        assertEquals(0.0, stance, 0.1, "and under its hips, not swung out behind");
        // the old poses tipped the whole body over its feet: its toes went into the ground and its heels came up
        FoeStage.Mob o = zombie(1L, true);
        FoeStage.copy(m.d, o.d);
        at(o, 2.0F);
        float toes = Math.min(FoeStage.lowest(o, ((HumanoidModel<?>) o.body.model).rightLeg), FoeStage.lowest(o, ((HumanoidModel<?>) o.body.model).leftLeg));
        assertTrue(toes < -0.03F, "before, its toes sank into the ground: " + toes);
    }

    @Test
    void walkingItsLowestFootIsOnTheGround() {
        for (FoeKind k : List.of(FoeKind.ZOMBIE, FoeKind.SKELETON, FoeKind.ENDERMAN, FoeKind.VINDICATOR, FoeKind.WITCH, FoeKind.CREEPER)) {
            FoeStage.Mob m = new FoeStage.Mob(k, 3L, false), v = new FoeStage.Mob(k, 3L, true);
            float worstNew = 0.0F, worstOld = 0.0F, deepest = 0.0F, rest = 0.0F;
            for (int f = 0; f < 240; f++) {
                float t = f * DT;
                for (FoeStage.Mob x : new FoeStage.Mob[]{m, v}) {
                    x.d.walk = Math.min(0.5F, t / 20.0F);
                    x.d.pos = 0.5F * t;
                }
                at(m, t);
                at(v, t);
                // (standing, an enderman's feet are a pixel into the ground in vanilla too)
                if (f == 0) rest = feet(m);
                if (f < 90) continue;
                float lo = feet(m) - rest, lv = feet(v) - rest;
                worstNew = Math.max(worstNew, lo);
                deepest = Math.min(deepest, lo);
                worstOld = Math.max(worstOld, lv);
            }
            assertTrue(worstNew < 0.03F, k + ": a foot is always on the ground: " + worstNew);
            assertTrue(deepest > -0.03F, k + ": and never sunk into it: " + deepest);
            assertTrue(worstOld > worstNew, k + ": vanilla's legs float more: " + worstOld + " vs " + worstNew);
        }
    }

    /** The lowest point of its legs (world y). */
    private static float feet(FoeStage.Mob m) {
        float lo = Float.MAX_VALUE;
        if (m.body.model instanceof HumanoidModel<?> h) {
            lo = Math.min(FoeStage.lowest(m, h.rightLeg), FoeStage.lowest(m, h.leftLeg));
        } else {
            for (String n : new String[]{"right_leg", "left_leg", "right_front_leg", "left_front_leg", "right_hind_leg", "left_hind_leg"})
                if (m.body.root().hasChild(n)) lo = Math.min(lo, FoeStage.lowest(m, m.body.part(n)));
        }
        return lo;
    }

    @Test
    void aMoveBrokenOffEasesOutInsteadOfJumping() {
        FoeStage.Mob m = zombie(5L, false), o = zombie(5L, true);
        float worstNew = 0.0F, worstOld = 0.0F;
        float[] lastNew = null, lastOld = null;
        for (int f = 0; f < 90; f++) {
            float t = f * DT;
            for (FoeStage.Mob x : new FoeStage.Mob[]{m, o}) {
                // its fists up over its head, then the server breaks the move off (it was parried)
                if (!FoeStage.move(x.d, t, 0.0F, FoeMove.SLAM, 10, 4, 10) || t > 9.5F) FoeStage.idle(x.d);
            }
            at(m, t);
            at(o, t);
            float[] pn = arms(m), po = arms(o);
            if (lastNew != null && f > 3) {
                for (int i = 0; i < pn.length; i++) {
                    worstNew = Math.max(worstNew, Math.abs(pn[i] - lastNew[i]));
                    worstOld = Math.max(worstOld, Math.abs(po[i] - lastOld[i]));
                }
            }
            lastNew = pn;
            lastOld = po;
        }
        assertTrue(worstOld > 1.0F, "before, the arms jumped down at once: " + worstOld);
        assertTrue(worstNew < 0.35F, "now they swing down over a few frames: " + worstNew);
    }

    private static float[] arms(FoeStage.Mob m) {
        HumanoidModel<?> h = (HumanoidModel<?>) m.body.model;
        return new float[]{h.rightArm.xRot, h.rightArm.yRot, h.rightArm.zRot, h.leftArm.xRot, h.leftArm.yRot, h.leftArm.zRot};
    }

    @Test
    void aHeldPictureIsExactlyItsPose() {
        FoeStage.Mob a = zombie(9L, false), b = zombie(9L, false);
        for (FoeStage.Mob x : new FoeStage.Mob[]{a, b}) {
            x.d.held = true;
            FoeStage.move(x.d, 12.0F, 0.0F, FoeMove.SLAM, 10, 4, 10);
        }
        // one has been drawn a while (its springs had somewhere to be), the other is fresh
        for (int f = 0; f < 30; f++) {
            a.d.held = f > 20;
            at(a, 12.0F + (f > 20 ? 0.0F : (f - 20) * DT));
        }
        at(b, 12.0F);
        assertEquals(a.motion.lean.x, b.motion.lean.x, 1.0E-4F);
        float[] pa = arms(a), pb = arms(b);
        for (int i = 0; i < pa.length; i++) assertEquals(pb[i], pa[i], 1.0E-4F, "arm channel " + i);
    }

    @Test
    void aWindUpGoesThreeQuartersOfTheWayAndTheBlowLandsInFull() {
        // the same zombie three times, held at the end of its slam's wind-up: its full cocked pose (as 0.29.3 drew it),
        // as now, and with no wind-up at all (the base the cocked pose is drawn from)
        FoeStage.Mob full = zombie(15L, false), now = zombie(15L, false), none = zombie(15L, false);
        full.d.windup = 1.0F;
        none.d.windup = 0.0F;
        FoeStage.Mob[] all = {full, now, none};
        for (FoeStage.Mob x : all) {
            x.d.held = true;
            FoeStage.move(x.d, 10.0F, 0.0F, FoeMove.SLAM, 10, 4, 10);
            at(x, 10.0F);
        }
        float k = FoePoses.WINDUP;
        assertTrue(k > 0.6F && k < 0.9F, "a little smaller, not much: " + k);
        float leanFull = full.motion.lean.x - none.motion.lean.x, leanNow = now.motion.lean.x - none.motion.lean.x;
        assertTrue(leanFull < -8.0F, "the full wind-up arches it back: " + leanFull);
        assertEquals(k * leanFull, leanNow, 0.05F, "its arch back");
        float[] af = arms(full), an = arms(now), a0 = arms(none);
        for (int i : new int[]{0, 3}) {
            assertTrue(af[i] - a0[i] < -0.5F, "the full wind-up raises its arms: channel " + i);
            assertEquals(k * (af[i] - a0[i]), an[i] - a0[i], 0.02F, "its arms raised, channel " + i);
        }
        // and the blow is the same blow, landing where it always did
        for (FoeStage.Mob x : all) {
            FoeStage.move(x.d, 14.0F, 0.0F, FoeMove.SLAM, 10, 4, 10);
            at(x, 14.0F);
        }
        assertEquals(full.motion.lean.x, now.motion.lean.x, 1.0E-3F, "its lean in the blow");
        af = arms(full);
        an = arms(now);
        for (int i = 0; i < af.length; i++) assertEquals(af[i], an[i], 1.0E-3F, "its arms in the blow, channel " + i);
    }

    @Test
    void aLayersCopyIsPosedAlike() {
        FoeStage.Mob m = zombie(11L, false);
        for (int f = 0; f < 40; f++) {
            float t = f * DT;
            m.d.walk = 0.4F;
            m.d.pos = 0.4F * t;
            FoeStage.move(m.d, t, 5.0F, FoeMove.SLAM, 10, 4, 10);
            at(m, t);
        }
        float[] first = arms(m);
        HumanoidModel<?> h = (HumanoidModel<?>) m.body.model;
        float leg = h.rightLeg.xRot, y = h.body.y;
        // the clothes layer poses its copy of the model: vanilla's animation, then the poses again, the same frame
        FoeStage.vanilla(m);
        FoePoses.partsFrame(m.body.model, m.motion);
        float[] again = arms(m);
        for (int i = 0; i < first.length; i++) assertEquals(first[i], again[i], 1.0E-6F);
        assertEquals(leg, h.rightLeg.xRot, 1.0E-6F);
        assertEquals(y, h.body.y, 1.0E-6F);
    }

    @Test
    void aBlowRocksItAwayFromWhereItCameFrom() {
        // facing +z (its right is -x): hit from in front, then from its right
        FoeStage.Mob m = zombie(13L, false);
        HumanoidModel<?> h = (HumanoidModel<?>) m.body.model;
        for (int f = 0; f < 60; f++) at(m, f * DT);
        double[] still = FoeStage.centre(m, h.head);
        double back = 0.0, left = 0.0;
        for (int f = 0; f < 30; f++) {
            float t = 20.0F + f * DT;
            hit(m.d, t, 20.0F, 1.0F, 0.0F);
            at(m, t);
            back = Math.min(back, FoeStage.centre(m, h.head)[2] - still[2]);
        }
        assertTrue(back < -0.08, "hit from the front, its head is thrown back: " + back);
        for (int f = 0; f < 120; f++) {
            float t = 40.0F + f * DT;
            hit(m.d, t, 40.0F, 1.0F, 0.0F);
            at(m, t);
        }
        assertEquals(still[2], FoeStage.centre(m, h.head)[2], 0.04, "and it settles back where it stood");
        // (measured again just before the next blow: its weight may have shifted since)
        still = FoeStage.centre(m, h.head);
        for (int f = 0; f < 30; f++) {
            float t = 80.0F + f * DT;
            hit(m.d, t, 80.0F, 0.0F, 1.0F);
            at(m, t);
            left = Math.max(left, FoeStage.centre(m, h.head)[0] - still[0]);
        }
        assertTrue(left > 0.06, "hit from its right, its head is thrown to its left: " + left);
    }

    /** A blow landed at {@code at} from along its front and to its right. */
    private static void hit(FoePoses.Drive d, float t, float at, float front, float side) {
        float since = t - at;
        d.hurtTime = since < 10.0F ? 10 - (int) since : 0;
        d.hurt = Mth.clamp((10.0F - since) / 10.0F, 0.0F, 1.0F);
        d.hitKnown = true;
        d.hitFront = front;
        d.hitSide = side;
    }

    @Test
    void everyKindStaysFiniteWhateverHappens() {
        Random r = new Random(99);
        FoeMove[] moves = FoeMove.values();
        FoeMove.Phase[] phases = FoeMove.Phase.values();
        for (FoeKind k : FoeKind.values()) {
            if (k == FoeKind.SLIME) continue;
            FoeStage.Mob m = new FoeStage.Mob(k, r.nextLong(), false);
            float t = 0.0F;
            for (int f = 0; f < 600; f++) {
                // frames long and short, a few back in time (a world rejoined), now and then the same frame twice
                float step = r.nextInt(30) == 0 ? -3.0F : r.nextInt(25) == 0 ? 30.0F : r.nextInt(8) == 0 ? 0.0F : r.nextFloat() * 1.5F;
                t += step;
                FoePoses.Drive d = m.d;
                if (r.nextInt(12) == 0) {
                    d.move = moves[r.nextInt(moves.length)];
                    d.phase = phases[r.nextInt(phases.length)];
                    d.len = 1 + r.nextInt(30);
                    d.el = -2.0F + r.nextFloat() * 50.0F;
                }
                d.el += Math.max(0.0F, step);
                d.held = r.nextInt(40) == 0;
                d.walk = r.nextFloat() < 0.5F ? 0.0F : r.nextFloat();
                d.pos += d.walk * Math.max(0.0F, step);
                d.ground = r.nextInt(10) != 0;
                d.water = r.nextInt(30) == 0;
                d.riding = r.nextInt(50) == 0;
                d.dead = r.nextInt(200) == 0;
                d.aggressive = r.nextBoolean();
                d.bow = k == FoeKind.SKELETON && r.nextBoolean();
                d.leftHanded = r.nextInt(5) == 0;
                if (r.nextInt(20) == 0) d.hurtTime = 10;
                else if (d.hurtTime > 0 && step > 0.0F) d.hurtTime--;
                d.hurt = d.hurtTime / 10.0F;
                d.hitKnown = r.nextBoolean();
                double a = r.nextDouble() * Math.PI * 2.0;
                d.hitFront = (float) Math.cos(a);
                d.hitSide = (float) Math.sin(a);
                d.reel = r.nextInt(6) == 0 ? r.nextFloat() : 0.0F;
                d.swell = k == FoeKind.CREEPER ? r.nextFloat() : 0.0F;
                m.headYaw = (r.nextFloat() - 0.5F) * 120.0F;
                m.headPitch = (r.nextFloat() - 0.5F) * 120.0F;
                at(m, t);
                for (FoeSpring s : new FoeSpring[]{m.motion.lean, m.motion.twist, m.motion.roll, m.motion.lift, m.motion.wide, m.motion.tall})
                    assertTrue(Float.isFinite(s.x) && Math.abs(s.x) < 200.0F, k + " body at frame " + f + ": " + s.x);
                for (ModelPart p : m.body.drawn) check(k, f, p);
            }
        }
    }

    private static void check(FoeKind k, int f, ModelPart p) {
        p.getAllParts().forEach(q -> {
            for (float v : new float[]{q.xRot, q.yRot, q.zRot, q.x, q.y, q.z})
                assertTrue(Float.isFinite(v) && Math.abs(v) < 100.0F, k + " part at frame " + f + ": " + v);
        });
    }

    @Test
    void eachZombieWalksItsOwnWay() {
        Set<String> gaits = new HashSet<>();
        for (long seed = 0; seed < 64; seed++) {
            FoeMotion.Traits a = new FoeMotion.Traits(FoeMotion.Traits.mix(seed)), b = new FoeMotion.Traits(FoeMotion.Traits.mix(seed));
            assertEquals(a.limp, b.limp);
            assertEquals(a.headTilt, b.headTilt);
            gaits.add(a.lurch >= 9.0F ? "lurch" : a.limp >= 0.55F ? "limp" : a.limp >= 0.3F ? "drag" : "steady");
            assertTrue(a.breath >= 55.0F && a.breath <= 85.0F && a.shift >= 90.0F && a.shift <= 170.0F);
        }
        assertEquals(4, gaits.size(), "every kind of walk turns up: " + gaits);
        FoeMotion.Traits x = FoeMotion.Traits.of(1L, 2L), y = FoeMotion.Traits.of(2L, 1L);
        assertFalse(x.phase == y.phase && x.limp == y.limp, "two mobs are not alike");
    }

    @Test
    void theDeadAreLeftToVanillasFall() {
        FoeStage.Mob m = zombie(17L, false);
        for (int f = 0; f < 54; f++) {
            float t = f * DT;
            FoeStage.move(m.d, t, 0.0F, FoeMove.SLAM, 10, 4, 24);
            at(m, t);
        }
        assertTrue(m.motion.lean.x > 20.0F, "bent over its fists: " + m.motion.lean.x);
        m.d.dead = true;
        for (int f = 0; f < 90; f++) at(m, 18.0F + f * DT);
        assertEquals(0.0F, m.motion.lean.x, 0.5F);
        assertEquals(0.0F, m.motion.twist.x, 0.5F);
    }
}
