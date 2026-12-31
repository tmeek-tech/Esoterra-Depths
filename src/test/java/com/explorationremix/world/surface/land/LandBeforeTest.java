package com.explorationremix.world.surface.land;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LandBeforeTest {
    /** A chunk's heights come back out of its file as they went in, those under zero too. */
    @Test
    void heightsAreSavedWhole() {
        Random r = new Random(5);
        short[] high = new short[256];
        for (int i = 0; i < 256; i++) high[i] = (short) (r.nextInt(1300) - 784);
        long[] four = LandBefore.pack(high);
        assertEquals(64, four.length);
        assertArrayEquals(high, LandBefore.unpack(four));
    }
}
