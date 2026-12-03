package com.explorationremix.client.player;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The numbers of players' third-person moves (2026-12-03). */
class PlayerMovesTest {
    @Test
    void aLandingCrouchesDeeperTheLongerTheDropAndAStepNotAtAll() {
        assertEquals(0.0F, PlayerMoves.landing(0.5, true));
        assertEquals(0.0F, PlayerMoves.landing(1.2, true));
        assertEquals(0.0F, PlayerMoves.landing(1.2, false));
        assertEquals(PlayerMoves.DIP, PlayerMoves.landing(2.0, false));
        assertEquals(PlayerMoves.DIP, PlayerMoves.landing(30.0, false));
        float last = 0.0F;
        for (double drop = PlayerMoves.LAND_MIN; drop <= 20.0; drop += 0.25) {
            float d = PlayerMoves.landing(drop, true);
            assertTrue(d >= last, "a longer drop crouches less at " + drop);
            assertTrue(d > 0.0F && d <= 0.85F + 1.0E-6F, "crouch " + d + " at " + drop);
            last = d;
        }
        // a five-block drop already bends the knees well
        assertTrue(PlayerMoves.landing(5.0, true) > 0.6F);
    }

    @Test
    void aLandingGoesDownQuicklyAndComesUpSlowly() {
        assertEquals(0.0F, PlayerMoves.landEnv(0.0F));
        assertEquals(0.0F, PlayerMoves.landEnv(1.0F));
        assertEquals(1.0F, PlayerMoves.landEnv(PlayerMoves.LAND_DOWN), 1.0E-5F);
        float last = 0.0F;
        for (float u = 0.01F; u <= PlayerMoves.LAND_DOWN; u += 0.01F) {
            float v = PlayerMoves.landEnv(u);
            assertTrue(v >= last, "going down, it rose at " + u);
            last = v;
        }
        for (float u = PlayerMoves.LAND_DOWN + 0.01F; u < 1.0F; u += 0.01F) {
            float v = PlayerMoves.landEnv(u);
            assertTrue(v <= last + 1.0E-6F, "coming up, it sank at " + u);
            last = v;
        }
        // it hits fast: half way down within a third of its way down
        assertTrue(PlayerMoves.landEnv(PlayerMoves.LAND_DOWN / 3.0F) > 0.5F);
        assertTrue(PlayerMoves.landTime(1.0F) > PlayerMoves.landTime(0.3F));
    }

    @Test
    void aFallPutsTheArmsOutAndALongOneWavesThem() {
        assertEquals(0.0F, PlayerMoves.arms(0.9));
        assertTrue(PlayerMoves.arms(1.25) < 0.15F, "a jump's fall holds the arms out");
        assertEquals(1.0F, PlayerMoves.arms(4.0));
        assertEquals(0.0F, PlayerMoves.flail(3.0));
        assertEquals(1.0F, PlayerMoves.flail(12.0));
    }

    @Test
    void theWeightIsHeldOnAFootAWhileAndEachPlayersOwn() {
        long seed = 1234567L;
        int held = 0, n = 2000;
        float lastSide = PlayerMoves.shift(0.0F, seed);
        int changes = 0;
        for (int i = 0; i < n; i++) {
            float s = PlayerMoves.shift(i * 0.5F, seed);
            assertTrue(s >= -1.0F && s <= 1.0F);
            if (s == -1.0F || s == 1.0F || s == 0.0F || s == -0.5F || s == 0.5F) held++;
            if (Math.abs(s - lastSide) > 0.4F) {
                changes++;
                lastSide = s;
            }
        }
        // held for most of each spell, shifted now and then
        assertTrue(held > n * 0.7, "the weight is held only " + held + " of " + n);
        assertTrue(changes >= 3, "the weight shifted only " + changes + " times in fifty seconds");
        boolean differs = false;
        for (int i = 0; i < 400 && !differs; i++) differs = PlayerMoves.shift(i, 1L) != PlayerMoves.shift(i, 99L);
        assertTrue(differs, "two players shift their weight alike");
        assertEquals(PlayerMoves.shift(321.5F, seed), PlayerMoves.shift(321.5F, seed));
    }

    @Test
    void handOverHandKeepsToTheHeightAndBitesComeEachFourTicks() {
        assertEquals(0.0F, PlayerMoves.climb(0.0), 1.0E-6F);
        assertEquals(1.0F, PlayerMoves.climb(PlayerMoves.CLIMB_ROUND / 4.0), 1.0E-5F);
        assertEquals(PlayerMoves.climb(2.3), PlayerMoves.climb(2.3 + PlayerMoves.CLIMB_ROUND), 1.0E-4F);
        assertEquals(0.0F, PlayerMoves.bite(0.0F), 1.0E-6F);
        assertEquals(1.0F, PlayerMoves.bite(2.0F), 1.0E-6F);
        assertEquals(0.0F, PlayerMoves.bite(4.0F), 1.0E-5F);
        float b = PlayerMoves.breath(10.0F, 5L);
        assertTrue(b >= -1.0F && b <= 1.0F);
        assertNotEquals(PlayerMoves.breath(10.0F, 5L), PlayerMoves.breath(30.0F, 5L));
    }

    @Test
    void aBlowsSideIsSeenFromTheBody() {
        // facing south (+z), its right hand is to the west (-x)
        float[] ahead = PlayerMoves.from(0.0, 3.0, 0.0F);
        assertEquals(1.0F, ahead[0], 1.0E-5F);
        assertEquals(0.0F, ahead[1], 1.0E-5F);
        float[] right = PlayerMoves.from(-2.0, 0.0, 0.0F);
        assertEquals(0.0F, right[0], 1.0E-5F);
        assertEquals(1.0F, right[1], 1.0E-5F);
        // facing west (yaw 90), a blow from the north is on its right
        float[] north = PlayerMoves.from(0.0, -1.0, 90.0F);
        assertEquals(1.0F, north[1], 1.0E-5F);
        float[] none = PlayerMoves.from(0.0, 0.0, 45.0F);
        assertEquals(1.0F, none[0]);
    }
}
