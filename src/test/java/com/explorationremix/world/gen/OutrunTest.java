package com.explorationremix.world.gen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When no more land is begun for a player in flight, and when it comes again ({@link Outrun}). */
class OutrunTest {
    private static final int TICK = 50;
    private long now = 1_000_000;
    private double x;
    private boolean bare;
    private int asked, turned;
    private final Outrun way = new Outrun(now, 0, 0);

    /** So many ms of flight at so many blocks a second. */
    private void fly(int ms, double speed) {
        for (int t = 0; t < ms; t += TICK) {
            now += TICK;
            x += speed * TICK / 1000;
            if (way.tick(now, x, 0, () -> { asked++; return bare; })) turned++;
        }
    }

    @Test
    void landKeepsComingToAWalkerWhateverIsThere() {
        bare = true;
        fly(60_000, 7);
        assertFalse(way.alone());
        assertEquals(0, asked, "nobody has to look round a walker");
    }

    @Test
    void landKeepsComingToAFlyerItKeepsUpWith() {
        fly(60_000, 22);
        assertFalse(way.alone());
        bare = true;                            // a gap shorter than the wait
        fly(Outrun.LATE - TICK, 22);
        bare = false;
        fly(1000, 22);
        assertFalse(way.alone());
        assertEquals(0, turned);
    }

    @Test
    void anOutrunFlyerIsLeftAloneUntilTheySlowDown() {
        fly(3000, 22);
        bare = true;
        fly(Outrun.LATE - TICK, 22);
        assertFalse(way.alone());
        fly(TICK, 22);
        assertTrue(way.alone());
        fly(5000, 22);
        assertTrue(way.alone());
        assertEquals(1, way.wayX(), 1e-9);
        fly(1000, 0);
        assertFalse(way.alone(), "it is made again within a second of a stop");
        assertEquals(2, turned);
    }

    @Test
    void aHitchOfThePlayersGameIsNoStop() {
        bare = true;
        fly(5000, 22);
        assertTrue(way.alone());
        for (int i = 0; i < 40; i++) {
            fly(450, 0);                        // it stands still and sends nothing,
            fly(TICK, 220);                     // then all of it at once
            fly(700, 22);
        }
        assertTrue(way.alone());
        assertEquals(1, turned);
    }

    @Test
    void landMadeBeforeComesAtOnce() {
        bare = true;
        fly(5000, 22);
        assertTrue(way.alone());
        way.landAhead();
        fly(TICK, 22);
        assertFalse(way.alone());
        fly(Outrun.LATE, 22);
        assertTrue(way.alone(), "but not for ever, if it was one chunk only");
    }

    @Test
    void itIsTriedAgainOnALongWay() {
        bare = true;
        fly(5000, 22);
        assertTrue(way.alone());
        int tries = 0, ticks = 0;
        for (int t = 0; t < 320_000; t += TICK) {
            int before = turned;
            fly(TICK, 22);
            if (!way.alone()) ticks++;
            if (turned > before && !way.alone()) tries++;
        }
        assertEquals(5, tries);
        assertTrue(ticks * TICK <= tries * (Outrun.LATE + TICK), "a thirtieth of the way at most: " + ticks);
    }
}
