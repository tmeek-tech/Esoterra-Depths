package com.explorationremix.client.dh;

import com.explorationremix.world.gen.FarLand.Pace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What far land is made while the player stands, moves and flies ({@link FarPace}, 0.49.9). */
class FarPaceTest {
    private static final double SPRINT_JUMPING = 7.1, FLIGHT = 10.9, SPRINT_FLIGHT = 21.8, ROCKETS = 33;

    @Test
    void aNewViewComesWideFirst() {
        for (double speed : new double[]{0, SPRINT_JUMPING, FLIGHT}) assertEquals(Pace.WIDE_FIRST, FarPace.choose(speed, true, false));
    }

    @Test
    void whereDistantHorizonsWouldPauseRoughLandGoesOn() {
        for (double speed : new double[]{SPRINT_FLIGHT, ROCKETS}) assertEquals(Pace.ROUGH_ONLY, FarPace.choose(speed, true, false));
        for (double speed : new double[]{0, FLIGHT, SPRINT_FLIGHT}) for (boolean pauses : new boolean[]{true, false}) assertEquals(Pace.ROUGH_ONLY, FarPace.choose(speed, pauses, true));
    }

    /** With its own pause turned off, Distant Horizons makes chunks in flight too. */
    @Test
    void aPlayerWhoTurnedThePauseOffGetsChunksToo() {
        assertEquals(Pace.WIDE_FIRST, FarPace.choose(SPRINT_FLIGHT, false, false));
    }
}
