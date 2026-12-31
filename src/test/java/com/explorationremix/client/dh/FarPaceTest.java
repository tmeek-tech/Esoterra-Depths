package com.explorationremix.client.dh;

import com.explorationremix.world.gen.FarLand.Pace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What far land is made while the player stands, moves and flies ({@link FarPace}, 0.49.9). */
class FarPaceTest {
    private static final double SPRINT_JUMPING = 7.1, FLIGHT = 10.9, SPRINT_FLIGHT = 21.8, ROCKETS = 33;

    @Test
    void aNewViewComesWideFirst() {
        for (double speed : new double[]{0, SPRINT_JUMPING, FLIGHT}) assertEquals(Pace.WIDE_FIRST, FarPace.choose(speed, true, false, false));
    }

    /** What is made of chunks in fast flight is left behind before it is done. */
    @Test
    void inFastFlightOnlyRoughLandIsMade() {
        for (double speed : new double[]{SPRINT_FLIGHT, ROCKETS}) {
            assertEquals(Pace.ROUGH_ONLY, FarPace.choose(speed, true, false, false));
            for (boolean pauses : new boolean[]{true, false}) assertEquals(Pace.ROUGH_ONLY, FarPace.choose(speed, pauses, true, false));
        }
    }

    @Test
    void whileTheServerIsBehindTheNearLandGoesOnOnIdleCores() {
        for (double speed : new double[]{0, SPRINT_JUMPING, FLIGHT}) for (boolean pauses : new boolean[]{true, false}) assertEquals(Pace.IDLE_CORES, FarPace.choose(speed, pauses, true, false));
    }

    /** The game's own chunks come before those of far land. */
    @Test
    void chunksInThePlayersViewComeFirst() {
        for (double speed : new double[]{0, SPRINT_JUMPING, FLIGHT}) for (boolean pauses : new boolean[]{true, false}) assertEquals(Pace.IDLE_CORES, FarPace.choose(speed, pauses, false, true));
        assertEquals(Pace.ROUGH_ONLY, FarPace.choose(SPRINT_FLIGHT, true, false, true));
    }

    private static final long SECOND = 1_000_000_001L;

    /** Second by second: how many pieces there is room for on a computer of 12 cores, where {@code making} were in the making and all of the game took {@code busy} cores. */
    private static final class Computer {
        final FarPace.Room room = new FarPace.Room();
        long now = -5 * SECOND, took;

        int after(double seconds, int making, double busy, double all) {
            now += (long) (seconds * SECOND);
            took += (long) (seconds * busy * SECOND);
            return room.at(now, making, 12, () -> took, () -> all);
        }
    }

    @Test
    void aQuarterOfTheComputerStaysFreeForTheGame() {
        Computer c = new Computer();
        assertEquals(0, c.after(0, 0, 0, 0.5), "nothing to compare the first look with");
        assertEquals(5, c.after(1, 5, 3.6, 0.3));
        // five pieces take seven cores and a half more, so three have to go
        assertEquals(2, c.after(1, 2, 11.1, 0.925));
        // every core at work, as while the game makes its own chunks: those two are the last
        assertTrue(c.after(1, 0, 12, 1) < 0);
        assertTrue(c.after(1, 0, 12, 1) < 0);
    }

    /** A piece that is done just before a look took its share of that second. */
    @Test
    void whatWasInTheMakingCountsForAsLongAsItWas() {
        Computer c = new Computer();
        c.after(0, 1, 0, 0.7);
        assertEquals(0, c.after(0.9, 0, 9.2, 0.7), "a second is not over");
        assertEquals(1, c.after(0.2, 0, 3.6, 0.3));
    }

    /** Another mod that asked just before leaves Java the load of a few ms: all of it, or none. */
    @Test
    void aLoadToldOfAFewMsDoesNotStopTheLand() {
        Computer c = new Computer();
        c.after(0, 0, 0, 0);
        for (int i = 0; i < 60; i++) {
            int room = c.after(1, 0, 6, i % 2);
            assertTrue(room == 2 || room == 3, "six of twelve cores are at work and three stay free: room for " + room);
        }
    }

    @Test
    void anotherProgramTakesItsShareAfterAWhile() {
        Computer c = new Computer();
        c.after(0, 0, 0, 0);
        assertEquals(6, c.after(1, 0, 2.9, 0.24));
        int room = 0;
        for (int i = 0; i < 30; i++) room = c.after(1, 0, 2.9, 0.55);
        assertEquals(2, room);
    }

    @Test
    void aLoadThatNobodyKnowsLeavesNoRoom() {
        FarPace.Room room = new FarPace.Room();
        for (int i = 0; i < 4; i++) assertEquals(0, room.at(i * SECOND, 0, 12, () -> -1, () -> 0.1));
        // the game's own time is enough
        room.at(4 * SECOND, 0, 12, () -> 0, () -> -1);
        assertEquals(3, room.at(5 * SECOND, 0, 12, () -> 6 * SECOND - 9, () -> -1));
    }

    @Test
    void whereDistantHorizonsWouldPauseRoughLandGoesOn() {
        assertTrue(Pace.IDLE_CORES.isPause() && Pace.ROUGH_ONLY.isPause());
        assertFalse(Pace.NEAR_FIRST.isPause() || Pace.WIDE_FIRST.isPause());
    }

    /** With its own pause turned off, Distant Horizons makes chunks in flight too. */
    @Test
    void aPlayerWhoTurnedThePauseOffGetsChunksToo() {
        assertEquals(Pace.WIDE_FIRST, FarPace.choose(SPRINT_FLIGHT, false, false, false));
    }
}
