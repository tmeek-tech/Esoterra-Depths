package com.explorationremix.client;

import java.util.Arrays;

/**
 * How loud each of the surface's sounds is ({@link LandSounds}), from what lies round the player, the hour, the weather and
 * the wind: the pure part, so it can be tested without a world.
 * <p>
 * Nothing here goes by the name of a biome alone. The leaves are as loud as there are leaves near, the sea as near as it
 * is, so walking from one land into the next each sound comes up as the other goes down, and a clearing, a
 * village or a wood someone planted sounds like what it is.
 */
final class LandMix {
    private LandMix() {}

    /** The beds, loops played round the listener. {@code low}: deep sounds, which still come through a wall a little. */
    enum Bed {
        /** Air over open land and the grass in it. */
        BREEZE(false, Kind.WIND),
        /** Wind in broad leaves. */
        LEAVES(false, Kind.WIND),
        /** Wind in needles. */
        PINES(false, Kind.WIND),
        /** Wind over high, bare ground. */
        HEIGHTS(true, Kind.WIND),
        /** The still, warm air of the deserts and the red rock. */
        DRY(true, Kind.WIND),
        /** A far chorus on warm nights. */
        CRICKETS(false, Kind.CREATURES),
        /** The jungle's insects. */
        JUNGLE(false, Kind.CREATURES),
        /** Frogs over the swamps at night. */
        FROGS(false, Kind.CREATURES),
        /** The sea at its shores. */
        SURF(true, Kind.WATER);

        final boolean low;
        final Kind kind;

        Bed(boolean low, Kind kind) {
            this.low = low;
            this.kind = kind;
        }
    }

    /** What a bed belongs to in the settings, which give each kind a volume of its own. */
    enum Kind { WIND, CREATURES, WATER }

    /** The most beds at once: each takes one of the game's eight streamed sounds, which music and the caves use too. */
    static final int MOST = 4;

    /** What lies round the player: each a share, 0 to 1, of what they could hear or see if there were nothing else. */
    static final class Around {
        /** Trees near, by their leaves. */
        float leaves, needles;
        /** Ground near that grass or plants stand on, that snow lies on, and that is water. */
        float grass, snow, water;
        /** The sea, and still water of any kind, a little farther round. */
        float sea, wet;
        /** Lands a little farther round: warm enough for crickets, frogs' wetlands, jungle, desert. */
        float crickets, frogs, jungle, dry;
        /** Woods whose old trees creak, and swamps where something calls at night. */
        float oldWoods, deepSwamp;
        /** How far the land falls away round the player: 1 on a summit, 0 on level ground, -1 at the bottom of a valley. */
        float exposed;
        /** The player's height over the sea, in blocks. */
        float height;

        void clear() {
            leaves = needles = grass = snow = water = sea = wet = crickets = frogs = jungle = dry = oldWoods = deepSwamp = exposed = height = 0;
        }

        float trees() { return Math.min(1, leaves + needles); }
    }

    /** The air: how much of the sky is open round the player's head, the light there, the hour, the weather and the wind. */
    static final class Air {
        /** 1 out of doors, 0 behind walls; and the sky's light at the eyes, 0 to 1, which a cellar or a cave has none of. */
        float outside = 1, skyLight = 1;
        /** 1 at night, 0 by day. */
        float night;
        float rain, thunder;
        /** The gust blowing now, 0 to 1 ({@link #gust}). */
        float gust = 0.4F;
        boolean underWater;
    }

    /**
     * How loud each bed is meant to be now, 0 to about 1 (sounds.json says how loud 1 is), into {@code out}, by
     * {@link Bed#ordinal}: never more than {@link #MOST} of them over nothing.
     */
    static void mix(Around a, Air air, float[] out) {
        Arrays.fill(out, 0);
        if (air.underWater) return;
        float wind = wind(air);
        float high = high(a);
        float trees = a.trees(), open = 1 - 0.85F * Math.min(1, 1.25F * trees);
        float still = 1 - 0.35F * a.snow;     // snow on the ground and the boughs takes the edge off everything
        put(out, Bed.BREEZE, open * (0.5F + 0.5F * a.grass) * (1 - a.dry) * (1 - 0.7F * high) * still * wind);
        put(out, Bed.DRY, open * a.dry * (1 - 0.6F * high) * wind);
        put(out, Bed.LEAVES, thick(a.leaves) * still * (float) Math.pow(wind, 1.35));
        put(out, Bed.PINES, thick(a.needles) * (1 - 0.15F * a.snow) * (float) Math.pow(wind, 1.15));
        put(out, Bed.HEIGHTS, high * wind);
        // the night's voices: none in the rain but the frogs, which like it, and softer as the wind gets up
        float dry = (1 - air.rain) * (1 - air.rain), hush = 1 - 0.3F * air.gust;
        put(out, Bed.JUNGLE, share(a.jungle) * (0.32F + 0.68F * air.night) * (1 - 0.6F * air.rain) * hush);
        // the swamps' nights belong to the frogs and the jungles' to their own insects, with the crickets behind them
        put(out, Bed.CRICKETS, share(a.crickets) * (1 - 0.8F * share(a.jungle)) * (1 - 0.5F * share(a.frogs)) * air.night * dry * hush);
        put(out, Bed.FROGS, share(a.frogs) * Math.max(air.night, 0.45F * air.rain) * (0.7F + 0.3F * Math.min(1, 6 * a.wet)) * hush);
        put(out, Bed.SURF, shore(a.sea) * (0.75F + 0.25F * wind + 0.25F * air.thunder));
        for (Bed b : Bed.values()) out[b.ordinal()] *= through(b, air);
        keep(out, MOST);
    }

    private static void put(float[] out, Bed bed, float v) { out[bed.ordinal()] = v; }

    /** How hard the wind blows: from a stir of air to a gust, more in the rain and a storm. */
    static float wind(Air air) {
        return (0.3F + 0.7F * air.gust) * (1 + 0.3F * air.rain + 0.3F * air.thunder);
    }

    /**
     * How much of the high winds the player stands in, 0 to 1: on the way up a mountain, more on a ridge than in a hollow at
     * the same height; and on a cliff's or a hill's bare edge anywhere.
     */
    static float high(Around a) {
        float up = smooth((a.height - 50) / 95), edge = smooth((a.exposed + 0.15F) / 0.75F);
        float bare = 1 - 0.7F * a.trees();
        return Math.min(1, bare * (up * (0.4F + 0.6F * edge) + 0.45F * edge * edge * smooth((a.height - 12) / 30)));
    }

    /** What is heard of a wood for the share of it round the player: a few trees already rustle, and a thicket is not twice a grove. */
    static float thick(float share) {
        return share <= 0.01F ? 0 : (float) Math.pow(Math.min(1, share * 1.1F), 0.65);
    }

    /** What is heard of a land's voices for the share of it round about: they carry, so the edge of a swamp has most of them. */
    static float share(float share) { return smooth(share / 0.6F); }

    /** How warm a land's nights are for crickets, 0 to 1, from its climate: none in the firs and the moors, all in the green lands. */
    static float warmth(float temperature) { return smooth((temperature - 0.32F) / 0.24F); }

    /** The sea's surf for the share of sea round about: fullest at the waterline, thinner inland, and only a wash far out. */
    static float shore(float sea) {
        return smooth(sea / 0.3F) * (1 - 0.65F * smooth((sea - 0.62F) / 0.33F));
    }

    /**
     * What comes through to the player of a sound outdoors: all of it in the open, next to none behind walls or
     * underground, but that a deep one is still felt indoors wherever some daylight gets in.
     */
    static float through(Bed bed, Air air) {
        float out = Math.max(0, Math.min(1, air.outside));
        return bed.low ? out + (1 - out) * 0.16F * smooth(air.skyLight / 0.4F) : out * (float) Math.sqrt(out);
    }

    /** Leaves the {@code most} loudest and silences the rest. */
    static void keep(float[] v, int most) {
        for (; ; ) {
            int over = -most, least = -1;
            for (int i = 0; i < v.length; i++) {
                if (v[i] <= 0) continue;
                over++;
                if (least < 0 || v[i] < v[least]) least = i;
            }
            if (over <= 0) return;
            v[least] = 0;
        }
    }

    /**
     * The gust blowing at a time (the world's, in ticks), 0 to 1: the wind gets up and dies away again by itself, a gust
     * about every half minute that blows for some six seconds, with shorter breaths in it, and a lull now and then. The
     * same for everyone in a world.
     */
    static float gust(double time) {
        float g = 0.34F * wander(time / 560, 11) + 0.42F * wander(time / 210, 47) + 0.24F * wander(time / 85, 83);
        return smooth((g - 0.2F) / 0.66F);
    }

    /** A smooth line through random heights, one at each whole number, 0 to 1. */
    private static float wander(double at, long seed) {
        long k = (long) Math.floor(at);
        float u = (float) (at - k);
        u = u * u * (3 - 2 * u);
        return height(k, seed) * (1 - u) + height(k + 1, seed) * u;
    }

    private static float height(long k, long seed) {
        long h = (k * 0x9E3779B97F4A7C15L) ^ (seed * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 40) / (float) (1 << 24);
    }

    /** How dark it is, 0 by day to 1 at night, from the sun's height (the cosine of its turn: 1 at noon, -1 at midnight). */
    static float night(float sun) { return smooth((0.14F - sun) / 0.34F); }

    /** The fastest a bed comes up in a tick, and what is left of one a tick on as it goes: outdoors, and cut off (under water). */
    static final float RISE = 1 / 70F, FALL = 0.955F, CUT = 0.86F;

    /** A bed's volume a tick on, from {@code level} toward {@code target}: slow to come, and gone evenly to the ear. */
    static float follow(float level, float target, boolean cut) {
        if (target >= level) return Math.min(target, level + RISE);
        float next = Math.max(target, level * (cut ? CUT : FALL));
        return next < 0.002F && target <= 0 ? 0 : next;
    }

    static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }
}
