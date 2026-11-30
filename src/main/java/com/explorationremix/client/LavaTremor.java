package com.explorationremix.client;

import com.explorationremix.world.lava.LavaCycle;
import com.explorationremix.world.quake.QuakeSchedule;

/**
 * The rising lava's own tremor (0.29.6), laid over the quakes so the lava's event never feels like a quake (Taran: "add
 * rising lava's tremors on top of the earthquakes to distinguish the feel of the two events"). A quake jolts and rolls
 * slowly; the lava throbs: a fine fast shiver of the view that swells and eases about once a second and never jolts
 * ({@link Shake#throb}), under a deep hum through the rock that climbs in pitch as the rise nears, and, between the
 * build-up's quakes, the lava's own deep rumbles (Taran's cards, the recommended picks: build-up and rise, a throbbing
 * shiver, hum and rumbles, clear but under the quakes).
 *
 * <p>It runs on the lava's clock alone, so every client feels the same tremor at the same moment of the cycle: faint
 * from the build-up's first quake and growing toward the rise ({@link #level}), strongest while the lava climbs and
 * easing as it slows into the brim, fading out over the first 15 seconds at full. Its pulse quickens toward the rise
 * ({@link #rate}) and its hum climbs ({@link #pitch}): the layer's clock, heard and felt. Pure (no game types), so it is
 * tested offline; {@link LavaWarnings} plays it.
 */
final class LavaTremor {
    private LavaTremor() {}

    /** The shiver's size at full strength, in degrees (its pitch at a throb's crest; the roll a little over half of it). */
    static final double PEAK = 0.4;
    /** The build-up's tremor grows from this share at its start to {@link #TO} at its end, as u to the power {@link #RAMP}. */
    static final double FROM = 0.12, TO = 0.6, RAMP = 1.6;
    /** At full the tremor fades from {@link #TO} to nothing over this many ticks, as the rise's surge does. */
    static final int FULL_FADE = 300;
    /** The pulse: this many throbs a second at the build-up's start, quickening to the rise's, a little faster again at the lava's full pace. */
    static final double RATE_FROM = 0.75, RATE_RISE = 1.1, RATE_PACE = 0.15, RATE_FULL = 0.8;
    /** The hum's pitch: from this at the build-up's start, climbing to the rise's, a little higher at full pace, sinking at full. */
    static final double PITCH_FROM = 0.8, PITCH_RISE = 1.05, PITCH_PACE = 0.08, PITCH_FULL = 0.9;
    /** The hum's loudest (at the tremor's full strength, right over the lava). */
    static final double HUM_MAX = 0.7;
    /** Each of the lava's rumbles swells the tremor by this share for its few seconds: over {@link #SWELL_RISE} ticks, holding, gone by {@link #SWELL_LEN}. */
    static final double SWELL = 0.3;
    static final int SWELL_RISE = 20, SWELL_LEN = 110, SWELL_FALL = 40;
    /** The lava's rumbles in the build-up: this many ticks apart at its start, closing to {@link #RUMBLE_LAST} at its end, a quarter more or less. */
    static final int RUMBLE_FIRST = 500, RUMBLE_LAST = 220;
    /** A rumble keeps clear of a quake: none while one shakes or this many ticks after it. */
    static final int RUMBLE_CLEAR = 40;
    /**
     * Nor does one start this many ticks or less before the build-up's next quake: a rumble rolls for about 6.5 seconds,
     * and a quake coming in under it would bury it (the rig heard two of six start 2 seconds before one).
     */
    static final int RUMBLE_AHEAD = 150;

    /**
     * The tremor's strength, 0 to 1, at {@code into} ticks into {@code phase} ({@code u} of the way through it): the build-up
     * growing from {@link #FROM} to {@link #TO}; the rise climbing from {@link #TO} to 1 as the lava gathers speed and back
     * as it slows ({@link LavaCycle#pace}); the full phase fading from {@link #TO} over {@link #FULL_FADE} ticks; nothing
     * in the calm and the fall (the fall keeps its own shake).
     */
    static double level(LavaCycle.Phase phase, double u, int into) {
        return switch (phase) {
            case WARNING -> FROM + (TO - FROM) * Math.pow(clamp01(u), RAMP);
            case RISE -> TO + (1 - TO) * LavaCycle.pace(u);
            case FULL -> TO * fullFade(into);
            default -> 0;
        };
    }

    /** The throbs a second at that moment: quickening through the build-up, a little faster as the lava rises at full pace, easing at full. */
    static double rate(LavaCycle.Phase phase, double u, int into) {
        return switch (phase) {
            case WARNING -> RATE_FROM + (RATE_RISE - RATE_FROM) * clamp01(u);
            case RISE -> RATE_RISE + RATE_PACE * LavaCycle.pace(u);
            case FULL -> RATE_FULL + (RATE_RISE - RATE_FULL) * fullFade(into);
            default -> RATE_FROM;
        };
    }

    /** The hum's pitch at that moment: climbing through the build-up (the countdown to the rise), a touch higher at full pace, sinking at full. */
    static double pitch(LavaCycle.Phase phase, double u, int into) {
        return switch (phase) {
            case WARNING -> PITCH_FROM + (PITCH_RISE - PITCH_FROM) * clamp01(u);
            case RISE -> PITCH_RISE + PITCH_PACE * LavaCycle.pace(u);
            case FULL -> PITCH_FULL + (PITCH_RISE - PITCH_FULL) * fullFade(into);
            default -> PITCH_FROM;
        };
    }

    /** The hum's volume for a tremor of {@code level} (0 to 1): faint at the build-up's start, {@link #HUM_MAX} at full strength. */
    static double humVolume(double level) { return level <= 0 ? 0 : HUM_MAX * Math.pow(Math.min(1, level), 0.7); }

    /** How far through the full phase's fade, as the share left: 1 at its start, 0 from {@link #FULL_FADE} ticks on. */
    static double fullFade(int into) { return Math.max(0, 1 - into / (double) FULL_FADE); }

    /** A rumble's swell of the tremor {@code age} ticks after it began, 0 to 1 (0 before it and once it has passed). */
    static double swell(double age) {
        if (!(age >= 0) || age >= SWELL_LEN) return 0;
        return smooth(age / SWELL_RISE) * smooth((SWELL_LEN - age) / SWELL_FALL);
    }

    /** Ticks to the next of the lava's rumbles {@code u} of the way through the build-up, by a draw {@code r} from 0 to 1. */
    static int rumbleGap(double u, double r) {
        double gap = RUMBLE_FIRST + (RUMBLE_LAST - RUMBLE_FIRST) * clamp01(u);
        return (int) Math.round(gap * (0.75 + 0.5 * clamp01(r)));
    }

    /**
     * Ticks from {@code into} ticks into a build-up of {@code w} ticks to the start of its next quake, the nonstop one
     * included, when the server's quakes run ({@link QuakeSchedule#runUpStart}: the same clock as the server's), or
     * {@link Integer#MAX_VALUE} when none is left.
     */
    static int toNextQuake(int into, int w) {
        int stop = QuakeSchedule.nonstopFrom(w);
        for (int k = 0; k <= stop; k++) {
            int at = QuakeSchedule.runUpStart(k, w);
            if (at > into) return at - into;
        }
        return Integer.MAX_VALUE;
    }

    private static double smooth(double x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        return x * x * (3 - 2 * x);
    }

    private static double clamp01(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
}
