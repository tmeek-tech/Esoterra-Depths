package com.explorationremix.creature;

/**
 * When one more of Alex's Mobs' skreechers may come out by itself ({@link Skreechers}), over plain numbers so it can be
 * tested on its own.
 *
 * <p>A new one comes out only once {@code gap} ticks have passed since the last came out round the nearest player, while
 * fewer than {@code most} are within {@link #REACH} blocks of that player, and none within {@code spacing} blocks of the
 * spot.
 */
public final class SkreecherRule {
    private SkreecherRule() {}

    /** How far from a player the game puts out monsters (beyond it they go at once): the reach counted round a player. */
    public static final double REACH = 128;

    /** What the rule says of a spot. */
    public enum Verdict {
        COMES_OUT, TOO_SOON, TOO_MANY, TOO_CLOSE;

        public final String key = name().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * What the rule says of a skreecher coming out at the spot {@code s}, with the nearest player at {@code p} and the
     * loaded skreechers' x, y, z in {@code others} ({@code n} of them).
     *
     * @param sinceLast ticks since the last came out round that player ({@link Long#MAX_VALUE}: none yet)
     * @param gap       ticks that must pass between new ones round a player
     */
    public static Verdict judge(double sx, double sy, double sz, double px, double py, double pz, double[] others, int n,
                                int most, double spacing, long sinceLast, long gap) {
        if (most <= 0) return Verdict.TOO_MANY;
        if (sinceLast < gap) return Verdict.TOO_SOON;
        double reach2 = REACH * REACH, space2 = spacing * spacing;
        int near = 0;
        for (int i = 0; i < n; i++) {
            double x = others[3 * i], y = others[3 * i + 1], z = others[3 * i + 2];
            if (dist2(x, y, z, sx, sy, sz) < space2) return Verdict.TOO_CLOSE;
            if (dist2(x, y, z, px, py, pz) <= reach2 && ++near >= most) return Verdict.TOO_MANY;
        }
        return Verdict.COMES_OUT;
    }

    /** Ticks since {@code last}, as {@link #judge} takes them: none yet, or a time from another world, is long ago. */
    public static long since(long now, Long last) {
        return last == null || now < last ? Long.MAX_VALUE : now - last;
    }

    static double dist2(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = ax - bx, dy = ay - by, dz = az - bz;
        return dx * dx + dy * dy + dz * dz;
    }
}
