package com.explorationremix.client;

import com.explorationremix.client.LandMix.Air;
import com.explorationremix.client.LandMix.Around;
import com.explorationremix.client.LandMix.Bed;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The surface's sounds (0.49.2, Taran: "Can you add subtle atmospheric sounds to overworld biomes?"): what is heard goes by
 * what lies round the player, the hour and the weather, in {@link LandMix}, and nothing of it starts, stops or jumps at once.
 */
class LandMixTest {
    private static float[] mix(Around a, Air air) {
        float[] out = new float[Bed.values().length];
        LandMix.mix(a, air, out);
        return out;
    }

    private static float of(float[] mix, Bed bed) { return mix[bed.ordinal()]; }

    private static Air air(float night, float rain) {
        Air air = new Air();
        air.night = night;
        air.rain = rain;
        return air;
    }

    private static Around meadow() {
        Around a = new Around();
        a.grass = a.crickets = 1;
        a.height = 8;
        return a;
    }

    private static Around wood(float leaves, float needles) {
        Around a = new Around();
        a.leaves = leaves;
        a.needles = needles;
        a.grass = 1 - leaves - needles;
        a.height = 8;
        return a;
    }

    @Test
    void theCricketsSingOnWarmDryNightsOnly() {
        Around a = meadow();
        float night = of(mix(a, air(1, 0)), Bed.CRICKETS);
        assertTrue(night > 0.7F, "a meadow at night: " + night);
        assertEquals(0, of(mix(a, air(0, 0)), Bed.CRICKETS), "by day");
        assertEquals(0, of(mix(a, air(1, 1)), Bed.CRICKETS), "in the rain");
        a.crickets = 0;
        assertEquals(0, of(mix(a, air(1, 0)), Bed.CRICKETS), "in a cold land");
        // the climates (tools/surface_layout.py): none in the snow, the firs and the moors, all from the birches down
        for (float cold : new float[] {-0.7F, 0, 0.2F, 0.25F, 0.3F}) assertEquals(0, LandMix.warmth(cold), "a land of " + cold);
        for (float warm : new float[] {0.6F, 0.7F, 0.8F, 1.2F, 2}) assertEquals(1, LandMix.warmth(warm), "a land of " + warm);
        Around swamp = meadow(), jungle = meadow();
        swamp.frogs = 1;
        swamp.wet = 0.3F;
        float[] at = mix(swamp, air(1, 0));
        assertTrue(of(at, Bed.FROGS) > 1.5F * of(at, Bed.CRICKETS), "a swamp's nights are the frogs'");
        jungle.jungle = 1;
        at = mix(jungle, air(1, 0));
        assertTrue(of(at, Bed.JUNGLE) > 3 * of(at, Bed.CRICKETS), "a jungle's nights are its own insects'");
    }

    @Test
    void theFrogsLikeTheRain() {
        Around a = meadow();
        a.frogs = 1;
        a.wet = 0.3F;
        assertEquals(0, of(mix(a, air(0, 0)), Bed.FROGS), "quiet on a dry day");
        float shower = of(mix(a, air(0, 1)), Bed.FROGS), night = of(mix(a, air(1, 0)), Bed.FROGS);
        assertTrue(shower > 0.25F && shower < 0.6F * night, "some in the rain by day, " + shower + ", more at night, " + night);
        assertEquals(night, of(mix(a, air(1, 1)), Bed.FROGS), 1e-6, "and no fewer on a wet night");
    }

    /** Leaves, grass and the sea come up as a player nears them and go down as they leave, with no step anywhere. */
    @Test
    void oneLandFadesIntoTheNext() {
        float[] last = null;
        for (int k = 0; k <= 200; k++) {
            float x = k / 200F;
            float[] at = mix(wood(0.8F * x, 0), air(0, 0));
            if (last != null) {
                for (Bed b : Bed.values()) assertTrue(Math.abs(of(at, b) - of(last, b)) < 0.035F, b + " jumps at " + x + ": " + of(last, b) + " to " + of(at, b));
                assertTrue(of(at, Bed.LEAVES) >= of(last, Bed.LEAVES), "more leaves, more rustling");
                assertTrue(of(at, Bed.BREEZE) <= of(last, Bed.BREEZE), "and less of the open land's air");
            }
            last = at;
        }
        float[] firs = mix(wood(0, 0.6F), air(0, 0)), oaks = mix(wood(0.6F, 0), air(0, 0));
        assertTrue(of(firs, Bed.PINES) > 0.25F && of(firs, Bed.LEAVES) == 0, "needles sigh");
        assertTrue(of(oaks, Bed.LEAVES) > 0.25F && of(oaks, Bed.PINES) == 0, "leaves rustle");
        for (float s = 0; s < 1; s += 0.01F) {
            assertTrue(Math.abs(LandMix.shore(s + 0.01F) - LandMix.shore(s)) < 0.06F, "the sea at " + s);
        }
        assertTrue(LandMix.shore(0.4F) > 0.95F, "a beach");
        assertTrue(LandMix.shore(1) < 0.4F && LandMix.shore(1) > 0.2F, "far out it is only a wash");
        assertEquals(0, LandMix.shore(0));
    }

    /** Each loop takes one of the game's eight streamed sounds, which the music and the caves need too. */
    @Test
    void neverMoreThanFourAtOnce() {
        Random r = new Random(5);
        for (int k = 0; k < 20000; k++) {
            Around a = new Around();
            a.leaves = r.nextFloat();
            a.needles = r.nextFloat();
            a.grass = r.nextFloat();
            a.snow = r.nextFloat();
            a.sea = r.nextFloat();
            a.wet = r.nextFloat();
            a.crickets = r.nextFloat();
            a.frogs = r.nextFloat();
            a.jungle = r.nextFloat();
            a.dry = r.nextFloat();
            a.exposed = 2 * r.nextFloat() - 1;
            a.height = 250 * r.nextFloat() - 30;
            Air air = air(r.nextFloat(), r.nextFloat());
            air.thunder = r.nextFloat();
            air.gust = r.nextFloat();
            air.outside = r.nextFloat();
            air.skyLight = r.nextFloat();
            float[] out = mix(a, air);
            int n = 0;
            for (Bed b : Bed.values()) {
                assertTrue(of(out, b) >= 0 && of(out, b) < 2, b + " " + of(out, b));
                if (of(out, b) > 0) n++;
            }
            assertTrue(n <= LandMix.MOST, n + " at once");
        }
        float[] v = {0.5F, 0, 0.1F, 0.9F, 0.2F, 0.3F, 0.05F};
        LandMix.keep(v, 4);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new float[] {0.5F, 0, 0, 0.9F, 0.2F, 0.3F, 0}, v, "the quietest go");
    }

    @Test
    void indoorsItFadesAndUndergroundItIsGone() {
        Around a = meadow();
        a.sea = 0.4F;
        a.leaves = 0.3F;
        Air air = air(1, 0);
        float[] out = mix(a, air);
        air.outside = 0;
        float[] house = mix(a, air);
        for (Bed b : Bed.values()) {
            if (!b.low) assertEquals(0, of(house, b), b + " behind walls");
            else assertTrue(of(house, b) <= 0.17F * of(out, b), b + " is only just heard behind walls");
        }
        assertTrue(of(house, Bed.SURF) > 0, "the sea is felt in a house with a window");
        air.skyLight = 0;
        for (float v : mix(a, air)) assertEquals(0, v, "nothing in a cellar or a cave");
        air.outside = air.skyLight = 1;
        air.underWater = true;
        for (float v : mix(a, air)) assertEquals(0, v, "nor under water");
        // a doorway: more of it with every step out
        float last = -1;
        for (float o = 0; o <= 1; o += 0.05F) {
            air.outside = o;
            float t = LandMix.through(Bed.LEAVES, air);
            assertTrue(t >= last && t <= 1, "at " + o + ": " + t);
            last = t;
        }
    }

    /** The heights' wind: on peaks and bare ridges and at cliffs' edges, not on the plains, in a hollow or in a wood. */
    @Test
    void theHeightsAreWindy() {
        Around a = new Around();
        a.height = 150;
        a.exposed = 0.7F;
        float peak = LandMix.high(a);
        assertTrue(peak > 0.9F, "a peak: " + peak);
        a.exposed = -0.5F;
        float hollow = LandMix.high(a);
        assertTrue(hollow > 0.25F && hollow < 0.6F * peak, "a hollow as high: " + hollow);
        a.height = 8;
        a.exposed = 0;
        assertTrue(LandMix.high(a) < 0.02F, "the plains");
        a.height = 45;
        a.exposed = 0.6F;
        assertTrue(LandMix.high(a) > 0.3F, "a cliff's edge over the sea");
        a.needles = 0.8F;
        assertTrue(LandMix.high(a) < 0.25F, "and in the woods on it hardly any");
    }

    /** The wind gets up and dies down by itself, slowly, and lies still now and then; it is the same for everyone in a world. */
    @Test
    void theWindComesInGusts() {
        int day = 24000, still = 0, blowing = 0, strong = 0, longest = 0;
        float last = LandMix.gust(0), sum = 0;
        for (int t = 1; t <= 10 * day; t++) {
            float g = LandMix.gust(t);
            assertTrue(g >= 0 && g <= 1, "gust " + g);
            assertTrue(Math.abs(g - last) < 0.02F, "a gust comes on over seconds, not at once: " + (g - last) + " at " + t);
            last = g;
            sum += g;
            if (g < 0.15F) still++;
            if (g > 0.75F) blowing++;
            strong = g > 0.85F ? strong + 1 : 0;
            longest = Math.max(longest, strong);
        }
        float mean = sum / (10 * day), lulls = still / (10F * day), gusts = blowing / (10F * day);
        assertTrue(mean > 0.35F && mean < 0.55F, "mean " + mean);
        assertTrue(lulls > 0.1F && lulls < 0.35F, "still " + lulls);
        assertTrue(gusts > 0.08F && gusts < 0.3F, "blowing " + gusts);
        assertTrue(longest < 30 * 20, "a gust that blows for " + longest / 20F + " s is no gust");
        assertEquals(LandMix.gust(123456), LandMix.gust(123456));
        Air calm = air(0, 0), storm = air(0, 1);
        storm.thunder = 1;
        assertTrue(LandMix.wind(storm) > 1.4F * LandMix.wind(calm), "a storm blows harder");
    }

    /** Beds come up over seconds and die away evenly, and a dive under water cuts them within about a second. */
    @Test
    void nothingStartsOrStopsAtOnce() {
        float level = 0;
        int up = 0;
        while (level < 1) {
            float next = LandMix.follow(level, 1, false);
            assertTrue(next - level < 0.02F);
            level = next;
            up++;
        }
        assertTrue(up >= 60 && up <= 80, "up in " + up / 20F + " s");
        int down = 0, cut = 0;
        for (level = 1; level > 0; down++) {
            float next = LandMix.follow(level, 0, false);
            assertTrue(next < level && (next == 0 ? level < 0.01F : next > 0.9F * level), "evenly to the ear: " + level + " to " + next);
            level = next;
        }
        for (level = 1; level > 0; cut++) level = LandMix.follow(level, 0, true);
        assertTrue(down > 60 && down < 200, "gone in " + down / 20F + " s");
        assertTrue(cut < 45, "cut in " + cut / 20F + " s");
        assertEquals(0.5F, LandMix.follow(0.5F, 0.5F, false));
    }

    @Test
    void nightFallsWithTheSun() {
        assertEquals(0, LandMix.night(1), "noon");
        assertEquals(1, LandMix.night(-1), "midnight");
        assertEquals(0, LandMix.night(0.2F), "the sun still up");
        float last = 1;
        for (float sun = -0.3F; sun <= 0.2F; sun += 0.01F) {
            float n = LandMix.night(sun);
            assertTrue(n <= last, "darker as it sinks");
            last = n;
        }
    }
}
