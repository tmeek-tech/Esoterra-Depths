package com.explorationremix.world.quake;

import com.explorationremix.world.lava.LavaCycle;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * When the Basalt Galleries' quakes come (0.9.0, spec 4.1): big quakes every few minutes and light tremors between
 * them, server-wide (a quake is the layer's, not a player's), drawn again at every server start and never saved. Pure
 * (no game types, seeded), so it is tested offline; {@link Quakes} asks it every overworld tick. The ground answering
 * a climb is scheduled by the placements that call for it, not here.
 *
 * <ul>
 *     <li>A big quake is due when its time comes; it lasts {@code seconds} a quarter more or less, at a strength of 0.5
 *     to 1, and the next one is drawn from its end ({@code minMinutes} to {@code maxMinutes}).</li>
 *     <li>A tremor (only with {@code tremors} on) is due every {@code tremorMinSeconds} to {@code tremorMaxSeconds},
 *     lasts 30 to 50 ticks at a strength of 0.15 to 0.35, and never comes within {@link #AROUND_BIG} ticks of a big
 *     quake: one due then is put off to that long after the big quake's end.</li>
 *     <li>A quake due with no player there to take part ({@code actors}) is skipped and the next one drawn. Nothing starts
 *     while the lava clock or a quake is held; the clock moves on, and a quake that fell due starts at the release.</li>
 * </ul>
 * In each pair of bounds the larger counts as at least the smaller.
 *
 * <p><b>The lava's own quakes</b> (0.25.4, Taran: "Earthquakes should happen closer together when the lava is about to
 * rise and continuously while the lava is rising"). With the lava cycle on, its warning is a build-up of big quakes on
 * the lava's clock ({@link #runUpStart}): the first as the build-up begins, the next a minute on (a third of the
 * build-up), each gap two thirds of the last, so they would run together just as the lava starts to rise. Each lasts at
 * most {@link #RUN_UP_FILL} of the gap to the next, and they grow from half strength to full; where the next would be
 * shorter than {@link #RUN_UP_MIN} ticks ({@link #nonstopFrom}: 10.5 seconds before a 3-minute build-up ends) the
 * ground starts to shake nonstop, in one {@link #RISE} quake that goes on until the lava has risen, rolling at about
 * half a big quake with a surge every 5 to 10 seconds ({@link #surges}, Taran's cards). One that ended early, or a rise
 * begun with nobody there, starts again when someone comes. The calm's own quakes keep out of the lava's window
 * ({@link #clearOf}): no big quake comes in the minute before the build-up (Taran's card) and none from it until the next
 * calm, then the first comes 200 to 600 ticks in; no tremor comes from 400 ticks before the build-up until the next calm.
 * Until 0.25.4 the lava's warning was the layer's only clock, kept quiet: big quakes were put off past it and tremors
 * ran silent.
 */
public final class QuakeSchedule {
    /** The kinds of quake (the same numbers as {@code LavaNet.Quake}'s). */
    public static final int TREMOR = 0, BIG = 1, CLIMB = 2, RISE = 4;
    /** No tremor comes this many ticks before a big quake, during one or this many ticks after it. */
    public static final int AROUND_BIG = 400;
    /** A big quake put off by the lava's window comes this many ticks after the next calm begins, and up to {@link #QUIET_SPREAD} more. */
    public static final int QUIET_AFTER = 200, QUIET_SPREAD = 400;
    /** No big quake of the calm's own ends within this many ticks of the build-up (Taran's card: a minute). */
    public static final int CLEAR_BEFORE = 1200;
    /** Each gap of the build-up's quakes is this share of the one before (Taran's card: two thirds). */
    public static final double RUN_UP_RATIO = 2.0 / 3.0;
    /** A build-up quake shakes for at most this share of the gap to the next, so a still moment parts them. */
    public static final double RUN_UP_FILL = 0.7;
    /** A build-up quake that would last less than this many ticks is where the nonstop shaking starts instead. */
    public static final int RUN_UP_MIN = 60;
    /** The build-up's quakes grow from this strength at its start toward full at its end, give or take {@link #RUN_UP_JITTER}. */
    public static final float RUN_UP_FROM = 0.55F, RUN_UP_JITTER = 0.05F;
    /** A build-up quake that started more than this many ticks ago (a server start, a player coming late) is skipped. */
    public static final int LATE = 40;
    /** The nonstop quake's strength: its surges reach this, and between them it rolls at about half of it. */
    public static final float RISE_STRENGTH = 1.0F;
    /** The nonstop quake is not started with fewer ticks left of the rise than this. */
    public static final int RISE_MIN = 60;
    /** The nonstop quake's surges come this many ticks apart, drawn from its seed (Taran's card: 5 to 10 seconds). */
    public static final int SURGE_MIN = 100, SURGE_MAX = 200;

    /** The config's numbers, read each tick (the config is read while the server runs). */
    public record Settings(boolean tremors, double tremorMinSeconds, double tremorMaxSeconds, double minMinutes, double maxMinutes, double seconds) {}

    /** A quake that starts now: its kind, length in ticks, strength (0 to 1), the seed its client effects are drawn from, and whether it is silent. */
    public record Start(int kind, int duration, float strength, int seed, boolean silent) {}

    /**
     * Where the lava cycle stands, for the schedule: its phase, ticks into it and left of it, the build-up's (the warning)
     * and the rise's lengths, and ticks until the next calm begins.
     */
    public record Lava(LavaCycle.Phase phase, int into, int left, int buildUp, int rise, int toCalm) {
        /** The cycle {@code c} at {@code s}. */
        public static Lava of(LavaCycle c, LavaCycle.State s) {
            return new Lava(s.phase(), s.into(), s.left(), c.length(LavaCycle.Phase.WARNING), c.length(LavaCycle.Phase.RISE), c.length() - s.tick());
        }

        /** Ticks until the build-up begins: from the calm, its time left; 0 inside the lava's window. */
        int toBuildUp() { return phase == LavaCycle.Phase.CALM ? left : 0; }
    }

    private final Random random;
    private boolean begun;
    private long nextTremor, nextBig;
    /** The next big quake's length and strength, drawn with its time, so a tremor can keep clear of its end. */
    private int bigDuration;
    private float bigStrength;
    /** The tick the last big quake ends at (MIN_VALUE before any). */
    private long lastBigEnd = Long.MIN_VALUE / 2;
    /** The game time the build-up being played began at (MIN_VALUE before one), and the next of its quakes to start. */
    private long runUpFrom = Long.MIN_VALUE;
    private int runUpNext;

    public QuakeSchedule(long seed) { this.random = new Random(seed); }

    /** True once the first quakes have been drawn. */
    public boolean begun() { return begun; }
    /** The tick the next tremor is due at (it may be put off when it comes). */
    public long nextTremor() { return nextTremor; }
    /** The tick the next big quake is due at. */
    public long nextBig() { return nextBig; }

    /**
     * What starts at tick {@code now}, or null. {@code lava} is where the lava cycle stands (null with it off),
     * {@code held} whether the lava clock or a quake is held, {@code actors} whether any player is there to take part,
     * {@code running} whether a big quake, a tremor or the nonstop quake runs now (a climb answer does not count).
     */
    @Nullable
    public Start tick(long now, Settings s, @Nullable Lava lava, boolean held, boolean actors, boolean running) {
        if (!begun) {
            begun = true;
            nextTremor = now + tremorGap(s);
            drawBig(now, s);
        }
        if (held) return null;
        if (lava != null) {
            Start own = lavaQuake(now, s, lava, actors, running);
            if (own != null) return own;
        }
        if (now >= nextBig) {
            int put = lava == null ? 0 : clearOf(lava, bigDuration + CLEAR_BEFORE);
            if (put > 0) {
                nextBig = now + put + QUIET_AFTER + random.nextInt(QUIET_SPREAD + 1);
            } else if (!actors) {
                drawBig(now, s);
            } else {
                Start big = new Start(BIG, bigDuration, bigStrength, random.nextInt(), false);
                bigStarted(now, bigDuration, s);
                return big;
            }
        }
        if (s.tremors() && now >= nextTremor) {
            if (now < lastBigEnd + AROUND_BIG) {
                nextTremor = lastBigEnd + AROUND_BIG;
                return null;
            }
            if (nextBig - now <= AROUND_BIG) {
                nextTremor = nextBig + bigDuration + AROUND_BIG;
                return null;
            }
            int put = lava == null ? 0 : clearOf(lava, AROUND_BIG);
            if (put > 0) {
                nextTremor = now + put + AROUND_BIG;
                return null;
            }
            nextTremor = now + tremorGap(s);
            if (!actors) return null;
            int duration = 30 + random.nextInt(21);
            float strength = 0.15F + random.nextFloat() * 0.2F;
            return new Start(TREMOR, duration, strength, random.nextInt(), false);
        }
        return null;
    }

    /**
     * How long a quake of the calm's own due now waits for the lava's window to pass: 0 when it may come (in the calm,
     * more than {@code before} ticks before the build-up), else the ticks until the next calm begins.
     */
    public static int clearOf(Lava lava, int before) {
        if (lava.phase() == LavaCycle.Phase.CALM && lava.toBuildUp() > before) return 0;
        return Math.max(1, lava.toCalm());
    }

    /** The build-up's next quake or the nonstop quake, if one starts now. */
    @Nullable
    private Start lavaQuake(long now, Settings s, Lava lava, boolean actors, boolean running) {
        if (lava.phase() == LavaCycle.Phase.WARNING) {
            int w = lava.buildUp(), into = lava.into();
            long from = now - into;
            int stop = nonstopFrom(w);
            if (from != runUpFrom) {
                // a new build-up (or the clock moved): its quakes from now on, those long past skipped
                runUpFrom = from;
                runUpNext = 0;
                while (runUpNext < stop && runUpStart(runUpNext, w) < into - LATE) runUpNext++;
            }
            if (into >= runUpStart(stop, w)) return nonstop(now, lava.left() + lava.rise(), actors, running);
            while (runUpNext < stop && runUpStart(runUpNext, w) <= into) {
                int k = runUpNext++;
                if (!actors) continue;
                int duration = Math.min(drawBigDuration(s), runUpLength(k, w));
                float u = runUpStart(k, w) / (float) Math.max(1, w);
                float strength = RUN_UP_FROM + (1 - RUN_UP_FROM) * u + (random.nextFloat() * 2 - 1) * RUN_UP_JITTER;
                strength = Math.max(0.5F, Math.min(1F, strength));
                lastBigEnd = Math.max(lastBigEnd, now + duration);
                return new Start(BIG, duration, strength, random.nextInt(), false);
            }
            return null;
        }
        if (lava.phase() == LavaCycle.Phase.RISE) return nonstop(now, lava.left(), actors, running);
        return null;
    }

    /** The nonstop quake from {@code now}, lasting {@code left} ticks, unless it (or another) runs, nobody is there or too little is left. */
    @Nullable
    private Start nonstop(long now, int left, boolean actors, boolean running) {
        if (running || !actors || left < RISE_MIN) return null;
        lastBigEnd = Math.max(lastBigEnd, now + left);
        return new Start(RISE, left, RISE_STRENGTH, random.nextInt(), false);
    }

    // ================================================================================================ the build-up

    /**
     * The tick into a build-up of {@code w} ticks that its quake {@code k} (0 first) starts at: {@code w (1 - r^k)} with
     * {@link #RUN_UP_RATIO} r, so the first comes at its start, the gaps are a third of it, two thirds of that and so on,
     * and they would close up at its end.
     */
    public static int runUpStart(int k, int w) {
        if (k <= 0 || w <= 0) return 0;
        return (int) Math.round(w * (1 - Math.pow(RUN_UP_RATIO, k)));
    }

    /** The longest the build-up's quake {@code k} may last: {@link #RUN_UP_FILL} of the gap to the next. */
    public static int runUpLength(int k, int w) {
        return (int) Math.floor(RUN_UP_FILL * (runUpStart(k + 1, w) - runUpStart(k, w)));
    }

    /**
     * Which of a build-up of {@code w} ticks' quakes is the first that would last less than {@link #RUN_UP_MIN} ticks:
     * the ground shakes nonstop from its start on. 7 for a 3-minute build-up (the quakes at 0, 60, 100, 127, 144, 156 and
     * 164 seconds, then nonstop from 169.5); 0 for one too short for any quake of its own.
     */
    public static int nonstopFrom(int w) {
        int k = 0;
        while (k < 64 && runUpLength(k, w) >= RUN_UP_MIN) k++;
        return k;
    }

    // ================================================================================================ the nonstop quake

    /**
     * The ticks into a nonstop quake of seed {@code seed} and {@code duration} ticks that its surges come at: the first
     * at its start, each next {@link #SURGE_MIN} to {@link #SURGE_MAX} ticks on (drawn from the seed, so the server's
     * topples and the client's shake agree), every one before its end.
     */
    public static int[] surges(int seed, int duration) {
        int n = 0;
        int[] out = new int[Math.max(1, duration / SURGE_MIN + 1)];
        for (long t = 0; t < duration && n < out.length; n++) {
            out[n] = (int) t;
            t += SURGE_MIN + Math.floorMod(mix(seed, n + 1), SURGE_MAX - SURGE_MIN + 1);
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /** A well-mixed number from a seed and a count. */
    private static int mix(int seed, int k) {
        long z = seed * 0x9E3779B97F4A7C15L + k * 0xD1B54A32D192ED03L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return (int) (z ^ (z >>> 31));
    }

    // ================================================================================================ the calm's quakes

    /**
     * A big quake started at {@code start} and lasts {@code duration} ticks (by the schedule, or by a command): the next
     * one is drawn from its end, and the next tremor keeps {@link #AROUND_BIG} ticks clear of it. Called again with the
     * moved start when a big quake held by command is released, as it then ends later than it was drawn to.
     */
    public void bigStarted(long start, int duration, Settings s) {
        if (!begun) {
            begun = true;
            nextTremor = start + tremorGap(s);
        }
        lastBigEnd = start + duration;
        drawBig(lastBigEnd, s);
        if (nextTremor < lastBigEnd + AROUND_BIG) nextTremor = lastBigEnd + AROUND_BIG;
    }

    /** The length and strength a big quake would have now, drawn as the schedule draws them (for a command that gives none). */
    public int drawBigDuration(Settings s) { return (int) Math.round(Math.max(1, s.seconds() * 20 * (0.75 + random.nextDouble() * 0.5))); }
    public float drawBigStrength() { return 0.5F + random.nextFloat() * 0.5F; }
    /** A seed for a quake a command starts. */
    public int drawSeed() { return random.nextInt(); }
    /** A number from 0 (inclusive) to 1, from the schedule's own draws (for a command's defaults). */
    public float drawFloat() { return random.nextFloat(); }

    private void drawBig(long from, Settings s) {
        double lo = s.minMinutes(), hi = Math.max(lo, s.maxMinutes());
        nextBig = from + Math.round((lo + random.nextDouble() * (hi - lo)) * 1200);
        bigDuration = drawBigDuration(s);
        bigStrength = drawBigStrength();
    }

    private long tremorGap(Settings s) {
        double lo = s.tremorMinSeconds(), hi = Math.max(lo, s.tremorMaxSeconds());
        return Math.round((lo + random.nextDouble() * (hi - lo)) * 20);
    }
}
