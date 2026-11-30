package com.explorationremix.client;

import java.util.ArrayList;
import java.util.List;

/**
 * The view's shake, summed from its sources (0.9.0), kept apart from Minecraft so a test can follow it, as
 * {@link SmokePuff} is. Each source has its own waveform, so a quake never feels like the lava's warning:
 * <ul>
 *     <li><b>The lava</b> ({@link #lava}): LavaWarnings' fine buzz of 2.6 to 10.9 a second, a fraction of a degree with
 *     bumps of up to about one, exactly as 0.8.0 drew it.</li>
 *     <li><b>A big quake</b> ({@link #big}): a hard jolt at its onset (a downward kick of the view, half as much roll),
 *     then a slow rolling sway of 0.6 to 1.3 a second with the roll as large as the rest (the ground rocking), a light
 *     buzz on top, and a thump of the field of view at the onset. About 2.5 degrees of roll at full strength.</li>
 *     <li><b>The nonstop quake of the lava's rise</b> ({@link #rise}, 0.25.4): a big quake's rolling sway that goes on, at
 *     {@link #RISE_ROLL} of its size between surges, swelling to {@link #SURGE_PEAK} at each surge every 5 to 10 seconds
 *     with a kick of the view (the first, as the quakes run together, a big quake's whole onset), fading out as the
 *     lava slows into the brim.</li>
 *     <li><b>The rising lava's own tremor</b> ({@link #throb}, 0.29.6): laid over the build-up's quakes and the nonstop
 *     quake, a fine shiver of 5 to 9 a second that swells and eases about once a second, never a jolt or a sway, so the
 *     lava's event feels unlike a quake ({@link LavaTremor}).</li>
 *     <li><b>A tremor or a climb answer</b> ({@link #tremor}): a short shiver of 10 to 12 a second, no sway, no jolt.</li>
 *     <li><b>An eruption's jolt</b> ({@link Jolts}): a kick when its boom arrives, timed in client ticks.</li>
 * </ul>
 * Angles are in degrees, added to the camera's; time is in ticks (the game time and the partial tick for quakes, the
 * lava's own clock for the lava). {@link CameraShake} adds the sum to the camera after the gates of {@link #gate}.
 */
final class Shake {
    /** The sum so far: yaw, pitch and roll in degrees, and the change of the field of view in degrees. */
    double yaw, pitch, roll, fov;

    /** A big quake's sway rises over this many ticks and falls over the last {@link #BIG_FALL}. */
    static final int BIG_RISE = 20, BIG_FALL = 50;
    /** A big quake's onset jolt keeps this share of itself each tick (a half-life of about 5 ticks). */
    static final double BIG_JOLT_DECAY = 0.88;
    /** How long the field of view's thump at a big quake's onset takes to die away, ticks. */
    static final int FOV_TICKS = 8;
    /** A tremor's shiver rises over this many ticks and dies away over its last {@link #TREMOR_DECAY}. */
    static final int TREMOR_RISE = 3, TREMOR_DECAY = 35;
    /** An eruption's jolt keeps this share of itself each tick. */
    static final double ERUPTION_JOLT_DECAY = 0.85;
    /** How strongly a tremor that toppled nothing near the player is felt when it is felt at all. */
    static final double FAINT = 0.35;
    /** Over how many rows above the Galleries' top a quake fades out. */
    static final int FADE_ROWS = 48;
    /**
     * The nonstop quake rolls at this share of a big quake's sway between its surges and swells to {@link #SURGE_PEAK} in
     * one (Taran's card: "rolling about half a big quake with surges every 5-10 s").
     */
    static final double RISE_ROLL = 0.5, SURGE_PEAK = 0.85;
    /** A surge swells over this many ticks, holds, and has sunk back by {@link #SURGE_LEN} ticks after it began. */
    static final int SURGE_RISE = 10, SURGE_LEN = 70, SURGE_FALL = 45;
    /** A surge's kick is this share of a big quake's onset jolt (the first surge's, the onset itself, is the whole of it). */
    static final double SURGE_KICK = 0.5;
    /** The nonstop quake fades out over its last this many ticks (a quarter of a short one): the lava slowing into the brim. */
    static final int RISE_FALL = 360;
    /** The lava tremor's shiver never sinks under this share of itself between throbs. */
    static final double THROB_FLOOR = 0.3;

    /** The client's {@code tremorEffects} choices, in the order of ERClientConfig.TremorEffects. */
    static final int ALL = 0, WHERE_BLOCKS_FALL = 1, NONE = 2;

    void clear() { yaw = pitch = roll = fov = 0; }

    // ================================================================================================ the sources

    /**
     * Adds the lava's shake of amplitude {@code a} degrees at {@code t} on the lava's own clock (LavaWarnings' client
     * ticks and the partial tick): a few incommensurate waves of 2 to 10 a second, a rumble's tremor rather than a sway.
     */
    void lava(double a, double t) {
        if (a == 0) return;
        float y = (float) (Math.sin(t * 0.83 + 1.3) * 0.5 + Math.sin(t * 1.91 + 0.4) * 0.35 + Math.sin(t * 3.07 + 2.2) * 0.15);
        float p = (float) (Math.sin(t * 0.97 + 2.9) * 0.5 + Math.sin(t * 2.23 + 1.7) * 0.35 + Math.sin(t * 3.41 + 0.9) * 0.15);
        float r = (float) (Math.sin(t * 1.13 + 0.6) * 0.6 + Math.sin(t * 2.71 + 2.4) * 0.4);
        yaw += (float) a * y;
        pitch += (float) a * p;
        roll += 0.6F * (float) a * r;
    }

    /**
     * Adds the rising lava's own tremor (0.29.6, {@link LavaTremor}) of amplitude {@code a} degrees at {@code t} on the
     * lava's clock, {@code phi} cycles into its pulse: a fine fast shiver of 5 to 9 a second, mostly up and down, a little
     * roll and less yaw, whose size swells and eases once a cycle between {@link #THROB_FLOOR} and the whole of it. No
     * jolt and no slow sway, so laid over a quake's roll it reads as something else: the lava throbbing under the rock.
     */
    void throb(double a, double t, double phi) {
        if (a == 0) return;
        double k = a * throbPulse(phi);
        pitch += k * (0.7 * Math.sin(2.05 * t + 0.3) + 0.3 * Math.sin(2.71 * t + 1.9));
        roll += 0.55 * k * (0.65 * Math.sin(1.87 * t + 2.2) + 0.35 * Math.sin(2.43 * t + 0.7));
        yaw += 0.25 * k * Math.sin(1.63 * t + 1.1);
    }

    /** The lava tremor's pulse {@code phi} cycles in: from {@link #THROB_FLOOR} at each trough, smoothly up to 1 at each crest. */
    static double throbPulse(double phi) {
        double s = Math.sin(Math.PI * phi);
        return THROB_FLOOR + (1 - THROB_FLOOR) * s * s;
    }

    /**
     * Adds a quake {@code t} ticks into it (of {@code duration} ticks, strength {@code s} from 0 to 1, its phases drawn
     * from {@code seed}), for a player whose height gives {@code h} ({@link #height}) and who feels it by {@code f}
     * ({@link #tremorShare}; 1 for a big quake). A quake held by command adds nothing: the client plays its moment
     * steadily, so a picture is not shaken.
     */
    void quake(boolean big, double t, int duration, double s, double h, double f, int seed, boolean held) {
        if (held) return;
        if (big) big(t, duration, s, h * f, seed);
        else tremor(t, duration, s, h, f, seed);
    }

    /** Adds a big quake {@code t} ticks into it, of {@code duration} ticks at strength {@code s}, at height factor {@code h}. */
    void big(double t, int duration, double s, double h, int seed) {
        if (t < 0 || t >= duration || h <= 0) return;
        // the onset: a downward kick of the view, half as much roll, gone in a second or so
        double jolt = (0.8 + 1.2 * s) * h * Math.pow(BIG_JOLT_DECAY, t);
        pitch += jolt;
        roll += 0.5 * jolt;
        // the sway: the ground rocking, slow and large, the roll as large as yaw and pitch together
        double env = bigEnvelope(t, duration);
        double a = (1.0 + 1.5 * s) * h * env;
        if (a > 0) {
            yaw += 0.5 * a * (0.7 * Math.sin(0.20 * t + phase(seed, 1)) + 0.3 * Math.sin(0.33 * t + phase(seed, 2)));
            roll += a * (0.65 * Math.sin(0.24 * t + phase(seed, 3)) + 0.35 * Math.sin(0.41 * t + phase(seed, 4)));
            pitch += 0.35 * a * Math.sin(0.29 * t + phase(seed, 5));
            // and a light buzz of grinding rock on it
            pitch += 0.12 * s * h * env * Math.sin(3.3 * t + phase(seed, 6));
        }
        if (t < FOV_TICKS) fov -= (1 + 2 * s) * h * (1 - t / FOV_TICKS);
    }

    /**
     * Adds the nonstop quake of the lava's rise {@code t} ticks into it, of {@code duration} ticks at strength {@code s},
     * at height factor {@code h}, its phases drawn from {@code seed} and its surges at {@code surges} ticks in
     * ({@code QuakeSchedule.surges}, as the server's topples come). A held one adds nothing (as {@link #quake}).
     */
    void rise(double t, int duration, double s, double h, int seed, int[] surges, boolean held) {
        if (held || t < 0 || t >= duration || h <= 0) return;
        double env = riseEnvelope(t, duration);
        int k = lastSurge(t, surges);
        double since = k < 0 ? Double.POSITIVE_INFINITY : t - surges[k];
        double level = RISE_ROLL + (SURGE_PEAK - RISE_ROLL) * surgeSwell(since);
        // the kick of each surge: the first, the onset, a big quake's whole jolt and thump of the field of view; they
        // fade with the quake's end, not with its sway's rise (the onset kicks at once, as a big quake's does)
        double share = (k == 0 ? 1 : SURGE_KICK) * riseFade(t, duration);
        double jolt = share * (0.8 + 1.2 * s) * h * Math.pow(BIG_JOLT_DECAY, since);
        pitch += jolt;
        roll += 0.5 * jolt;
        if (since < FOV_TICKS) fov -= share * (1 + 2 * s) * h * (1 - since / FOV_TICKS);
        // the sway, as a big quake's: the ground rocking, the roll as large as yaw and pitch together
        double a = (1.0 + 1.5 * s) * h * env * level;
        if (a > 0) {
            yaw += 0.5 * a * (0.7 * Math.sin(0.20 * t + phase(seed, 1)) + 0.3 * Math.sin(0.33 * t + phase(seed, 2)));
            roll += a * (0.65 * Math.sin(0.24 * t + phase(seed, 3)) + 0.35 * Math.sin(0.41 * t + phase(seed, 4)));
            pitch += 0.35 * a * Math.sin(0.29 * t + phase(seed, 5));
            pitch += 0.12 * s * h * env * level * Math.sin(3.3 * t + phase(seed, 6));
        }
    }

    /**
     * Adds a tremor or a climb answer {@code t} ticks into it, of {@code duration} ticks at strength {@code s}, at height
     * factor {@code h}, felt by {@code f} (1 in full, {@link #FAINT} faintly): a fine shiver of pitch and roll.
     */
    void tremor(double t, int duration, double s, double h, double f, int seed) {
        double a = (0.10 + 0.4 * s) * h * f * tremorEnvelope(t, duration);
        if (a <= 0) return;
        pitch += a * Math.sin(3.1 * t + phase(seed, 7));
        roll += 0.6 * a * Math.sin(3.9 * t + phase(seed, 8));
    }

    /** Adds an eruption's jolt of {@code degrees}, {@code since} ticks after its boom arrived: a kick, half as much roll. */
    void jolt(double degrees, double since) {
        if (since < 0) return;
        double j = degrees * Math.pow(ERUPTION_JOLT_DECAY, since);
        pitch += j;
        roll += 0.5 * j;
    }

    // ================================================================================================ envelopes

    /** A big quake's sway at {@code t} ticks in, 0 to 1: a smooth rise over 20 ticks, a hold, a smooth fall over the last 50. */
    static double bigEnvelope(double t, int duration) {
        if (t < 0 || t >= duration) return 0;
        return smooth(t / BIG_RISE) * smooth((duration - t) / BIG_FALL);
    }

    /**
     * The nonstop quake's sway at {@code t} ticks in, 0 to 1: up over 20 ticks as a big quake's, and fading over its last
     * {@link #RISE_FALL} ticks (a quarter of one shorter than four times that).
     */
    static double riseEnvelope(double t, int duration) {
        if (t < 0 || t >= duration) return 0;
        return smooth(t / BIG_RISE) * riseFade(t, duration);
    }

    /** The nonstop quake's fade at {@code t} ticks in: 1, falling smoothly to 0 over its last {@link #RISE_FALL} ticks. */
    static double riseFade(double t, int duration) {
        if (t < 0 || t >= duration) return 0;
        double fall = Math.max(1, Math.min(RISE_FALL, duration / 4.0));
        return smooth((duration - t) / fall);
    }

    /** How far a surge has swollen {@code since} ticks after it began, 0 to 1 (0 once it has sunk back, and before it). */
    static double surgeSwell(double since) {
        if (!(since >= 0) || since >= SURGE_LEN) return 0;
        return smooth(since / SURGE_RISE) * smooth((SURGE_LEN - since) / SURGE_FALL);
    }

    /** The last of {@code surges} (ticks in, rising) that has begun by {@code t}, or -1. */
    static int lastSurge(double t, int[] surges) {
        int k = -1;
        for (int i = 0; i < surges.length && surges[i] <= t; i++) k = i;
        return k;
    }

    /**
     * The surge whose grinding starts now, {@code t} ticks into the nonstop quake with the surges up to {@code heard}
     * already heard, or -1 for none. A client's game time can run a tick or two behind the server's that started the
     * quake, so {@code t} can be under 0 for a moment: no surge has begun then, and none is heard.
     */
    static int surgeToHear(double t, int[] surges, int heard) {
        int k = lastSurge(t, surges);
        return k >= 0 && k > heard ? k : -1;
    }

    /**
     * The surges counted as heard when the nonstop quake is first seen {@code t} ticks in: all before the one it is in,
     * so the one it is in is heard (from its start, or late); -1 (none) when it has not begun on this client's clock.
     */
    static int heardBefore(double t, int[] surges) {
        return Math.max(-1, lastSurge(t, surges) - 1);
    }

    /** The nonstop quake's strength in the air at {@code t} ticks in, 0 to 1 (its dust follows it). */
    static double riseLevel(double t, int duration, int[] surges) {
        int k = lastSurge(t, surges);
        double swell = k < 0 ? 0 : surgeSwell(t - surges[k]);
        return riseEnvelope(t, duration) * (RISE_ROLL + (SURGE_PEAK - RISE_ROLL) * swell);
    }

    /** A tremor's shiver at {@code t} ticks in, 0 to 1: up in 3 ticks, dying away over its last 35. */
    static double tremorEnvelope(double t, int duration) {
        if (t < 0 || t >= duration) return 0;
        return Math.min(1, t / TREMOR_RISE) * Math.min(1, (duration - t) / TREMOR_DECAY);
    }

    private static double smooth(double x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        return x * x * (3 - 2 * x);
    }

    // ================================================================================================ who feels what

    /**
     * How much of a quake a player at {@code y} feels from their height: in full inside the Galleries' rows from the
     * last Sync ({@code bottom <= y < top + 2}, as the lava's warning has it), fading to nothing over the
     * {@link #FADE_ROWS} rows above (the Wasteland's lowest caves feel it faintly), nothing under the floor.
     */
    static double height(double y, int bottom, int top) {
        if (y < bottom) return 0;
        double over = y - (top + 2);
        if (over < 0) return 1;
        return Math.max(0, 1 - over / FADE_ROWS);
    }

    /**
     * How a tremor or climb answer is felt by the client's {@code tremorEffects} ({@code mode}, {@link #ALL},
     * {@link #WHERE_BLOCKS_FALL} or {@link #NONE}): 1 in full, {@link #FAINT} faintly, 0 not at all. With the default,
     * one that toppled something within 32 blocks of the player ({@code felt}) is felt in full, and of the rest one in
     * three (by its seed, so every frame of one agrees) faintly.
     */
    static double tremorShare(int mode, boolean felt, int seed) {
        return switch (mode) {
            case ALL -> 1;
            case NONE -> 0;
            default -> felt ? 1 : seed % 3 == 0 ? FAINT : 0;
        };
    }

    /**
     * The share of the sum the camera gets: nothing with {@code screenShake} off or while the lava clock or a quake is
     * held (pictures stay still), else the client's {@code shakeStrength} times the game's Distortion Effects, each 0 to 1.
     */
    static double gate(boolean screenShake, double strength, double distortion, boolean frozen) {
        if (!screenShake || frozen) return 0;
        return clamp01(strength) * clamp01(distortion);
    }

    private static double clamp01(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    /** An eruption's boom (and its jolt) arrives this many ticks after the burst at {@code d} blocks: sound goes about 40 blocks a second. */
    static int boomDelay(double d) { return (int) Math.round(d / 2); }

    /** The jolt of an eruption's boom of strength {@code s} at {@code d} blocks, degrees: strong near, nothing past 128 blocks. */
    static double eruptionJolt(double s, double d) { return 1.2 * s * Math.max(0, 1 - d / 128); }

    /** The phase {@code k} of a quake drawn from its seed, 0 to 2 pi. */
    static double phase(int seed, int k) {
        long z = seed * 0x9E3779B97F4A7C15L + k * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (z >>> 11) * 0x1.0p-53 * 2 * Math.PI;
    }

    // ================================================================================================ eruption jolts

    /**
     * The eruptions' jolts waiting to arrive or dying away, timed in client ticks (a far boom arrives later; a slow
     * client stays in step with its own boom). One client thread only.
     */
    static final class Jolts {
        /** Each jolt's arrival tick and degrees. */
        private final List<double[]> list = new ArrayList<>();

        /** A jolt of {@code degrees} arriving {@code delay} ticks after client tick {@code now}. */
        void add(long now, int delay, double degrees) {
            if (degrees <= 0) return;
            list.add(new double[]{now + Math.max(0, delay), degrees});
        }

        /** Adds every jolt that has arrived by {@code t} (client ticks and the partial tick) to {@code out}. */
        void sample(Shake out, double t) {
            for (double[] j : list) out.jolt(j[1], t - j[0]);
        }

        /** Forgets the jolts that have died away by client tick {@code now}. */
        void prune(long now) {
            list.removeIf(j -> now > j[0] && j[1] * Math.pow(ERUPTION_JOLT_DECAY, now - j[0]) < 1e-3);
        }

        int size() { return list.size(); }

        void clear() { list.clear(); }
    }
}
