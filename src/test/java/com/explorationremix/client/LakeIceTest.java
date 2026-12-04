package com.explorationremix.client;

import com.explorationremix.client.LakeIce.Kind;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lake ice (0.28.1, Taran: "make the ice cracking noises only play when you're over a lake"): the ice cracks and sings
 * only while the player is on a frozen lake's ice or just over it (card pick "On the ice"), never on a rock standing in
 * the lake, on the shore, swimming in a hole, or over a frozen puddle; and it cracks more as they walk or run on it (card
 * pick "More when you run or land").
 */
class LakeIceTest {
    /** The water's top: a lake from x, z -6 to 6, its ice at y 63, stone under the water from y 60 down. */
    private static final int ICE = 63;

    /** A world of stone to y 59 and air from y 64, with whatever lies between given block by block. */
    private static final class World implements LakeIce.Blocks {
        final Map<Long, Kind> blocks = new HashMap<>();

        World set(int x, int y, int z, Kind k) {
            blocks.put(key(x, y, z), k);
            return this;
        }

        /** A frozen lake from -r to r round x z 0 0: water from y 60 to 62, ice on top. */
        World lake(int r) {
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    for (int y = 60; y < ICE; y++) set(x, y, z, Kind.WATER);
                    set(x, ICE, z, Kind.ICE);
                }
            }
            return this;
        }

        @Override
        public Kind kind(int x, int y, int z) {
            Kind k = blocks.get(key(x, y, z));
            if (k != null) return k;
            return y < ICE + 1 ? Kind.SOLID : Kind.PASS;
        }

        private static long key(int x, int y, int z) { return ((long) x & 0xFFFFF) << 40 | ((long) y & 0xFFFFF) << 20 | ((long) z & 0xFFFFF); }
    }

    private static boolean over(World w, int x, int feet, int z) {
        int y = LakeIce.iceUnder(w, x, feet, z, LakeIceSounds.ABOVE);
        return y != LakeIce.NONE && LakeIce.lake(w, x, y, z, LakeIceSounds.REACH, LakeIceSounds.LAKE);
    }

    @Test
    void standingOnTheLakeIsOverIt() {
        World w = new World().lake(6);
        assertEquals(ICE, LakeIce.iceUnder(w, 0, ICE + 1, 0, LakeIceSounds.ABOVE));
        assertTrue(over(w, 0, ICE + 1, 0));
        assertTrue(over(w, 6, ICE + 1, -6), "at its edge too");
    }

    @Test
    void justOverTheIceCountsButNotHigher() {
        World w = new World().lake(6);
        // jumping, or up to three blocks of air under the feet
        for (int up = 1; up <= LakeIceSounds.ABOVE + 1; up++) assertTrue(over(w, 2, ICE + up, 2), up + " over the ice");
        assertFalse(over(w, 2, ICE + LakeIceSounds.ABOVE + 2, 2), "higher than that: a ledge over the lake");
    }

    @Test
    void snowOnTheIceIsStillTheLake() {
        World w = new World().lake(6).set(1, ICE + 1, 1, Kind.PASS);
        assertTrue(over(w, 1, ICE + 1, 1), "feet in the snow lying on it");
    }

    @Test
    void notOnRockShoreOrWater() {
        World w = new World().lake(6);
        // a rock standing up out of the lake
        w.set(3, ICE, 3, Kind.SOLID).set(3, ICE + 1, 3, Kind.SOLID);
        assertFalse(over(w, 3, ICE + 2, 3), "on a rock in the lake");
        assertFalse(over(w, 9, ICE + 1, 0), "on the shore");
        // a hole in the ice, the player swimming in it
        w.set(-2, ICE, -2, Kind.WATER);
        assertFalse(over(w, -2, ICE, -2), "swimming in a hole");
        // under the lake there is no lake ice
        assertFalse(over(w, 0, 61, 0), "under the ice");
    }

    @Test
    void iceOnDryGroundIsNoLake() {
        World w = new World();
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) w.set(x, ICE, z, Kind.ICE);
        assertEquals(LakeIce.NONE, LakeIce.iceUnder(w, 0, ICE + 1, 0, LakeIceSounds.ABOVE), "ice laid on stone");
    }

    @Test
    void thickAndThinIce() {
        World w = new World().lake(6);
        // two blocks of ice over the water is still the lake
        w.set(0, ICE - 1, 0, Kind.ICE);
        assertTrue(LakeIce.lakeIce(w, 0, ICE, 0));
        // three is a berg standing in it, not the lake's skin
        w.set(0, ICE + 1, 0, Kind.ICE);
        assertFalse(LakeIce.lakeIce(w, 0, ICE + 1, 0));
        // Immersive Weathering's thin ice holds its water in its own block
        World thin = new World();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) thin.set(x, ICE, z, Kind.WET_ICE).set(x, ICE - 1, z, Kind.WATER);
        assertTrue(over(thin, 0, ICE + 1, 0));
    }

    @Test
    void aFrozenPuddleStaysQuiet() {
        // three by three: nine blocks of lake ice, too few
        assertFalse(over(new World().lake(1), 0, ICE + 1, 0));
        // four by three is a lake
        World w = new World().lake(1);
        for (int z = -1; z <= 1; z++) w.set(2, 60, z, Kind.WATER).set(2, 61, z, Kind.WATER).set(2, 62, z, Kind.WATER).set(2, ICE, z, Kind.ICE);
        assertTrue(over(w, 0, ICE + 1, 0));
        // a long frozen stream, three wide, is a lake along its length
        World stream = new World();
        for (int x = -20; x <= 20; x++) for (int z = -1; z <= 1; z++) stream.set(x, 62, z, Kind.WATER).set(x, ICE, z, Kind.ICE);
        assertTrue(over(stream, 0, ICE + 1, 0));
    }

    @Test
    void walkingOnItCracksItMoreOften() {
        assertEquals(1, LakeIce.pace(0, true), 1e-6, "standing still");
        assertEquals(2, LakeIce.pace(0.216, true), 0.1, "walking");
        assertEquals(2, LakeIce.pace(0.45, true), 1e-6, "sliding fast on it: no more than walking");
        assertEquals(1, LakeIce.pace(0.6, false), 1e-6, "flying over it: no weight on the ice");
        // standing, a crack every 12 to 30 seconds (since 0.38.3; 7 to 21 before); walking, half that
        assertEquals(12, LakeIceSounds.CRACK_MIN / 20.0 / LakeIce.pace(0, true), 1e-6);
        assertEquals(15, (LakeIceSounds.CRACK_MIN + LakeIceSounds.CRACK_SPAN) / 20.0 / LakeIce.pace(0.25, true), 1e-6);
        // the song every one to two minutes
        assertEquals(60, LakeIceSounds.SONG_MIN / 20.0, 1e-6);
        assertEquals(120, (LakeIceSounds.SONG_MIN + LakeIceSounds.SONG_SPAN) / 20.0, 1e-6);
    }
}
