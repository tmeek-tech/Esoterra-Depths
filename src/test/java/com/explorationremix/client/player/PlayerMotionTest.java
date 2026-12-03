package com.explorationremix.client.player;

import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Players' third-person moves on vanilla's model (2026-12-03): the feet stay where they stand as the body bends, food
 * reaches the mouth, the hands go up the ladder, a drink tips the head back, a blow's jolt settles, and nothing ever
 * comes out of it broken.
 */
class PlayerMotionTest {
    /** A player standing at the origin facing +z, its springs put where they are aimed ({@code held}). */
    private static PlayerStage.Actor standing(boolean vanilla) {
        PlayerStage.Actor a = new PlayerStage.Actor(vanilla, 42L);
        PlayerMotion.Drive d = a.d();
        d.held = true;
        d.now = 100.0F;
        return a;
    }

    /** The bottom of a foot, as last posed (world). */
    private static Vector3f foot(PlayerStage.Actor a, ModelPart leg) {
        // a leg's box runs 12 px down from its pivot, 4 px square
        return PlayerStage.at(a, leg, 0.0F, 12.0F, 0.0F);
    }

    private static float flat(Vector3f a, Vector3f b) {
        return (float) Math.hypot(a.x - b.x, a.z - b.z);
    }

    @Test
    void theFeetStayWhereTheyStandAsTheBodyBendsAtTheHips() {
        PlayerStage.Actor still = standing(true), bent = standing(false);
        still.draw(null, 100.0F);
        // its deepest landing crouch
        PlayerMotion.Drive d = bent.d();
        d.landDepth = 1.0F;
        d.landAt = d.now - PlayerMoves.LAND_DOWN * PlayerMoves.landTime(1.0F);
        bent.draw(null, 100.0F);
        for (boolean right : new boolean[]{true, false}) {
            Vector3f a = foot(still, right ? still.model.rightLeg : still.model.leftLeg);
            Vector3f b = foot(bent, right ? bent.model.rightLeg : bent.model.leftLeg);
            // only let down and set back a little, as vanilla's sneak does
            assertTrue(flat(a, b) <= PlayerMotion.LAND_BACK + 0.02F, "a foot slid " + flat(a, b) + " blocks as the body bent");
            assertTrue(Math.abs(a.y - b.y - PlayerMotion.LAND_SINK) < 0.02F, "a foot was let down " + (a.y - b.y));
        }
        // and the head came forward and down
        Vector3f h0 = PlayerStage.at(still, still.model.head, 0.0F, -4.0F, 0.0F), h1 = PlayerStage.at(bent, bent.model.head, 0.0F, -4.0F, 0.0F);
        assertTrue(h1.z > h0.z + 0.15F && h1.y < h0.y - 0.2F, "the head didn't come forward and down: " + h0 + " to " + h1);
    }

    @Test
    void standingIdleItsWeightShiftsButItsFeetDont() {
        PlayerStage.Actor still = standing(true), idle = standing(false);
        PlayerMotion.Drive d = idle.d();
        d.still = 100.0F;
        float moved = 0.0F, rolled = 0.0F;
        for (int t = 0; t < 600; t += 7) {
            d.now = t;
            still.draw(null, t);
            idle.draw(null, t);
            for (boolean right : new boolean[]{true, false}) {
                Vector3f a = foot(still, right ? still.model.rightLeg : still.model.leftLeg);
                Vector3f b = foot(idle, right ? idle.model.rightLeg : idle.model.leftLeg);
                moved = Math.max(moved, flat(a, b));
            }
            rolled = Math.max(rolled, Math.abs(idle.motion.roll.x));
        }
        // (the free leg eases out a pixel or so)
        assertTrue(moved < 0.09F, "a foot wandered " + moved + " blocks while it stood");
        assertTrue(rolled > 1.0F, "its weight never shifted: roll " + rolled);
    }

    @Test
    void foodReachesItsMouth() {
        PlayerStage.Actor a = standing(false);
        a.holdRight = true;
        PlayerMotion.Drive d = a.d();
        d.use = PlayerMotion.EAT;
        d.useLen = 32.0F;
        // a bite's start: at its mouth
        d.useTicks = 8.0F;
        a.draw(null, 100.0F);
        Vector3f hand = PlayerStage.at(a, a.model.rightArm, -1.0F, 9.0F, 0.0F);
        Vector3f mouth = PlayerStage.at(a, a.model.head, 0.0F, -2.0F, -4.0F);
        float gap = hand.distance(mouth);
        assertTrue(gap < 0.3F, "the hand is " + gap + " blocks from the mouth");
        // and in front of it, not in its face
        assertTrue(hand.z > mouth.z, "the hand is behind the mouth");
    }

    @Test
    void aDrinkTipsTheHeadBackAndTheBottleUp() {
        PlayerStage.Actor a = standing(false), v = standing(true);
        a.holdRight = v.holdRight = true;
        PlayerMotion.Drive d = a.d();
        d.use = PlayerMotion.DRINK;
        d.useLen = 32.0F;
        d.useTicks = 28.0F;
        a.draw(null, 100.0F);
        v.draw(null, 100.0F);
        assertTrue(a.model.head.xRot < -0.4F, "the head isn't tipped back: " + a.model.head.xRot);
        Vector3f hand = PlayerStage.at(a, a.model.rightArm, -1.0F, 9.0F, 0.0F), held = PlayerStage.at(v, v.model.rightArm, -1.0F, 9.0F, 0.0F);
        assertTrue(hand.y > held.y + 0.5F, "the bottle isn't up at the mouth");
    }

    @Test
    void onALadderBothHandsAreUpInFrontAndTakeTurns() {
        PlayerStage.Actor a = standing(false);
        PlayerMotion.Drive d = a.d();
        d.climb = true;
        d.ground = false;
        float lowest = Float.MAX_VALUE, highestR = -Float.MAX_VALUE, lowestR = Float.MAX_VALUE;
        Vector3f shoulder = null;
        for (int i = 0; i < 16; i++) {
            d.climbY = i * PlayerMoves.CLIMB_ROUND / 16.0F;
            a.y = d.climbY;
            a.draw(null, 100.0F);
            shoulder = PlayerStage.at(a, a.model.rightArm, 0.0F, 0.0F, 0.0F);
            for (ModelPart arm : new ModelPart[]{a.model.rightArm, a.model.leftArm}) {
                Vector3f hand = PlayerStage.at(a, arm, arm == a.model.rightArm ? -1.0F : 1.0F, 10.0F, 0.0F);
                lowest = Math.min(lowest, hand.y - shoulder.y);
                assertTrue(hand.z > shoulder.z + 0.12F, "a hand isn't out in front on the ladder: " + hand + " from the shoulder " + shoulder);
            }
            Vector3f r = PlayerStage.at(a, a.model.rightArm, -1.0F, 10.0F, 0.0F);
            highestR = Math.max(highestR, r.y - shoulder.y);
            lowestR = Math.min(lowestR, r.y - shoulder.y);
        }
        assertTrue(lowest > 0.15F, "a hand fell below " + lowest + " blocks over its shoulder");
        assertTrue(highestR - lowestR > 0.12F, "the right hand doesn't reach up and pull down: " + (highestR - lowestR));
    }

    @Test
    void aBlowFromTheFrontRocksItBackAndItSettles() {
        PlayerStage.Actor a = standing(false);
        PlayerMotion.Drive d = a.d();
        a.draw(null, 100.0F);
        d.held = false;
        PlayerMotion.jolt(a.motion, 1.0F, 0.0F, 1.0F);
        float most = 0.0F;
        for (int i = 1; i <= 60; i++) {
            d.now = 100.0F + i * 0.5F;
            a.draw(null, d.now);
            most = Math.min(most, a.motion.lean.x);
        }
        assertTrue(most < -5.0F, "it barely rocked back: " + most);
        assertTrue(Math.abs(a.motion.lean.x) < 0.5F, "it hadn't settled 30 ticks on: " + a.motion.lean.x);
    }

    @Test
    void whateverItDoesNothingComesOutBroken() {
        PlayerStage.Actor a = new PlayerStage.Actor(false, 7L);
        PlayerMotion.Drive d = a.d();
        Random r = new Random(5L);
        float t = 0.0F;
        for (int i = 0; i < 3000; i++) {
            t += r.nextFloat() < 0.02F ? 6.0F : r.nextFloat() * 1.5F;
            d.now = t;
            if (r.nextFloat() < 0.05F) {
                d.walk = r.nextFloat();
                d.fwd = (r.nextFloat() - 0.3F) * 0.3F;
                d.turn = (r.nextFloat() - 0.5F) * 30.0F;
                d.sprint = r.nextBoolean();
                d.ground = r.nextFloat() < 0.7F;
                d.air = !d.ground && r.nextBoolean();
                d.fallen = r.nextFloat() * 20.0F;
                d.falling = r.nextBoolean();
                d.climb = !d.ground && !d.air;
                d.use = r.nextInt(3);
                d.useTicks = r.nextFloat() * 32.0F;
                d.useRight = r.nextBoolean();
                d.busy = r.nextFloat() < 0.1F;
                d.crouch = r.nextFloat() < 0.1F;
                d.still = r.nextFloat() * 60.0F;
                d.scale = r.nextFloat() * 2.0F;
                if (r.nextFloat() < 0.2F) {
                    d.landAt = t;
                    d.landDepth = r.nextFloat();
                }
                if (r.nextFloat() < 0.2F) PlayerMotion.jolt(a.motion, r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, 1.5F);
            }
            d.pos += d.walk;
            d.climbY += d.climb ? 0.1F : 0.0F;
            a.headYaw = (r.nextFloat() - 0.5F) * 100.0F;
            a.headPitch = (r.nextFloat() - 0.5F) * 170.0F;
            a.walk = d.walk;
            a.pos = d.pos;
            a.draw(null, t);
            for (ModelPart p : a.parts()) {
                assertTrue(Float.isFinite(p.xRot) && Float.isFinite(p.yRot) && Float.isFinite(p.zRot), "a part's turn broke at " + t);
                assertTrue(Math.abs(p.xRot) < 7.0F && Math.abs(p.yRot) < 7.0F && Math.abs(p.zRot) < 7.0F, "a part spun round at " + t);
            }
            assertTrue(Math.abs(a.motion.lean.x) < 90.0F && Math.abs(a.motion.roll.x) < 90.0F && Math.abs(a.motion.twist.x) < 90.0F,
                    "the body folded over at " + t);
        }
    }
}
