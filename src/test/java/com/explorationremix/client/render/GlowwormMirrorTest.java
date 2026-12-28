package com.explorationremix.client.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the lakes mirror the glowworms' lights ({@link GlowwormMirror}): where a mirror would, and by how much. */
class GlowwormMirrorTest {
    /** The angle in is the angle out: seen from the image, the eye and the light stand equally steep. */
    @Test
    void imagesLieWhereAMirrorShowsThem() {
        double water = -53.1;
        for (double eye = -52.5; eye < -30; eye += 1.7) for (double light = -51; light < -20; light += 2.3) {
            double across = 30, t = GlowwormMirror.mirrored(eye, light, water);
            assertTrue(t > 0 && t < 1, "" + t);
            assertEquals((eye - water) / (t * across), (light - water) / ((1 - t) * across), 1e-9);
        }
        // eye and light equally high: halfway between them
        assertEquals(0.5, GlowwormMirror.mirrored(-50, -50, water), 1e-12);
    }

    /** Water and oil mirror little straight down and much at a low angle, black oil more than water at every one. */
    @Test
    void brighterAtALowAngle() {
        for (boolean oil : new boolean[]{false, true}) {
            float last = 2;
            for (float low = 0; low <= 1; low += 0.05F) {
                float given = GlowwormMirror.given(low, oil);
                assertTrue(given > 0 && given <= 1 && given < last, oil + " " + low + ": " + given);
                if (oil) assertTrue(given > GlowwormMirror.given(low, false), low + ": " + given);
                last = given;
            }
        }
        assertTrue(GlowwormMirror.given(0.05F, false) > 3 * GlowwormMirror.given(1, false));
        assertTrue(GlowwormMirror.given(0.05F, true) > 1.3F * GlowwormMirror.given(1, true));
    }
}
