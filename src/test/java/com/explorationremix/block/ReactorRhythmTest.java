package com.explorationremix.block;

import com.explorationremix.block.ReactorPitchblendeBlock.Rhythm;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The clock of the Pitchblende Hollows' reactors (0.47.0): awake for one part in six of every turn, as the one at Oklo was
 * (half an hour in every three; Meshik and others, 2004), all of them together, and lit no longer than they are awake.
 */
class ReactorRhythmTest {
    @Test
    void awakeForOnePartInSix() {
        assertEquals(1 / 6.0, Rhythm.AWAKE_FOR / (double) Rhythm.TURN, 1e-9);
        int awake = 0;
        for (long t = -Rhythm.TURN; t < Rhythm.TURN; t++) if (Rhythm.awake(t)) awake++;
        assertEquals(2 * Rhythm.AWAKE_FOR, awake, "before the clock's start as after it");
        assertTrue(Rhythm.awake(0) && Rhythm.awake(Rhythm.AWAKE_FOR - 1) && !Rhythm.awake(Rhythm.AWAKE_FOR) && !Rhythm.awake(-1));
    }

    @Test
    void untilChangeLandsOnTheNextChange() {
        for (long t : new long[]{0, 1, 999, 1000, 1001, 5999, 6000, -1, 123456789L}) {
            int n = Rhythm.untilChange(t);
            assertTrue(n >= 1, "at " + t);
            assertEquals(Rhythm.awake(t), Rhythm.awake(t + n - 1), "no change before it, at " + t);
            assertNotEquals(Rhythm.awake(t), Rhythm.awake(t + n), "a change then, at " + t);
        }
    }

    @Test
    void theGlowComesUpAndDiesDown() {
        assertEquals(0, Rhythm.glow(0), 1e-6);
        assertEquals(1, Rhythm.glow(Rhythm.AWAKE_FOR / 2.0), 1e-6);
        assertEquals(0, Rhythm.glow(Rhythm.AWAKE_FOR + 80), 1e-6);
        assertEquals(0, Rhythm.glow(Rhythm.TURN - 1), 1e-6);
        float last = Rhythm.glow(-1);
        for (double t = 0; t < Rhythm.TURN; t += 0.5) {
            float now = Rhythm.glow(t);
            assertTrue(now >= 0 && now <= 1 && Math.abs(now - last) < 0.02, "no jump at " + t);
            last = now;
        }
    }
}
