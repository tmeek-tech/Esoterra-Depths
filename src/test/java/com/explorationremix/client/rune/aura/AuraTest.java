package com.explorationremix.client.rune.aura;

import com.explorationremix.rune.effect.CastColours;
import com.explorationremix.rune.effect.RuneFx;
import com.explorationremix.rune.engine.ArmorRunes;
import com.explorationremix.rune.engine.ArmorSet;
import com.explorationremix.rune.engine.Element;
import com.explorationremix.rune.engine.Piece;
import com.explorationremix.rune.engine.RuneId;
import com.explorationremix.rune.engine.RuneKind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rune looks on gear (0.24.7, Taran 2026-11-28): a layer a little larger than the weapon or the armor, cut from its
 * own texels with a rim round them; each active rune and armor effect rune its own moving pattern; weapons' looks only
 * while they have the energy to cast, coming back with a flare; element passives' colours; full collect sets' band.
 */
class AuraTest {
    /** Vanilla's sword outline (every vanilla sword has it): '.' clear, anything else opaque. Row 0 is the top. */
    static final String[] SWORD = {
            ".............+++",
            "............+##+",
            "...........+###+",
            "..........+###+.",
            ".........+###+..",
            "........+###+...",
            "..++...+###+....",
            "..+++.+###+.....",
            "...+#+###+......",
            "...+##+#+.......",
            "....++++........",
            "...++++++.......",
            "..+++.++++......",
            "++++....++......",
            "+++.............",
            "+++.............",
    };

    /** A bow drawn at rest: its limbs a ring, the grip in the middle of its left side. */
    static final String[] BOW = {
            "......++++......",
            "....++....+.....",
            "...+.......+....",
            "..+.........+...",
            ".+...........+..",
            ".+...........+..",
            "+.............+.",
            "+.............+.",
            "+.............+.",
            "+.............+.",
            ".+...........+..",
            ".+...........+..",
            "..+.........+...",
            "...+.......+....",
            "....++....+.....",
            "......++++......",
    };

    static int px(String[] mask, int x, int y) { return x < 0 || y < 0 || x > 15 || y > 15 || mask[y].charAt(x) == '.' ? 0 : 0xFF000000; }

    static int opaque(String[] mask) {
        int n = 0;
        for (String row : mask) for (char c : row.toCharArray()) if (c != '.') n++;
        return n;
    }

    /** A generated item's front face (its texture square to it, top row at the top). */
    static AuraShell.Layout front(String[] mask, float rim) {
        return AuraShell.layout(new float[]{0, 0, 0, 16, 16, 16, 16, 0}, 16, 16, (x, y) -> px(mask, x, y), rim);
    }

    // ------------------------------------------------------------------------------------------------ the shell

    @Test
    void theShellLiesOnTheOpaqueTexelsAndARimRoundThem() {
        AuraShell.Layout l = front(SWORD, 1.6F);
        assertEquals(opaque(SWORD), l.inside, "one cell on each texel the sword shows");
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < l.count; i++) {
            int x = AuraShell.texelX(l.texels[i]), y = AuraShell.texelY(l.texels[i]);
            assertTrue(seen.add(l.texels[i]), "each texel once");
            if (i < l.inside) {
                assertTrue(px(SWORD, x, y) != 0, "inside cells on opaque texels");
                assertEquals(0.0F, l.out[i]);
                assertTrue(l.in[i] >= 1 && l.in[i] <= AuraShell.DEEPEST);
            } else {
                assertEquals(0, px(SWORD, x, y), "rim cells on clear texels");
                assertTrue(l.out[i] > 0 && l.out[i] <= 1.6F, "the rim reaches as far as asked: " + l.out[i]);
                assertEquals(0.0F, l.in[i]);
            }
            // the cell's corners (a and b of the face) lie on its texel (the face's first corner is the texture's top left,
            // its second the bottom left: a runs down the texture, b across it)
            float a = (l.ab[i * 4] + l.ab[i * 4 + 2]) * 0.5F, b = (l.ab[i * 4 + 1] + l.ab[i * 4 + 3]) * 0.5F;
            assertEquals(y, (int) Math.floor(a * 16), "a runs along y");
            assertEquals(x, (int) Math.floor(b * 16), "b runs along x");
        }
        assertTrue(l.count - l.inside > l.inside * 0.8F, "a rim all the way round: " + (l.count - l.inside));
        // the rim reaches past the texture's own edge where the sword touches it (its tip, its pommel)
        boolean past = false;
        for (int i = l.inside; i < l.count; i++) past |= AuraShell.texelX(l.texels[i]) > 15 || AuraShell.texelY(l.texels[i]) < 0;
        assertTrue(past, "rim cells past the texture's edge round the tip");
        assertEquals(l.inside, front(SWORD, 0.0F).count, "no rim asked: none");
    }

    @Test
    void theOutlineIsOneDeepAndTheBladeDeeper() {
        AuraShell.Layout l = front(SWORD, 0.0F);
        for (int i = 0; i < l.count; i++) {
            int x = AuraShell.texelX(l.texels[i]), y = AuraShell.texelY(l.texels[i]);
            boolean edge = px(SWORD, x - 1, y) == 0 || px(SWORD, x + 1, y) == 0 || px(SWORD, x, y - 1) == 0 || px(SWORD, x, y + 1) == 0;
            if (edge) assertEquals(1.0F, l.in[i], "texel " + x + "," + y + " on the outline");
            else assertTrue(l.in[i] >= 2.0F && l.in[i] <= 3.0F, "texel " + x + "," + y + " inside: " + l.in[i]);
        }
    }

    @Test
    void anItemsSidesAreStripsAndAnAslantFaceOneCell() {
        AuraShell.Pixels solid = (x, y) -> 0xFF000000;
        assertTrue(AuraShell.layout(new float[]{4, 2, 5, 2, 5, 9, 4, 9}, 16, 16, solid, 1.6F).strip(), "an item's side: one texel across");
        AuraShell.Layout face = AuraShell.layout(new float[]{0, 0, 16, 0, 16, 16, 0, 16}, 16, 16, solid, 0.0F);
        assertFalse(face.strip());
        assertTrue(face.broad());
        assertEquals(256, face.count);
        AuraShell.Layout aslant = AuraShell.layout(new float[]{0, 0, 8, 4, 4, 12, -4, 8}, 16, 16, solid, 1.6F);
        assertEquals(1, aslant.count, "a face mapped aslant is one cell, without a rim");
    }

    @Test
    void anItemsEdgesCarryACellOnEachOfTheirTexels() {
        AuraShell.Pixels sword = (x, y) -> px(SWORD, x, y);
        // the sword's tip from above: a face one texel across along the run of texels on its top row, as the game makes a
        // flat item's sides (0.28.0: "Can you have it cover the sides too?")
        AuraShell.Layout top = AuraShell.edge(new float[]{13, 0, 16, 0, 16, 1, 13, 1}, 16, 16, sword);
        assertEquals(3, top.count, "one cell on each texel of the run");
        assertEquals(top.count, top.inside, "and no rim");
        for (int i = 0; i < top.count; i++) {
            assertEquals(0, AuraShell.texelY(top.texels[i]));
            assertTrue(px(SWORD, AuraShell.texelX(top.texels[i]), 0) != 0, "on the sword's own texels");
            assertEquals(1.0F, top.in[i], "lit as the outline beside it on the front and back");
            assertEquals(0.0F, top.out[i]);
        }
        assertEquals(3, AuraShell.edge(new float[]{0, 13, 0, 16, 1, 16, 1, 13}, 16, 16, sword).count, "down a column: the pommel's side");
        assertEquals(1, AuraShell.edge(new float[]{2, 6, 3, 6, 3, 7, 2, 7}, 16, 16, sword).count, "a single texel's end");
        assertEquals(4, AuraShell.edge(new float[]{2, 6, 9, 6, 9, 7, 2, 7}, 16, 16, sword).count, "cells only where the sword shows");
        assertEquals(0, AuraShell.edge(new float[]{0, 0, 0, 16, 16, 16, 16, 0}, 16, 16, sword).count, "the front is no edge");
        assertEquals(0, AuraShell.edge(new float[]{0, 0, 8, 4, 4, 12, -4, 8}, 16, 16, sword).count, "nor a face mapped aslant");
    }

    @Test
    void aBoxGrownMeetsItsNeighbours() {
        // a unit cube's top face and its north face share an edge; grown and pushed alike, they still meet
        float[] top = {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0};
        float[] north = {0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0};
        float[] gt = new float[12], gn = new float[12];
        AuraShell.inflate(top, new float[]{0, 1, 0}, 0.1F, 0.1F, gt);
        AuraShell.inflate(north, new float[]{0, 0, -1}, 0.1F, 0.1F, gn);
        // the top's corner 0 (0, 1, 0) and the north face's corner 1 (0, 1, 0) are the same corner of the cube
        for (int d = 0; d < 3; d++) assertEquals(gt[d], gn[3 + d], 1.0E-5F, "the grown faces meet at the cube's corner");
        assertEquals(-0.1F, gt[0], 1.0E-5F);
        assertEquals(1.1F, gt[1], 1.0E-5F);
        assertEquals(-0.1F, gt[2], 1.0E-5F);
        float[] n = new float[3];
        AuraShell.normal(top, 0, n);
        assertEquals(1.0F, Math.abs(n[1]), 1.0E-5F, "a face's normal is square to it");
    }

    /** The front face's cells' middles (blocks), the hand at ({@code hx}, {@code hy}) on the texture (pixels from its top left). */
    static float[] middles(AuraShell.Layout l, float hx, float hy) {
        float[] mid = new float[l.count * 3];
        for (int i = 0; i < l.count; i++) {
            float a = (l.ab[i * 4] + l.ab[i * 4 + 2]) * 0.5F, b = (l.ab[i * 4 + 1] + l.ab[i * 4 + 3]) * 0.5F;
            mid[i * 3] = b - hx / 16;
            mid[i * 3 + 1] = (1 - a) - (1 - hy / 16);
            mid[i * 3 + 2] = 0;
        }
        return mid;
    }

    static boolean[] pieces(AuraShell.Layout l) {
        boolean[] p = new boolean[l.count];
        for (int i = 0; i < l.inside; i++) p[i] = true;
        return p;
    }

    @Test
    void aSwordRunsFromTheHandToTheTip() {
        AuraShell.Layout l = front(SWORD, 1.6F);
        AuraShell.Frame f = AuraShell.frame(middles(l, 2.5F, 13.5F), l.count, pieces(l), 1.0F / 16, new float[]{0, 0, 1});
        assertEquals(15.0F * (float) Math.sqrt(2), f.length(), 1.5F, "the sword's diagonal: " + f.length());
        assertTrue(f.grip() < 0.2F, "a sword is held near its end: " + f.grip());
        for (int i = 0; i < l.count; i++) {
            int x = AuraShell.texelX(l.texels[i]), y = AuraShell.texelY(l.texels[i]);
            if (x == 14 && y == 1) assertTrue(f.along()[i] > 0.9F, "the tip far along: " + f.along()[i]);
            if (x == 1 && y == 14) assertTrue(f.along()[i] < 0.1F, "the pommel near the hand: " + f.along()[i]);
        }
        assertTrue(f.half() > 3.0F && f.half() < 6.0F, "half its width (the guard's, across the blade): " + f.half());
    }

    @Test
    void aBowIsHeldInItsMiddle() {
        AuraShell.Layout l = front(BOW, 1.6F);
        AuraShell.Frame f = AuraShell.frame(middles(l, 1.0F, 8.0F), l.count, pieces(l), 1.0F / 16, new float[]{0, 0, 1});
        assertTrue(f.grip() > 0.3F && f.grip() < 0.7F, "the grip near the middle of the bow's length: " + f.grip());
        AuraLook.Weapon w = new AuraLook.Weapon(f.length(), f.half(), f.grip(), true);
        AuraLook.Cell c = new AuraLook.Cell();
        c.a = f.grip() * f.length();
        assertEquals(0.0F, w.limb(c), 1.0E-5F);
        c.a = f.length();
        assertTrue(w.limb(c) > 0.9F, "a limb's tip: " + w.limb(c));
    }

    // ------------------------------------------------------------------------------------------------ the looks

    /** Every look over a sword's front shell at {@code t}, as brightness per cell. */
    static float[] swordLook(RuneId active, float t, float[] whites) {
        AuraShell.Layout l = front(SWORD, AuraLook.weaponRim(active));
        AuraShell.Frame f = AuraShell.frame(middles(l, 2.5F, 13.5F), l.count, pieces(l), 1.0F / 16, new float[]{0, 0, 1});
        AuraLook.Weapon w = new AuraLook.Weapon(f.length(), f.half(), f.grip(), false);
        float[] out = new float[l.count];
        AuraLook.Cell c = new AuraLook.Cell();
        float[] white = new float[1];
        for (int i = 0; i < l.count; i++) {
            c.along = f.along()[i];
            c.a = c.along * f.length();
            c.across = f.across()[i];
            c.side = 1;
            c.up = 8 - AuraShell.texelY(l.texels[i]);
            c.level = AuraShell.texelX(l.texels[i]) - 8;
            c.out = l.out[i];
            c.in = l.in[i];
            c.key = l.texels[i];
            out[i] = AuraLook.weapon(active, c, w, t, 77, white) * AuraLook.weaponFade(c.out, AuraLook.weaponRim(active));
            if (whites != null) whites[i] = white[0];
        }
        return out;
    }

    @Test
    void everyActiveRuneHasALookThatMoves() {
        for (RuneId r : RuneId.ofKind(RuneKind.ACTION)) {
            float sum = 0, peak = 0, change = 0;
            float[] before = swordLook(r, 200.0F, null);
            for (float t = 200.0F; t < 320.0F; t += 3.0F) {
                float[] now = swordLook(r, t, null);
                for (int i = 0; i < now.length; i++) {
                    assertTrue(now[i] >= 0 && !Float.isNaN(now[i]) && now[i] < 3.0F, r + " stays in bounds: " + now[i]);
                    sum += now[i];
                    peak = Math.max(peak, now[i]);
                    change += Math.abs(now[i] - before[i]);
                }
                before = now;
            }
            assertTrue(peak > 0.4F, r + " has bright parts: " + peak);
            assertTrue(sum > 0, r + " lights the shell");
            assertTrue(change > 20.0F, r + " moves: " + change);
        }
    }

    @Test
    void theLooksAreTheirOwn() {
        // compared over the same moments, no two actives' looks are near enough alike
        RuneId[] runes = RuneId.ofKind(RuneKind.ACTION).toArray(new RuneId[0]);
        float[][] looks = new float[runes.length][];
        for (int r = 0; r < runes.length; r++) {
            int n = 0;
            float[] all = new float[0];
            for (float t = 100.0F; t < 220.0F; t += 6.0F) {
                float[] now = swordLook(runes[r], t, null);
                float[] next = new float[all.length + now.length];
                System.arraycopy(all, 0, next, 0, all.length);
                System.arraycopy(now, 0, next, all.length, now.length);
                all = next;
                n++;
            }
            looks[r] = all;
        }
        for (int a = 0; a < runes.length; a++) {
            for (int b = a + 1; b < runes.length; b++) {
                if (looks[a].length != looks[b].length) continue;
                assertTrue(correlation(looks[a], looks[b]) < 0.9F, runes[a] + " and " + runes[b] + " look alike");
            }
        }
    }

    static float correlation(float[] x, float[] y) {
        double mx = 0, my = 0;
        for (int i = 0; i < x.length; i++) {
            mx += x[i];
            my += y[i];
        }
        mx /= x.length;
        my /= y.length;
        double sxy = 0, sxx = 0, syy = 0;
        for (int i = 0; i < x.length; i++) {
            sxy += (x[i] - mx) * (y[i] - my);
            sxx += (x[i] - mx) * (x[i] - mx);
            syy += (y[i] - my) * (y[i] - my);
        }
        return sxx == 0 || syy == 0 ? 0 : (float) (sxy / Math.sqrt(sxx * syy));
    }

    /**
     * The rest look (0.34.8) over a sword's front shell at {@code t}, a Skyward hold {@code gather} of the way through and
     * {@code age} ticks in (0, 0: none), as brightness per cell; how near white each into {@code whites} if given.
     */
    static float[] restLook(float t, float gather, float age, float[] whites) {
        AuraShell.Layout l = front(SWORD, AuraLook.weaponRim(null));
        AuraShell.Frame f = AuraShell.frame(middles(l, 2.5F, 13.5F), l.count, pieces(l), 1.0F / 16, new float[]{0, 0, 1});
        AuraLook.Weapon w = new AuraLook.Weapon(f.length(), f.half(), f.grip(), false);
        float[] out = new float[l.count];
        AuraLook.Cell c = new AuraLook.Cell();
        float[] white = new float[1];
        for (int i = 0; i < l.count; i++) {
            c.along = f.along()[i];
            c.a = c.along * f.length();
            c.across = f.across()[i];
            c.side = 1;
            c.out = l.out[i];
            c.in = l.in[i];
            c.key = l.texels[i];
            out[i] = AuraLook.rest(c, w, t, gather, age, white) * AuraLook.weaponFade(c.out, AuraLook.weaponRim(null));
            if (whites != null) whites[i] = white[0];
        }
        return out;
    }

    /** The mean of the cells on the sword's own texels. */
    static float ownMean(float[] look) {
        AuraShell.Layout l = front(SWORD, AuraLook.weaponRim(null));
        float sum = 0;
        for (int i = 0; i < l.inside; i++) sum += look[i];
        return sum / l.inside;
    }

    @Test
    void theRestLookIsASoftGlowBreathingAtAboutHalfAReadyLook() {
        // over one whole breath: every cell of the sword's own between its low and its high, the whole shell lit, and
        // the whole of it rising and falling
        float lowest = Float.MAX_VALUE, highest = 0, sum = 0;
        int n = 0;
        AuraShell.Layout l = front(SWORD, AuraLook.weaponRim(null));
        for (float t = 0.0F; t < AuraLook.REST_BREATH; t += 2.0F) {
            float[] look = restLook(t, 0.0F, 0.0F, null);
            for (int i = 0; i < l.inside; i++) {
                assertTrue(look[i] >= AuraLook.REST_LOW - 1.0E-4F && look[i] <= AuraLook.REST_HIGH + 1.0E-4F, "within its breath: " + look[i]);
            }
            for (int i = l.inside; i < l.count; i++) assertTrue(look[i] > 0.0F && look[i] < 0.3F, "the rim faint but lit: " + look[i]);
            float mean = ownMean(look);
            lowest = Math.min(lowest, mean);
            highest = Math.max(highest, mean);
            sum += mean;
            n++;
        }
        assertTrue(highest - lowest > 0.06F, "it breathes: " + lowest + " to " + highest);
        float rest = sum / n;
        // the ready looks' own average over the same while
        float ready = 0;
        int m = 0;
        for (RuneId r : RuneId.ofKind(RuneKind.ACTION)) {
            for (float t = 0.0F; t < AuraLook.REST_BREATH; t += 4.0F) {
                ready += ownMean(swordLook(r, t, null));
                m++;
            }
        }
        ready /= m;
        assertTrue(rest > 0.35F * ready && rest < 0.8F * ready, "about half a ready look: " + rest + " against " + ready);
        // the breath rises from the hand to the far end: the tip's brightest moment comes after the hilt's
        AuraShell.Frame f = AuraShell.frame(middles(l, 2.5F, 13.5F), l.count, pieces(l), 1.0F / 16, new float[]{0, 0, 1});
        int hilt = -1, tip = -1;
        for (int i = 0; i < l.inside; i++) {
            if (hilt < 0 || f.along()[i] < f.along()[hilt]) hilt = i;
            if (tip < 0 || f.along()[i] > f.along()[tip]) tip = i;
        }
        float hiltPeak = 0, tipPeak = 0, hiltAt = 0, tipAt = 0;
        for (float t = 0.0F; t < AuraLook.REST_BREATH; t += 1.0F) {
            float[] look = restLook(t, 0.0F, 0.0F, null);
            if (look[hilt] > hiltPeak) {
                hiltPeak = look[hilt];
                hiltAt = t;
            }
            if (look[tip] > tipPeak) {
                tipPeak = look[tip];
                tipAt = t;
            }
        }
        assertTrue(tipAt > hiltAt + 8.0F, "the tip brightest after the hilt: " + hiltAt + ", " + tipAt);
    }

    @Test
    void aSkywardHoldBurnsTheToolBrighterAndWhiterWithLightRunningUpIt() {
        float t = 40.0F;
        float before = 0, beforeWhite = 0;
        for (float k : new float[]{0.0F, 0.25F, 0.5F, 0.75F, 1.0F}) {
            float[] whites = new float[front(SWORD, AuraLook.weaponRim(null)).count];
            float[] look = restLook(t, k, k * 120.0F, whites);
            float mean = ownMean(look), white = ownMean(whites);
            if (k > 0.0F) {
                assertTrue(mean > before + 0.05F, "brighter as it gathers: " + before + " to " + mean + " at " + k);
                assertTrue(white > beforeWhite, "whiter as it gathers: " + beforeWhite + " to " + white + " at " + k);
            }
            for (float v : look) assertTrue(v >= 0.0F && v < 2.0F && !Float.isNaN(v), "in bounds: " + v);
            before = mean;
            beforeWhite = white;
        }
        // its bands run up from the hand, quicker as the hold goes on: a band's place along a 20 texel blade, a tick apart
        float early = bandMoves(20.0F), late = bandMoves(100.0F);
        assertTrue(early > 0.1F && early < AuraLook.BAND_GAP / 2, "a band moves up the blade a little each tick: " + early);
        assertTrue(late > 1.5F * early, "and quicker near the end: " + early + " then " + late);
    }

    /** How far a band of a Skyward hold's light moves up a 20 texel blade in the tick after {@code age} (texels). */
    static float bandMoves(float age) {
        AuraLook.Weapon w = new AuraLook.Weapon(20.0F, 1.5F, 0.0F, false);
        float[] white = new float[1];
        float[] at = new float[2];
        for (int k = 0; k < 2; k++) {
            float a0 = age + k, g = a0 / 120.0F;
            // the first band past the hand's few texels: its brightest point
            AuraLook.Cell c = new AuraLook.Cell();
            float best = -1, bestA = 0;
            for (float a = 3.0F; a < 3.0F + AuraLook.BAND_GAP; a += 0.05F) {
                c.a = a;
                c.along = a / 20.0F;
                float v = AuraLook.rest(c, w, 30.0F, g, a0, white);
                if (v > best) {
                    best = v;
                    bestA = a;
                }
            }
            at[k] = bestA;
        }
        float d = at[1] - at[0];
        // a band leaving the window at its far end comes back in at its near end, a gap behind
        return d < -AuraLook.BAND_GAP / 2 ? d + AuraLook.BAND_GAP : d;
    }

    @Test
    void theRimFadesOutward() {
        float rim = 1.6F;
        assertEquals(1.0F, AuraLook.fade(0.0F, rim));
        float one = AuraLook.fade(1.0F, rim), corner = AuraLook.fade((float) Math.sqrt(2), rim);
        assertTrue(one > 0.4F && one < 0.8F, "the first ring shows well: " + one);
        assertTrue(corner < one && corner > 0.0F);
        assertEquals(0.0F, AuraLook.fade(1.7F, rim), "nothing past the rim");
        // a weapon's layer shows a little past its outline: one ring of texels round its edges (not their corners), faint
        float[] look = swordLook(RuneId.CLEAVE, 150.0F, null);
        AuraShell.Layout l = front(SWORD, AuraLook.weaponRim(RuneId.CLEAVE));
        assertTrue(l.count > l.inside, "a rim");
        float rimLight = 0, ownLight = 0;
        for (int i = l.inside; i < l.count; i++) {
            assertEquals(1.0F, l.out[i], 1.0E-4F, "one texel out, edge to edge");
            rimLight += look[i];
        }
        for (int i = 0; i < l.inside; i++) ownLight += look[i];
        rimLight /= l.count - l.inside;
        ownLight /= l.inside;
        assertTrue(rimLight > 0.01F, "the rim glows: " + rimLight);
        assertTrue(rimLight < 0.6F * ownLight, "fainter than the blade: " + rimLight + " against " + ownLight);
        assertTrue(AuraLook.weaponRim(RuneId.FIELD) > AuraLook.weaponRim(RuneId.SPARK), "Field's mist a little further");
    }

    @Test
    void everyEffectRuneHasALookOnItsPiece() {
        AuraLook.Cell c = new AuraLook.Cell();
        float[] white = new float[1];
        for (RuneId r : RuneId.ofKind(RuneKind.EFFECT)) {
            Piece p = null;
            for (Piece q : Piece.values()) if (r.fits(q)) p = q;
            assertTrue(p != null, r + " fits a piece");
            float lo = p == Piece.HELMET ? 24 : p == Piece.CHEST ? 12 : p == Piece.LEGS ? 1 : 0;
            float hi = p == Piece.HELMET ? 32 : p == Piece.CHEST ? 24 : p == Piece.LEGS ? 12 : 5;
            float peak = 0, change = 0, last = -1;
            for (float t = 0; t < 200; t += 5) {
                float frame = 0;
                for (float h = lo + 0.5F; h < hi; h += 1.0F) {
                    for (float x = -4.5F; x <= 4.5F; x += 1.0F) {
                        c.h = h;
                        c.x = x;
                        c.z = -3.0F;
                        c.round = (float) Math.atan2(x, 3.0F);
                        c.limb = c.round;
                        c.nx = 0;
                        c.ny = 0;
                        c.nz = -1;
                        c.piece = p.ordinal();
                        c.out = 0;
                        c.in = 2;
                        c.key = (int) (h * 31 + x * 7);
                        float v = AuraLook.armor(r, c, t, 5, t * 0.1F, white);
                        assertTrue(v >= 0 && !Float.isNaN(v), r + " in bounds");
                        peak = Math.max(peak, v);
                        frame += v;
                    }
                }
                if (last >= 0) change += Math.abs(frame - last);
                last = frame;
            }
            assertTrue(peak > 0.12F, r + " has bright parts: " + peak);
            assertTrue(change > 0.5F, r + " moves: " + change);
            int colour = AuraLook.armorColour(r);
            float red = ((colour >> 16) & 255), blue = colour & 255;
            assertTrue(blue >= red, r + " is in the blues and lilacs, never warm: " + Integer.toHexString(colour));
        }
    }

    @Test
    void aFullSetsBandRisesFromTheSolesToTheCrown() {
        AuraLook.Cell c = new AuraLook.Cell();
        float[] white = new float[1];
        float lastPeak = -10;
        for (float t = 3; t < AuraLook.SET_RISE; t += 6) {
            float best = 0, at = 0;
            for (float h = 0.5F; h < 32; h += 1) {
                c.h = h;
                float v = AuraLook.set(c, t, white);
                assertTrue(v <= 0.3F, "subtle: " + v);
                if (v > best) {
                    best = v;
                    at = h;
                }
            }
            if (best > 0.05F) {
                assertTrue(at > lastPeak, "it rises: " + at + " after " + lastPeak);
                lastPeak = at;
            }
        }
        c.h = 16;
        assertEquals(0.0F, AuraLook.set(c, AuraLook.SET_RISE + 10, white), "then rests until the next");
        // one full set rises in its own colour; two rise together in one colour blended from both, whichever way round
        assertEquals(AuraLook.setColour(RuneId.MEND), AuraLook.setColour(List.of(RuneId.MEND)));
        int vigor = AuraLook.setColour(RuneId.VIGOR), ward = AuraLook.setColour(RuneId.WARD);
        int both = AuraLook.setColour(List.of(RuneId.VIGOR, RuneId.WARD));
        assertEquals(both, AuraLook.setColour(List.of(RuneId.WARD, RuneId.VIGOR)));
        for (int shift : new int[] {16, 8, 0}) {
            float mean = (((vigor >> shift) & 255) + ((ward >> shift) & 255)) / 2.0F;
            assertEquals(mean, (both >> shift) & 255, 0.5F, "each channel the two sets' mean");
        }
        assertNotEquals(vigor, both);
        assertNotEquals(ward, both);
    }

    /** Worn runes for the tests: each piece's two collect runes, helmet, chestplate, leggings, boots (null: none). */
    private static ArmorSet suit(RuneId[]... pieces) {
        ArmorRunes[] worn = new ArmorRunes[Piece.values().length];
        for (int i = 0; i < pieces.length; i++) worn[i] = new ArmorRunes(null, pieces[i][0], pieces[i].length > 1 ? pieces[i][1] : null);
        return new ArmorSet(worn);
    }

    @Test
    void threePiecesShowTheirSetAtHalfStrengthOnThosePieces() {
        List<RuneId> sets = new ArrayList<>();
        float[] strength = new float[2];
        RuneId[] mend = {RuneId.MEND}, none = {null};
        // three pieces carry Mend: it is awake, and its light shows at half strength on those three, not on the helmet
        ArmorSet three = suit(none, mend, mend, mend);
        assertEquals(0.0F, AuraLook.setsOn(three, Piece.HELMET, sets, strength));
        assertTrue(sets.isEmpty());
        assertEquals(AuraLook.AWAKE_SET, AuraLook.setsOn(three, Piece.BOOTS, sets, strength));
        assertEquals(List.of(RuneId.MEND), sets);
        assertEquals(0.5F, AuraLook.AWAKE_SET, "half strength");
        // all four: a full set, at full strength on every piece
        ArmorSet four = suit(mend, mend, mend, mend);
        for (Piece p : Piece.values()) {
            assertEquals(1.0F, AuraLook.setsOn(four, p, sets, strength), p.name());
            assertEquals(List.of(RuneId.MEND), sets);
        }
        // two pieces wake nothing
        assertEquals(0.0F, AuraLook.setsOn(suit(none, none, mend, mend), Piece.BOOTS, sets, strength));
        // a full Vigor set and Ward awake on three: the helmet shows Vigor alone; the others both, Vigor's colour the
        // stronger in the blend, and the band as strong as the full set
        RuneId[] vigor = {RuneId.VIGOR}, both = {RuneId.VIGOR, RuneId.WARD};
        ArmorSet mixed = suit(vigor, both, both, both);
        assertEquals(1.0F, AuraLook.setsOn(mixed, Piece.HELMET, sets, strength));
        assertEquals(List.of(RuneId.VIGOR), sets);
        assertEquals(1.0F, AuraLook.setsOn(mixed, Piece.LEGS, sets, strength));
        assertEquals(List.of(RuneId.VIGOR, RuneId.WARD), sets);
        assertEquals(1.0F, strength[0]);
        assertEquals(AuraLook.AWAKE_SET, strength[1]);
        int v = AuraLook.setColour(RuneId.VIGOR), w = AuraLook.setColour(RuneId.WARD), blend = AuraLook.setColour(sets, strength);
        for (int shift : new int[] {16, 8, 0}) {
            float expect = (((v >> shift) & 255) + 0.5F * ((w >> shift) & 255)) / 1.5F;
            assertEquals(expect, (blend >> shift) & 255, 0.5F, "weighted by how strongly each shows");
        }
    }

    /** A cell {@code x} texels along a weapon (a sword's from the hand, a bow's along its line). */
    private static AuraLook.Cell at(float x, AuraLook.Weapon w) {
        AuraLook.Cell c = new AuraLook.Cell();
        c.a = x;
        c.along = x / w.length();
        return c;
    }

    /** When a cell's sweep light peaks (ticks), and how bright. */
    private static float[] peak(AuraLook.Cell c, AuraLook.Weapon w) {
        float[] white = new float[1];
        float best = 0, when = -1;
        for (float a = 0; a < AuraLook.SWEEP_END; a += 0.1F) {
            float v = AuraLook.sweep(c, w, a, white);
            if (v > best) {
                best = v;
                when = a;
            }
        }
        return new float[] {when, best};
    }

    @Test
    void theReadySweepRunsFromTheHandToTheTip() {
        AuraLook.Weapon sword = new AuraLook.Weapon(16, 2, 0.1F, false);
        float[] white = new float[1];
        AuraLook.Cell hilt = at(1, sword), middle = at(8, sword), tip = at(15.5F, sword);
        assertEquals(0.0F, AuraLook.sweep(middle, sword, -1.0F, white), "not before it starts");
        assertEquals(0.0F, AuraLook.sweep(middle, sword, AuraLook.SWEEP_END, white), "nor once it ends");
        float[] h = peak(hilt, sword), m = peak(middle, sword), t = peak(tip, sword);
        assertTrue(h[0] < m[0] && m[0] < t[0], "hand first, tip last: " + h[0] + ", " + m[0] + ", " + t[0]);
        assertTrue(m[1] > 0.8F, "a bright band: " + m[1]);
        assertTrue(t[1] > 0.95F, "the tip flares: " + t[1]);
        assertTrue(t[0] < 10.0F, "it reaches the tip within half a second: " + t[0]);
        AuraLook.sweep(middle, sword, m[0], white);
        assertTrue(white[0] > 0.3F, "the band burns towards white: " + white[0]);
        // the look shows only behind the band while it runs, and all of it before and after
        assertTrue(AuraLook.revealed(hilt, sword, 3.0F) > 0.9F && AuraLook.revealed(tip, sword, 3.0F) < 0.05F);
        assertEquals(1.0F, AuraLook.revealed(tip, sword, AuraLook.SWEEP_END));
        assertEquals(1.0F, AuraLook.revealed(tip, sword, 1.0E9F), "a weapon that never ran short shows its look at once");
        // a bow's runs out from its grip to both tips at once
        AuraLook.Weapon bow = new AuraLook.Weapon(16, 1, 0.5F, true);
        float[] grip = peak(at(8, bow), bow), lower = peak(at(0.5F, bow), bow), upper = peak(at(15.5F, bow), bow);
        assertTrue(grip[0] < lower[0], "from the grip out");
        assertEquals(lower[0], upper[0], 0.11F, "both tips together");
    }

    @Test
    void aBowsDrawBrightensItsLook() {
        assertTrue(AuraLook.draw(1.0F) > AuraLook.draw(0.5F) && AuraLook.draw(0.5F) > AuraLook.draw(0.0F));
        assertTrue(AuraLook.draw(0.0F) > 0.4F, "an undrawn bow's look still shows");
        assertEquals(0.0F, AuraLook.pulse(-1, 16));
        assertTrue(AuraLook.pulse(3, 16) > 0.5F);
        assertEquals(0.0F, AuraLook.pulse(16, 16));
    }

    @Test
    void looksAreLightBlueAndElementsTintThem() {
        int blue = AuraLook.weaponColour(Element.NONE);
        assertEquals(AuraLook.LOOK_BLUE, blue);
        int r = (blue >> 16) & 255, g = (blue >> 8) & 255, b = blue & 255;
        assertTrue(b == 255 && g < b - 30 && r < g, "a light blue, not cyan: " + Integer.toHexString(blue));
        for (Element e : Element.values()) {
            if (e == Element.NONE) continue;
            int tint = AuraLook.weaponColour(e);
            assertNotEquals(blue, tint, e + " changes the colour");
            float toBlue = 0, toElement = 0;
            for (int shift : new int[] {16, 8, 0}) {
                float lb = (blue >> shift) & 255, el = (e.colour >> shift) & 255, got = (tint >> shift) & 255;
                assertEquals(lb + (el - lb) * AuraLook.ELEMENT_TINT, got, 0.5F, e + ": a tint of the light blue");
                toBlue += (got - lb) * (got - lb);
                toElement += (got - el) * (got - el);
            }
            // between 0.26.0's light tint (0.4) and 0.24.7's full colour: past halfway to the element's, but not all of it
            assertTrue(toElement < toBlue && toElement > 0, e + ": between the light blue and its own colour, nearer its own");
        }
        // the casts keep their own colours
        for (RuneId a : RuneId.ofKind(RuneKind.ACTION)) assertEquals(CastColours.of(a, Element.NONE), RuneFx.colour(a, Element.NONE));
    }

    // ------------------------------------------------------------------------------------------------ when it shows

    @Test
    void aWeaponTakenInHandChargedShowsAtOnceWithoutAFlare() {
        AuraReady r = new AuraReady();
        assertFalse(r.update("sword", 1.0F, 0));
        assertEquals(1.0F, r.shown(1.0F));
        assertTrue(r.age(0) > 1000, "no flare");
        AuraReady short_ = new AuraReady();
        assertFalse(short_.update("sword", 0.0F, 0));
        assertEquals(0.0F, short_.shown(1.0F), "short of energy: no look");
    }

    @Test
    void aCastFadesItAndItComesBackWithAFlareWhenReady() {
        AuraReady r = new AuraReady();
        int now = 0;
        r.update("sword", 1.0F, now++);
        // a cast with energy left: waiting out its delay, the look stays
        assertFalse(r.update("sword", HeldAura.WAITING, now++));
        assertEquals(1.0F, r.shown(1.0F));
        // the energy spent: it fades over a few ticks, not at once
        r.update("sword", 0.0F, now++);
        float after = r.shown(1.0F);
        assertTrue(after > 0 && after < 1, "fading: " + after);
        for (int i = 0; i < 6; i++) r.update("sword", 0.0F, now++);
        assertEquals(0.0F, r.shown(1.0F));
        // energy back but a delay still to wait out: not yet
        assertFalse(r.update("sword", HeldAura.WAITING, now++));
        assertEquals(0.0F, r.shown(1.0F));
        // ready: it comes back, with its flare (and the sound)
        assertTrue(r.update("sword", 1.0F, now));
        assertEquals(0.0F, r.age(now), 1.0E-6F);
        assertTrue(r.shown(1.0F) > 0);
        assertFalse(r.update("sword", 1.0F, now + 1), "once");
        // another weapon taken in hand with its energy there: it shows at once, no flare
        assertFalse(r.update("bow", 1.0F, now + 2));
        assertEquals(1.0F, r.shown(1.0F));
    }

    @Test
    void armorAtWorkFlaresItsOwnRune() {
        assertEquals(RuneId.LEAP, ArmorAura.worker(RuneFx.ARMOR_LEAP));
        assertEquals(RuneId.SECOND_WIND, ArmorAura.worker(RuneFx.ARMOR_WIND));
        assertEquals(RuneId.GLIDE, ArmorAura.worker(RuneFx.ARMOR_GLIDE));
        assertEquals(RuneId.CLIMB, ArmorAura.worker(RuneFx.ARMOR_CLIMB));
        AuraLook.Cell c = new AuraLook.Cell();
        ArmorAura.where(c, new float[]{-6.0F, 4.0F, -2.0F}, new float[]{0, 0, -1}, 1);
        assertEquals(20.0F, c.h, 1.0E-5F, "the right arm's top part, 20 pixels over the soles");
        assertEquals(0.0F, c.limb, 1.0E-5F, "round its own arm: in front of it");
        ArmorAura.where(c, new float[]{1.9F, 20.0F, -2.0F}, new float[]{0, 0, -1}, 2);
        assertEquals(4.0F, c.h, 1.0E-5F);
        assertEquals(0.0F, c.limb, 1.0E-5F, "the left leg's front");
    }
}
