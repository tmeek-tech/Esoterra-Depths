package com.explorationremix.registry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What worlds from older versions hold that the mod no longer has turns into. */
class ERRemapsTest {
    @Test
    void aBarrierRuneBecomesACleaveRuneAndItsGlassGoesQuietly() {
        // 0.26.6 (Taran: "get rid of the barrier rune")
        assertEquals("explorationremix:rune_cleave", ERRemaps.itemTo("rune_barrier"));
        assertEquals("", ERRemaps.blockTo("rune_barrier"));
        assertNull(ERRemaps.itemTo("rune_cleave"), "a rune the mod still has is no old one");
        assertNull(ERRemaps.blockTo("rune_ice"));
    }
}
