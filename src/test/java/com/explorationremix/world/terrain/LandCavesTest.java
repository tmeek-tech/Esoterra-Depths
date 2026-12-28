package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.LandCaves.Kind;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which of the pack's caves take the look of their land ({@link LandCaves}): painted ones over the contact under dry lands, glowworms under it. */
class LandCavesTest {
    private static final int PACK_FLOOR = -64, GROUND = 80;

    private static LandCaves caves(long seed, boolean painted, boolean glowworms) {
        return new LandCaves(seed, new PaintedRock(seed, PACK_FLOOR, PaintedRockTest.LANDS), painted, glowworms);
    }

    @Test
    void eachKindInItsPlace() {
        for (long seed : new long[]{8675309L, 12345L, -42L}) {
            LandCaves caves = caves(seed, true, true);
            Random r = new Random(seed);
            int deep = 0, bare = 0;
            for (int k = 0; k < 60_000; k++) {
                int x = r.nextInt(12_000) - 6000, z = r.nextInt(12_000) - 6000, y = PACK_FLOOR + 2 + r.nextInt(140);
                int contact = caves.layers().contact(x, z);
                Kind warm = caves.at(x, y, z, false, GROUND), cold = caves.at(x, y, z, true, GROUND);
                String where = "seed " + seed + " at " + x + " " + y + " " + z;
                if (y >= contact) {
                    assertTrue(warm != Kind.GLOWWORM && cold == warm, where);
                    // the edge strays by STRAY at most, the contact is a block ragged
                    if (x > 400 + PaintedRock.STRAY || GROUND - (y + 1) < PlantCaves.MIN_DEPTH) assertEquals(Kind.NONE, warm, where);
                    else if (x < 400 - PaintedRock.STRAY && y > contact) assertEquals(Kind.PAINTED, warm, where);
                } else {
                    assertEquals(Kind.NONE, cold, "glowworms under a cold land, " + where);
                    assertTrue(warm != Kind.PAINTED, where);
                    deep++;
                    if (warm == Kind.NONE) bare++;
                }
            }
            double share = bare / (double) deep;
            assertTrue(share > 0.08 && share < 0.28, "seed " + seed + ": the glowworms leave " + share + " of the dark rock bare");
        }
    }

    /** Each has its own switch in the world's settings; without the paint the rock itself stays plain too. */
    @Test
    void switches() {
        LandCaves off = caves(1, false, false), glow = caves(1, false, true), paint = caves(1, true, false);
        Random r = new Random(2);
        int worms = 0, painted = 0;
        for (int k = 0; k < 20_000; k++) {
            int x = r.nextInt(6000) - 3000, z = r.nextInt(6000) - 3000, y = PACK_FLOOR + 2 + r.nextInt(140);
            assertEquals(Kind.NONE, off.at(x, y, z, false, GROUND));
            Kind g = glow.at(x, y, z, false, GROUND), p = paint.at(x, y, z, false, GROUND);
            assertTrue(g != Kind.PAINTED && p != Kind.GLOWWORM);
            if (g == Kind.GLOWWORM) worms++;
            if (p == Kind.PAINTED) painted++;
        }
        assertTrue(worms > 1000 && painted > 1000, worms + " and " + painted);
        assertEquals(null, off.paintedRock());
        assertFalse(glow.dry(-500, 0));
        assertTrue(paint.dry(-500, 0) && paint.dry(200, 0) && !paint.dry(900, 0));
    }
}
