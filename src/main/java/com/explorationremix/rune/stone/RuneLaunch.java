package com.explorationremix.rune.stone;

import net.minecraft.world.phys.Vec3;

/**
 * Where a rune a creature drops goes as it bursts out of the body (0.34.2), before it hangs and flies to whoever killed
 * the creature ({@link FreedRune#fromBody}): up out of the body's middle to a little over its top, a step towards its
 * killer, and the body's runes side by side across that way, the outer ones a little lower, so two or three hang in a
 * shallow arc over the body. Kept apart from the entity, so the tests can check it without the game.
 */
public final class RuneLaunch {
    private RuneLaunch() {}

    /** A rune rises at least this far out of a body, blocks: a small creature's still clears it. */
    public static final double MIN_RISE = 0.9;
    /** And to this far over the body's top. */
    public static final double OVER = 0.35;
    /** It keeps this far under a ceiling over the body, so it never hangs in the rock. */
    public static final double CLEAR = 0.4;
    /** It rises at least this far, however low the ceiling. */
    public static final double LEAST = 0.15;
    /** How far it comes out towards the killer as it rises, blocks. */
    public static final double TOWARDS = 0.3;
    /** How far apart a body's runes hang, side by side, blocks. */
    public static final double APART = 0.5;
    /** How much lower a rune hangs for each place it is off the middle of the row, blocks. */
    public static final double DIP = 0.12;

    /**
     * How far a freed rune goes as it rises for each block a tick it sets off at: it moves {@code rise - 1} times, each
     * move {@code drag} of the last, the first already slowed once (FreedRune.tick).
     */
    public static double reach(int rise, double drag) {
        double sum = 0.0, step = 1.0;
        for (int k = 1; k < rise; k++) {
            step *= drag;
            sum += step;
        }
        return sum;
    }

    /** How high a rune comes up out of the middle of a body {@code height} blocks tall: to {@link #OVER} over its top. */
    public static double rise(double height) { return Math.max(MIN_RISE, height * 0.5 + OVER); }

    /** That rise under a ceiling {@code room} blocks over the body's middle (any more: none in the way). */
    public static double under(double rise, double room) { return Math.max(LEAST, Math.min(rise, room - CLEAR)); }

    /**
     * Where rune {@code index} of {@code of} goes as it rises out of a body, from the body's middle: up {@code rise}
     * blocks (a little less off the middle of the row), {@link #TOWARDS} towards its killer ({@code toKiller}, from
     * the middle to their eyes; straight up when they are right over or under it), and its place in the row across that
     * way, {@link #APART} from the next.
     */
    public static Vec3 fromBody(Vec3 toKiller, double rise, int index, int of) {
        Vec3 flat = new Vec3(toKiller.x, 0.0, toKiller.z);
        boolean over = flat.lengthSqr() < 1.0E-6;
        Vec3 towards = over ? Vec3.ZERO : flat.normalize();
        Vec3 side = over ? new Vec3(1.0, 0.0, 0.0) : new Vec3(-towards.z, 0.0, towards.x);
        double place = of > 1 ? index - (of - 1) * 0.5 : 0.0;
        double up = Math.max(LEAST, rise - DIP * Math.abs(place));
        return towards.scale(TOWARDS).add(side.scale(place * APART)).add(0.0, up, 0.0);
    }
}
