package com.explorationremix.combat.swing;

import com.explorationremix.combat.Poise;

/**
 * An axe's jump attack, its two-handed slam (Taran 2026-12-01: "Let axes do a heavy jump attack"), with no game in it:
 * the shockwave round where the axe meets the ground (who it reaches, what they take, how far they are thrown) and the
 * ground's heave each client draws, the floor's blocks jumping up and settling in a ring that runs out to the
 * shockwave's edge. Taran's picks on the cards: the creature in front takes the blow (twice an axe hit, see
 * {@link Poise#SLAM_JUMP_DAMAGE}), and the creatures round it a third of it, thrown up and away from the axe with any
 * strike they were winding up stopped; about 3 blocks round from a hop, about 5 from a long drop; the ground jumps.
 */
public final class SlamRules {
    private SlamRules() {}

    // ------------------------------------------------------------------------------------------------ the shockwave

    /** Its reach (blocks, on the flat, from where the axe meets the ground) from a hop, and from a drop of 8 blocks or more. */
    public static final double RADIUS = 3.0, RADIUS_FULL = 5.0;
    /** The axe meets the ground this far in front of the player (blocks, on the flat). */
    public static final double AHEAD = 1.0;
    /** What a creature in it takes: this share of the slam's blow next to the axe, falling to {@code EDGE} of that at its edge. */
    public static final float SHARE = 1.0F / 3.0F, EDGE = 0.7F;
    /** The most creatures one shockwave strikes (the nearest). */
    public static final int MOST = 16;
    /** Creatures whose feet are up to this far below or above the ground the player came down on stand on it (a step). */
    public static final double BELOW = 1.6, ABOVE = 1.6;
    /** Off the ground, a creature is still caught if its feet are no higher than this over that ground: a hop, not flight. */
    public static final double HOP = 0.6;
    /** The throw (blocks a tick), next to the axe and at the edge: out, away from where the axe struck, and up. */
    public static final double OUT_NEAR = 0.6, OUT_EDGE = 0.3, UP_NEAR = 0.45, UP_EDGE = 0.3;

    /** The shockwave's reach after a drop of {@code drop} blocks onto the slam: wider from higher (card: to about 5). */
    public static double radius(double drop) { return RADIUS + (RADIUS_FULL - RADIUS) * Poise.plungeShare(drop); }

    /** How far out something {@code dist} blocks from where the axe struck stands: 0 there, 1 at the edge. */
    public static double out(double dist, double radius) { return radius <= 0.0 ? 1.0 : clamp01(dist / radius); }

    /** The share of the slam's blow a creature {@code k} of the way out takes. */
    public static float share(double k) { return SHARE * (1.0F - (1.0F - EDGE) * (float) clamp01(k)); }

    /** How fast a creature {@code k} of the way out is thrown away from the axe (before what it shrugs off of a knockback). */
    public static double throwOut(double k) { return OUT_NEAR + (OUT_EDGE - OUT_NEAR) * clamp01(k); }

    /** And up. */
    public static double throwUp(double k) { return UP_NEAR + (UP_EDGE - UP_NEAR) * clamp01(k); }

    /**
     * Whether a creature whose feet are {@code rise} blocks over the ground the slam came down on (below it: under 0) is
     * caught: on that ground or a step off it, standing ({@code standing}) or no more than a hop up. Flying things pass
     * over it.
     */
    public static boolean caught(double rise, boolean standing) {
        if (rise < -BELOW || rise > ABOVE) return false;
        return standing || rise <= HOP;
    }

    /** What a shockwave hit of {@code damage} wears off a creature's poise: what an axe's hit of that much does. */
    public static float poise(float damage) { return Math.max(0.0F, damage) * Poise.Weapon.AXE.factor; }

    // ------------------------------------------------------------------------------------------------ the ground's heave

    /** The ring runs out this fast (blocks a tick): 3 blocks in a little over 4 ticks, 5 in 7. */
    public static final double SPEED = 0.7;
    /** Each block jumps up in {@code RISE} ticks from when the ring reaches it, is back down by {@code FALL}, then bounces once until {@code SETTLE}. */
    public static final float RISE = 2.0F, FALL = 5.0F, SETTLE = 7.5F;
    /** How high a block next to the axe jumps at full strength (blocks), and the share of that left at the ring's edge. */
    public static final float HEIGHT = 0.5F, HEIGHT_EDGE = 0.5F;
    /** The bounce, as a share of the jump. */
    public static final float BOUNCE = 0.18F;
    /** A block tilts as it rises and falls, its side nearer the axe leading: this much (degrees) for each block a tick. */
    public static final float TILT = 32.0F, TILT_MOST = 12.0F;

    /** When the ring reaches a block {@code dist} from where the axe struck (ticks after the slam). */
    public static float reach(double dist) { return (float) (Math.max(0.0, dist) / SPEED); }

    /** How high a block {@code dist} from where the axe struck jumps at its highest, in a ring {@code radius} across, at {@code strength} (0 to 1). */
    public static float height(double dist, double radius, float strength) {
        return Math.max(0.0F, strength) * HEIGHT * (1.0F - (1.0F - HEIGHT_EDGE) * (float) out(dist, radius));
    }

    /** How high a block whose jump is {@code top} stands {@code tau} ticks after the ring reached it: nothing before or after. */
    public static float lift(float top, float tau) {
        if (tau <= 0.0F || tau >= SETTLE) return 0.0F;
        if (tau < RISE) {
            float k = 1.0F - tau / RISE;
            return top * (1.0F - k * k);
        }
        if (tau < FALL) {
            float k = (tau - RISE) / (FALL - RISE);
            return top * (1.0F - k * k);
        }
        return top * BOUNCE * (float) Math.sin(Math.PI * (tau - FALL) / (SETTLE - FALL));
    }

    /**
     * How far the block tilts then (degrees; its side nearer the axe up while it rises, down while it falls): never so far
     * that its lower edge dips under where its top lay at rest (it would sink into its neighbours there).
     */
    public static float tilt(float top, float tau) {
        float rising = (lift(top, tau + 0.25F) - lift(top, tau - 0.25F)) * 2.0F;
        float most = Math.min(TILT_MOST, (float) Math.toDegrees(Math.asin(Math.min(1.0F, 2.0F * lift(top, tau)))));
        return Math.max(-most, Math.min(most, rising * TILT));
    }

    /** The whole heave of a ring {@code radius} across, from the slam until the last block has settled (ticks). */
    public static float length(double radius) { return reach(radius) + SETTLE; }

    /** How hard the ground heaves, 0 to 1: a slam that struck a creature hardest, and harder from higher. */
    public static float strength(boolean struck, double drop) {
        return Math.min(1.0F, (struck ? 0.8F : 0.68F) + 0.2F * Poise.plungeShare(drop));
    }

    private static double clamp01(double d) { return d < 0.0 ? 0.0 : Math.min(1.0, d); }
}
