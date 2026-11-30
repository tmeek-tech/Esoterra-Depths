package com.explorationremix.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Upper Caves' crickets (0.20.9): the chorus plays only well underground and is softer in a tight tunnel than in a
 * big cave. (The crickets near you, which went quiet as you came close, went in 0.28.1: they read as birds.)
 */
class UpperCaveSoundsTest {
    @Test
    void theChorusPlaysOnlyWellUnderground() {
        assertEquals(0, UpperCaveSounds.underground(15, 0), "on the surface");
        assertEquals(0, UpperCaveSounds.underground(15, 30), "under a skylight");
        assertEquals(0, UpperCaveSounds.underground(0, 4), "a few blocks under the ground");
        assertEquals(0, UpperCaveSounds.underground(9, 20), "in a cave's mouth, the daylight reaching in");
        assertEquals(1, UpperCaveSounds.underground(0, 40), 1e-6, "deep in a cave");
        assertEquals(1, UpperCaveSounds.underground(2, 14), 1e-6, "past the mouth, ground well over it");
        // between the two it fades, a little more with each block of ground and each step out of the light
        float last = 0;
        for (int depth = 6; depth <= 14; depth++) {
            float u = UpperCaveSounds.underground(0, depth);
            assertTrue(u >= last, "deeper is never quieter: " + depth);
            last = u;
        }
        last = 0;
        for (int sky = 7; sky >= 2; sky--) {
            float u = UpperCaveSounds.underground(sky, 30);
            assertTrue(u >= last, "darker is never quieter: " + sky);
            last = u;
        }
    }

    @Test
    void theChorusIsSofterInATightTunnel() {
        float tunnel = UpperCaveSounds.roomGain(0.08F), hall = UpperCaveSounds.roomGain(0.7F);
        assertEquals(1, hall, 1e-6, "full in a big cave");
        assertTrue(tunnel > 0.5F && tunnel < 0.6F, "about half in a tight tunnel: " + tunnel);
    }
}
