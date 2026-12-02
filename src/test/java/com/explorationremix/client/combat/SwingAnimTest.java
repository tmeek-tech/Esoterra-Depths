package com.explorationremix.client.combat;

import com.explorationremix.client.combat.SwingAnim.Hand;
import com.explorationremix.combat.swing.SwingKind;
import com.explorationremix.combat.swing.WeaponProfile;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The first-person swing poses: their turns as the pose stack makes them, the cut's curve, and no jumps anywhere. */
class SwingAnimTest {
    /** The blade's line in the item's own space (its grip to its tip, as vanilla's handheld display turns it). */
    private static final Vector3f BLADE = new Vector3f(0.0F, 0.9397F, 0.3420F);

    @Test
    void aPoseTurnsAsYawThenPitchThenRoll() {
        Hand h = Hand.of(0, 0, 0, 30.0F, -20.0F, 10.0F);
        Quaternionf expected = new Quaternionf().rotateY((float) Math.toRadians(30)).rotateX((float) Math.toRadians(-20))
                .rotateZ((float) Math.toRadians(10));
        Vector3f a = h.turn().transform(new Vector3f(BLADE)), b = expected.transform(new Vector3f(BLADE));
        assertTrue(a.distance(b) < 1.0E-5F, a + " vs " + b);
        // the left hand's mirror: x flipped
        Vector3f m = h.mirroredTurn().transform(new Vector3f(-BLADE.x, BLADE.y, BLADE.z));
        assertTrue(Math.abs(m.x + a.x) < 1.0E-5F && Math.abs(m.y - a.y) < 1.0E-5F && Math.abs(m.z - a.z) < 1.0E-5F, m + " vs " + a);
    }

    @Test
    void aCutPassesThroughItsMiddlePose() {
        for (SwingAnim.Keys k : new SwingAnim.Keys[]{SwingAnim.SLASH, SwingAnim.BACKHAND, SwingAnim.CHOP}) {
            Hand h = Hand.curve(k.windup(), k.mid(), k.follow(), 0.5F);
            assertEquals(k.mid().x(), h.x(), 1.0E-5F);
            assertEquals(k.mid().y(), h.y(), 1.0E-5F);
            Vector3f a = h.turn().transform(new Vector3f(BLADE)), b = k.mid().turn().transform(new Vector3f(BLADE));
            assertTrue(a.distance(b) < 1.0E-4F, a + " vs " + b);
        }
    }

    /** Every swing, alone and chained, moves the blade smoothly: no frame where it jumps, from its start back to rest. */
    @Test
    void theBladeNeverJumps() {
        for (WeaponProfile w : new WeaponProfile[]{WeaponProfile.SWORD, WeaponProfile.AXE}) {
            Hand from = Hand.REST;
            for (int combo = 0; combo < w.chain(); combo++) {
                // each chained swing starts where the one before is when its recovery ends
                from = run(w, SwingKind.LIGHT, combo, from, w.lightWindup() + w.lightRecover(), -1.0F, -1.0F);
            }
            run(w, SwingKind.STRONG, 0, Hand.REST, SwingAnim.length(shape(w, SwingKind.STRONG, 0, w.holdAt() - 1.0F, w.strongWindup())),
                    w.holdAt() - 1.0F, -1.0F);
            if (w.jumps()) {
                // held overhead a while in the air, then brought down as the player lands
                float land = 14.0F;
                Hand end = run(w, SwingKind.JUMP, 0, Hand.REST, SwingAnim.length(shape(w, SwingKind.JUMP, 0, w.holdAt() - 1.0F, land)),
                        w.holdAt() - 1.0F, land);
                assertTrue(dist(end, Hand.REST) < 1.0E-4F, "a jump attack's blade back at rest");
            }
            Hand end = run(w, SwingKind.LIGHT, 0, Hand.REST, SwingAnim.length(shape(w, SwingKind.LIGHT, 0, -1.0F, w.lightWindup())), -1.0F, -1.0F);
            assertTrue(dist(end, Hand.REST) < 1.0E-4F, "back at rest");
        }
    }

    /** A jump attack waits overhead for as long as the player is in the air: never over, and still until it lands. */
    @Test
    void aJumpAttackWaitsOverheadUntilItLands() {
        WeaponProfile w = WeaponProfile.SWORD;
        SwingAnim.Shape waiting = shape(w, SwingKind.JUMP, 0, w.holdAt() - 1.0F, SwingAnim.NOT_YET);
        assertEquals(Float.MAX_VALUE, SwingAnim.length(waiting));
        assertEquals(0.0F, SwingAnim.cutting(waiting, 30.0F));
        Hand a = SwingAnim.hand(waiting, Hand.REST, 20.0F, 0.0F), b = SwingAnim.hand(waiting, Hand.REST, 40.0F, 0.0F);
        assertTrue(dist(a, b) < 0.02F, "it holds overhead: " + dist(a, b));
        assertTrue(dist(a, Hand.of(-0.352F, 0.795F, 0.202F, 76.9F, -29.1F, -13.3F)) < 0.05F, "overhead");
    }

    /**
     * Taran 2026-12-01: an axe's jump attack is its two-handed slam: raised high overhead, brought down through the middle
     * of the view into the ground ahead. A sword's is still its smash.
     */
    @Test
    void anAxesJumpAttackIsItsTwoHandedSlam() {
        assertTrue(SwingAnim.keys(SwingKind.JUMP, 0, WeaponProfile.AXE) == SwingAnim.AXE_SLAM);
        assertTrue(SwingAnim.keys(SwingKind.JUMP, 0, WeaponProfile.SWORD) == SwingAnim.SMASH);
        SwingAnim.Keys k = SwingAnim.AXE_SLAM;
        // the hand comes from high overhead to low, and in towards the middle of the view (vanilla holds it on the right)
        assertTrue(k.windup().y() > k.mid().y() && k.mid().y() > k.follow().y());
        assertTrue(Math.abs(0.56F + k.follow().x()) < 0.2F, "ends near the middle: " + k.follow().x());
        // third person: both arms up over the head, then down before the body as it leans in
        assertTrue(k.bodyWindup().armX() < -2.5F && k.bodyFollow().armX() > -1.2F);
        assertTrue(k.bodyFollow().lean() > k.bodyWindup().lean());
        // the axe's turn in the fists: from a light swing's as it rises, to the slam's own, then down into the ground
        WeaponProfile w = WeaponProfile.AXE;
        float up = w.holdAt() - 1.0F, land = 14.0F;
        SwingAnim.Shape s = shape(w, SwingKind.JUMP, 0, up, land);
        assertEquals(-1.0F, SwingAnim.slamGrip(s, up, -1.0F), 1.0E-5F);
        assertEquals(SwingAnim.SLAM_GRIP_UP, SwingAnim.slamGrip(s, up + SwingAnim.JUMP_RISE, -1.0F), 1.0E-5F);
        assertEquals(SwingAnim.SLAM_GRIP_DOWN, SwingAnim.slamGrip(s, land + SwingAnim.JUMP_TAIL, -1.0F), 1.0E-5F);
        float last = SwingAnim.slamGrip(s, up, -1.0F);
        for (float t = up; t < land + 6.0F; t += 0.02F) {
            float g = SwingAnim.slamGrip(s, t, -1.0F);
            assertTrue(Math.abs(g - last) < 0.06F, "the grip jumps at " + t);
            last = g;
        }
        // the body bends into the blow as it comes down, and no sooner
        assertEquals(0.0F, SwingAnim.slamBend(s, land), 1.0E-6F);
        assertEquals(1.0F, SwingAnim.slamBend(s, land + SwingAnim.JUMP_TAIL), 1.0E-6F);
        float bent = 0.0F;
        for (float t = up; t < land + 6.0F; t += 0.02F) {
            float b = SwingAnim.slamBend(s, t);
            assertTrue(b >= bent - 1.0E-6F && b - bent < 0.08F, "the bend jumps at " + t);
            bent = b;
        }
    }

    /**
     * Taran 2026-12-02, the card "player axe strong": an axe's strong attack is a two-handed heave, the slam's poses
     * (overhead, then down the middle), risen from the light swing it began as, coming down quicker than a thrust goes
     * out, and back at rest; a sword's is still its thrust.
     */
    @Test
    void anAxesStrongAttackIsATwoHandedHeave() {
        WeaponProfile w = WeaponProfile.AXE;
        assertTrue(SwingAnim.keys(SwingKind.STRONG, 0, w) == SwingAnim.AXE_HEAVE);
        assertTrue(SwingAnim.keys(SwingKind.STRONG, 0, WeaponProfile.SWORD) == SwingAnim.THRUST);
        SwingAnim.Keys k = SwingAnim.AXE_HEAVE, slam = SwingAnim.AXE_SLAM;
        assertTrue(dist(k.windup(), slam.windup()) < 1.0E-6F && dist(k.follow(), slam.follow()) < 1.0E-6F);
        assertEquals(slam.bodyWindup(), k.bodyWindup());
        float up = w.holdAt() - 1.0F, land = w.strongWindup();
        SwingAnim.Shape s = shape(w, SwingKind.STRONG, 0, up, land);
        assertTrue(SwingAnim.heave(s));
        assertFalse(SwingAnim.heave(shape(WeaponProfile.SWORD, SwingKind.STRONG, 0, up, WeaponProfile.SWORD.strongWindup())));
        // up overhead by the time it comes down, and half way down the middle as it lands
        Hand top = SwingAnim.hand(s, Hand.REST, land - SwingAnim.HEAVE_LEAD, 0.0F);
        assertTrue(top.y() > 0.7F, "overhead: " + top.y());
        Hand at = SwingAnim.hand(s, Hand.REST, land, 0.0F);
        assertTrue(at.y() < top.y() && at.y() > k.follow().y(), "on its way down as it lands: " + at.y());
        assertEquals(1.0F, SwingAnim.risen(s, land - SwingAnim.HEAVE_LEAD), 1.0E-5F);
        // the body bends into it as it comes down, and the axe's turn follows the slam's
        assertEquals(0.0F, SwingAnim.slamBend(s, land - SwingAnim.HEAVE_LEAD), 1.0E-6F);
        assertEquals(1.0F, SwingAnim.slamBend(s, land + SwingAnim.HEAVE_TAIL), 1.0E-6F);
        assertEquals(SwingAnim.SLAM_GRIP_DOWN, SwingAnim.slamGrip(s, land + SwingAnim.HEAVE_TAIL, -1.0F), 1.0E-5F);
        Hand end = SwingAnim.hand(s, Hand.REST, SwingAnim.length(s), 0.0F);
        assertTrue(dist(end, Hand.REST) < 1.0E-4F, "back at rest");
    }

    /**
     * A guard a Mossback's jaws won't let up (2026-12-02): the sword starts up towards the guard, is wrenched down under
     * rest and settles back, with no frame where it jumps.
     */
    @Test
    void aGuardTheJawsWontLetUpStartsUpAndIsWrenchedDown() {
        assertTrue(dist(SwingAnim.strain(0.0F), Hand.REST) < 1.0E-5F);
        assertTrue(dist(SwingAnim.strain(SwingAnim.strainLength()), Hand.REST) < 1.0E-5F);
        Hand top = SwingAnim.strain(SwingAnim.STRAIN_UP);
        assertTrue(top.y() > 0.05F, "it starts up: " + top.y());
        assertTrue(dist(top, SwingAnim.GUARD) < dist(Hand.REST, SwingAnim.GUARD), "towards the guard");
        Hand low = SwingAnim.strain(SwingAnim.STRAIN_UP + SwingAnim.STRAIN_WRENCH);
        assertTrue(low.y() < -0.05F, "wrenched down under rest: " + low.y());
        Hand last = Hand.REST;
        for (float t = 0.0F; t <= SwingAnim.strainLength() + 0.5F; t += 0.02F) {
            Hand h = SwingAnim.strain(t);
            assertTrue(dist(last, h) < 6.0F * 0.02F, "the blade jumps " + dist(last, h) + " at " + t);
            last = h;
        }
    }

    /** One swing's shape: {@code kind} (a light one until {@code upgradeAt}, if heavy), landing at {@code land}. */
    private static SwingAnim.Shape shape(WeaponProfile w, SwingKind kind, int combo, float upgradeAt, float land) {
        SwingAnim.Keys light = SwingAnim.keys(SwingKind.LIGHT, combo, w);
        float hold = switch (kind) {
            case STRONG -> w.lungeTicks();
            case JUMP -> w.jumpRecover();
            default -> w.lightRecover();
        };
        return new SwingAnim.Shape(kind, SwingAnim.keys(kind, combo, w), SwingKind.LIGHT, light, w.lightWindup(), upgradeAt, land, hold);
    }

    /**
     * A swing as the renderer draws it: a heavy one is a light one until it turns at {@code upgradeAt}; a jump attack
     * comes down at {@code landAt}.
     */
    private static Hand run(WeaponProfile w, SwingKind kind, int combo, Hand from, float until, float upgradeAt, float landAt) {
        float step = 0.02F;
        Hand last = from;
        // the fastest the blade's tip moves is in the middle of a cut, about 3 blocks a tick; anything past twice that in
        // one step is a jump
        float most = 6.0F * step;
        int steps = Math.round(until / step);
        for (int i = 0; i <= steps; i++) {
            float t = i == steps ? until : i * step;
            boolean heavy = kind.heavy() && t >= upgradeAt;
            SwingKind now = heavy ? kind : SwingKind.LIGHT;
            float land = now == SwingKind.JUMP ? (t >= landAt ? landAt : SwingAnim.NOT_YET) : w.windup(now);
            SwingAnim.Shape sh = shape(w, now, combo, heavy ? upgradeAt : -1.0F, land);
            Hand h = SwingAnim.hand(sh, from, t, 0.0F);
            float d = dist(last, h);
            assertTrue(d < most, w.name() + " " + kind + " " + combo + ": the blade jumps " + d + " at " + t);
            last = h;
        }
        return last;
    }

    /** How far apart the blade's tip is in two poses (blocks), the grip turned about where it sits. */
    private static float dist(Hand a, Hand b) {
        Vector3f ta = a.turn().transform(new Vector3f(BLADE)).mul(0.78F).add(a.x(), a.y(), a.z());
        Vector3f tb = b.turn().transform(new Vector3f(BLADE)).mul(0.78F).add(b.x(), b.y(), b.z());
        return ta.distance(tb);
    }
}
