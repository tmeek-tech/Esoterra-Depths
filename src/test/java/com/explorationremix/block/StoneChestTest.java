package com.explorationremix.block;

import com.explorationremix.client.render.StoneChestRenderer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The stone chest's lid (0.30.0): it slides open over its ticks and shut over its own, and as it opens it slides back
 * from flush with the box to its full slide, never back the way it came, easing in and out, its pace wavering on the
 * way as stone catches on stone.
 */
class StoneChestTest {
    @Test
    void theLidOpensInItsTicksAndShutsInItsOwn() {
        StoneChestBlockEntity.Lid lid = new StoneChestBlockEntity.Lid();
        lid.open = true;
        int ticks = 0;
        while (lid.now < 1.0F && ticks < 100) {
            lid.tick();
            ticks++;
        }
        assertEquals(StoneChestBlockEntity.OPEN_TICKS, ticks);
        lid.open = false;
        ticks = 0;
        while (lid.now > 0.0F && ticks < 100) {
            lid.tick();
            ticks++;
        }
        // a float's steps of a fourteenth may leave a hair over nothing for one tick more
        assertTrue(ticks == StoneChestBlockEntity.CLOSE_TICKS || ticks == StoneChestBlockEntity.CLOSE_TICKS + 1, ticks + " ticks to shut");
        assertTrue(StoneChestBlockEntity.OPEN_TICKS > 10 && StoneChestBlockEntity.CLOSE_TICKS > 10, "a stone lid is slower than a wooden one");
    }

    @Test
    void theLidSlidesBackSteadilyEasingInAndOutAndWavering() {
        assertEquals(0.0F, StoneChestRenderer.slide(0.0F), 1e-6F);
        assertEquals(7.0F, StoneChestRenderer.slide(1.0F), 1e-5F);
        int n = 1000;
        float last = 0.0F, lastPace = 0.0F;
        int slowings = 0;
        boolean slowing = false;
        for (int i = 1; i <= n; i++) {
            float s = StoneChestRenderer.slide(i / (float) n);
            float pace = (s - last) * n;
            assertTrue(pace >= 0.0F, "the lid slid back toward shut at " + i / (float) n);
            if (pace < lastPace && !slowing) {
                slowings++;
                slowing = true;
            } else if (pace > lastPace) slowing = false;
            last = s;
            lastPace = pace;
        }
        // it starts and ends slow: its first and last hundredths cover little of the slide
        assertTrue(StoneChestRenderer.slide(0.01F) < 0.01F && 7.0F - StoneChestRenderer.slide(0.99F) < 0.01F, "no easing");
        // and on the way its pace drops back more than once (its final easing is one more)
        assertTrue(slowings >= 3, "its pace wavered " + slowings + " times");
    }
}
