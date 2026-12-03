package com.explorationremix.rune.tool;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where Skyward sets its holder down (0.35.9; Taran's card answer: "Straight above you"): the top of their own column when
 * it is ground to stand on; else the nearest dry ground round it within reach, by straight distance; else afloat on the
 * water over them; else nowhere.
 */
class SkywardLandingTest {
    /** A made-up surface: every column water at height 63 unless set otherwise, all loaded unless left out. */
    static final class Surface implements SkywardLanding.Ground {
        final Map<Long, Double> ground = new HashMap<>();
        final Set<Long> unloaded = new HashSet<>();
        final Set<Long> asked = new HashSet<>();
        boolean sea = true;
        int seaTop = 64;

        static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xFFFFFFFFL); }

        Surface dry(int x, int z, double feet) {
            ground.put(key(x, z), feet);
            return this;
        }

        @Override
        public boolean loaded(int x, int z) { return !unloaded.contains(key(x, z)); }

        @Override
        public int top(int x, int z) {
            Double y = ground.get(key(x, z));
            return y != null ? (int) Math.floor(y) : seaTop;
        }

        @Override
        public double stand(int x, int top, int z) {
            asked.add(key(x, z));
            Double y = ground.get(key(x, z));
            return y == null ? Double.NaN : y;
        }

        @Override
        public boolean water(int x, int top, int z) { return sea && !ground.containsKey(key(x, z)); }
    }

    @Test
    void itsOwnColumnFirst() {
        Surface s = new Surface().dry(10, -4, 71.0).dry(11, -4, 70.0);
        SkywardLanding.Spot spot = SkywardLanding.find(s, 10, -4, Skyward.REACH);
        assertNotNull(spot);
        assertEquals(10.5, spot.x());
        assertEquals(-3.5, spot.z());
        assertEquals(71.0, spot.y());
        assertFalse(spot.afloat());
        assertEquals(1, s.asked.size(), "no need to look further than its own column");
    }

    @Test
    void overWaterTheNearestDryGroundByStraightDistance() {
        // (3, 3) is on the third ring out, (0, 4) on the fourth, but nearer: 4 blocks against 4.24
        Surface s = new Surface().dry(3, 3, 65.0).dry(0, 4, 66.0).dry(-9, 0, 64.0);
        SkywardLanding.Spot spot = SkywardLanding.find(s, 0, 0, Skyward.REACH);
        assertNotNull(spot);
        assertEquals(0.5, spot.x());
        assertEquals(4.5, spot.z());
        assertEquals(66.0, spot.y());
        assertFalse(spot.afloat());
        // and it stops looking once no ring further out could hold anything nearer
        for (long k : s.asked) {
            int x = (int) (k >> 32), z = (int) k;
            assertTrue(Math.max(Math.abs(x), Math.abs(z)) <= 4, "asked no further than the fourth ring: " + x + ", " + z);
        }
    }

    @Test
    void openSeaWithNoGroundInReachFloatsOnTheWater() {
        Surface s = new Surface().dry(Skyward.REACH + 1, 0, 64.0);
        SkywardLanding.Spot spot = SkywardLanding.find(s, 0, 0, Skyward.REACH);
        assertNotNull(spot);
        assertTrue(spot.afloat(), "afloat");
        assertEquals(0.5, spot.x());
        assertEquals(0.5, spot.z());
        assertTrue(spot.y() < s.seaTop && spot.y() > s.seaTop - 1.0, "the feet just under the water's top: " + spot.y());
    }

    @Test
    void groundJustPastTheReachDoesNotCountButJustInsideDoes() {
        int r = Skyward.REACH;
        // a corner of the square at the reach is further than the reach: never taken
        Surface corner = new Surface().dry(r, r, 64.0);
        corner.sea = false;
        assertNull(SkywardLanding.find(corner, 0, 0, r), "nowhere: the corner is " + Math.sqrt(2) * r + " blocks off");
        Surface edge = new Surface().dry(r, 0, 64.0);
        SkywardLanding.Spot spot = SkywardLanding.find(edge, 0, 0, r);
        assertNotNull(spot);
        assertEquals(r + 0.5, spot.x());
    }

    @Test
    void unloadedColumnsAreNeverLandedIn() {
        Surface s = new Surface().dry(2, 0, 64.0).dry(5, 0, 64.0);
        s.unloaded.add(Surface.key(2, 0));
        SkywardLanding.Spot spot = SkywardLanding.find(s, 0, 0, Skyward.REACH);
        assertNotNull(spot);
        assertEquals(5.5, spot.x(), "the loaded one");
        // its own column unloaded and nothing round it: nowhere, not even afloat
        Surface none = new Surface();
        none.unloaded.add(Surface.key(0, 0));
        assertNull(SkywardLanding.find(none, 0, 0, 0));
    }

    @Test
    void neitherGroundNorWaterIsNowhere() {
        Surface s = new Surface();
        s.sea = false;
        assertNull(SkywardLanding.find(s, 0, 0, 8), "lava or the like everywhere: it does not lift you");
    }
}
