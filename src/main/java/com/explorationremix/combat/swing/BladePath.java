package com.explorationremix.combat.swing;

import net.minecraft.world.phys.Vec3;

/**
 * Where a blade goes as it cuts, across the view of whoever swings it (2026-12-03: the plants a blade passes through
 * rustle along its path, see {@code client.combat.PlantRustle}). The cuts are the swings' own (the first-person keys of
 * {@code client.combat.SwingAnim}, and the armed mobs' moves): the slash from high on the sword side down across to low
 * on the other, the backhand rising back the other way, the chop from overhead down through the middle (also an axe's
 * heave, both jump attacks, an armed mob's hack, heave and chop), and the thrust straight out along the line of sight.
 *
 * <p>A path is a run of turns off the line of sight, first to last along the cut, each {right, up} in degrees, within
 * about the swing's own cone (how far off the line of sight it still finds a target).
 */
public final class BladePath {
    private BladePath() {}

    /** The shapes of cut. */
    public enum Cut { SLASH, BACKHAND, CHOP, THRUST }

    /** A slash's (and a backhand's) ends: across the view this far to each side, from this high to this low (parts of the cone). */
    static final double SIDE = 0.85, HIGH = 0.55, LOW = 0.7;
    /** A chop's: from this far over the line of sight to this far under it, a little from the sword side across the middle. */
    static final double OVER = 1.1, UNDER = 1.0, CHOP_SIDE = 0.12;
    /** A thrust's point wavers this far round the line of sight (part of its cone). */
    static final double POINT = 0.18;

    /** The cut a player's swing makes, as its first-person keys: the chain's slash, backhand and chop, a thrust or a heave, a jump attack's chop. */
    public static Cut of(SwingKind kind, int combo, WeaponProfile w) {
        if (kind == SwingKind.JUMP) return Cut.CHOP;
        if (kind == SwingKind.STRONG) return w.slam() ? Cut.CHOP : Cut.THRUST;
        if (combo >= w.chain() - 1) return Cut.CHOP;
        return combo % 2 == 0 ? Cut.SLASH : Cut.BACKHAND;
    }

    /** {@code n} turns along cut {@code c} through a cone of {@code cone} degrees, first to last: {right, up} each. */
    public static double[][] turns(Cut c, double cone, int n) {
        double[][] out = new double[Math.max(1, n)][2];
        for (int i = 0; i < out.length; i++) {
            double t = out.length == 1 ? 0.5 : i / (double) (out.length - 1);
            switch (c) {
                case SLASH -> {
                    out[i][0] = lerp(t, SIDE, -SIDE) * cone;
                    out[i][1] = lerp(t, HIGH, -LOW) * cone;
                }
                case BACKHAND -> {
                    out[i][0] = lerp(t, -SIDE, SIDE) * cone;
                    out[i][1] = lerp(t, -LOW, HIGH) * cone;
                }
                case CHOP -> {
                    out[i][0] = lerp(t, CHOP_SIDE, -CHOP_SIDE * 0.5) * cone;
                    out[i][1] = lerp(t, OVER, -UNDER) * cone;
                }
                case THRUST -> {
                    // the line of sight first, then round it: the point drives straight out, wavering a little
                    if (i == 0) break;
                    double a = 2.0 * Math.PI * (i - 1) / Math.max(1, out.length - 1);
                    out[i][0] = Math.cos(a) * POINT * cone;
                    out[i][1] = Math.sin(a) * POINT * cone;
                }
            }
        }
        return out;
    }

    /**
     * The way the blade points at turn {@code turn} ({right, up} degrees) off a line of sight at {@code yaw} and
     * {@code pitch} (the game's: yaw grows turning right, pitch grows looking down).
     */
    public static Vec3 direction(float yaw, float pitch, double[] turn) {
        return Vec3.directionFromRotation((float) (pitch - turn[1]), (float) (yaw + turn[0]));
    }

    /**
     * Which way the blade is going at turn {@code i} of {@code dirs} (a cut's directions in order): along the sweep for a
     * slash, backhand or chop; straight out for a thrust.
     */
    public static Vec3 going(Cut c, Vec3[] dirs, int i) {
        if (c == Cut.THRUST || dirs.length < 2) return dirs[0];
        Vec3 d = dirs[Math.min(i + 1, dirs.length - 1)].subtract(dirs[Math.max(i - 1, 0)]);
        return d.lengthSqr() < 1.0E-9 ? dirs[i] : d.normalize();
    }

    private static double lerp(double t, double a, double b) { return a + (b - a) * t; }
}
