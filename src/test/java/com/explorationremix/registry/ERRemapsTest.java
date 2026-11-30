package com.explorationremix.registry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What worlds from older versions hold that the mod no longer has turns into. */
class ERRemapsTest {
    @Test
    void aBarrierRuneBecomesACleaveRuneAndItsGlassGoesQuietly() {
        // 0.27.0 (Taran: "get rid of the barrier rune")
        assertEquals("explorationremix:rune_cleave", ERRemaps.itemTo("rune_barrier"));
        assertEquals("", ERRemaps.blockTo("rune_barrier"));
        assertNull(ERRemaps.itemTo("rune_cleave"), "a rune the mod still has is no old one");
        assertNull(ERRemaps.blockTo("rune_ice"));
    }

    @Test
    void theCrustGoesQuietlyAndTheCrystalsTurnSapphire() {
        // 0.28.5 (Taran's pick on the crust card: "Remove the crust"); the crystals since 0.27.2
        for (String c : new String[]{"sapphire_crust", "asurine_crust"}) {
            assertEquals("", ERRemaps.blockTo(c), c);
            assertEquals("", ERRemaps.itemTo(c), c);
        }
        assertEquals("explorationremix:sapphire_cluster", ERRemaps.blockTo("asurine_crystal"));
        assertEquals("explorationremix:small_sapphire_bud", ERRemaps.itemTo("asurine_bud"));
        assertNull(ERRemaps.blockTo("blue_lichen"), "the rift's lichen stays");
    }

    @Test
    void theHollowChoirsBlocksItemsAndCreatureGoQuietly() {
        // 0.27.5 (Taran: "Can you remove the Hollow Chior?")
        for (String b : new String[]{"reliquary", "key_socket", "choir_brazier", "choir_sprout", "choir_bell"})
            assertEquals("", ERRemaps.blockTo(b), b);
        for (String i : new String[]{"choir_key", "choir_bell", "choir_brazier", "hollow_choir_spawn_egg"})
            assertEquals("", ERRemaps.itemTo(i), i);
        assertTrue(ERRemaps.entityGoes("hollow_choir"));
        assertFalse(ERRemaps.entityGoes("mossback"), "a creature the mod still has stays");
        assertNull(ERRemaps.blockTo("band_stone"), "a block the mod still has is no old one");
    }
}
