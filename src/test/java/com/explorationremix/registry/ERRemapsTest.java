package com.explorationremix.registry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What worlds from older versions hold that the mod no longer has turns into. */
class ERRemapsTest {
    @Test
    void surfaceReedsBecomeCattailsInWorldsAndInventories() {
        assertEquals("esoterra_depths:cattails", ERRemaps.blockTo("reeds"));
        assertEquals("esoterra_depths:cattails", ERRemaps.itemTo("reeds"));
        for (String id : new String[]{"cattails", "silver_cattails", "seep_reeds", "tall_seep_reeds", "floating_reed_mat"}) {
            assertNull(ERRemaps.blockTo(id));
            assertNull(ERRemaps.itemTo(id));
        }
    }

    @Test
    void aBarrierRuneBecomesACleaveRuneAndItsGlassGoesQuietly() {
        // 0.27.0 (Taran: "get rid of the barrier rune")
        assertEquals("esoterra_depths:rune_cleave", ERRemaps.itemTo("rune_barrier"));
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
        assertEquals("esoterra_depths:sapphire_cluster", ERRemaps.blockTo("asurine_crystal"));
        assertEquals("esoterra_depths:small_sapphire_bud", ERRemaps.itemTo("asurine_bud"));
        assertNull(ERRemaps.blockTo("blue_lichen"), "the rift's lichen stays");
    }

    @Test
    void theBlocksNoWorldGrowsAnyMoreLeave() {
        // 0.28.8 (Taran: "Can you delete sage bushes, grotto ivy, and anything else that's not used anymore?")
        assertEquals("immersive_weathering:ivy", ERRemaps.blockTo("grotto_ivy"), "grotto ivy becomes the ivy that replaced it");
        assertEquals("immersive_weathering:ivy", ERRemaps.itemTo("grotto_ivy"));
        for (String b : new String[]{"sage_bush", "cinder_chain"}) {
            assertEquals("", ERRemaps.blockTo(b), b);
            assertEquals("", ERRemaps.itemTo(b), b);
        }
        assertNull(ERRemaps.blockTo("weeping_ivy"), "the Root Vaults' weeping ivy stays");
        assertNull(ERRemaps.itemTo("ash_fern"), "the Wasteland's ash ferns stay");
    }

    @Test
    void shingleTurnsToGravel() {
        // 0.48.7 (Taran: "Can you replace shingle with gravel everywhere and remove shingle from the game?")
        assertEquals("minecraft:gravel", ERRemaps.blockTo("shingle"));
        assertEquals("minecraft:gravel", ERRemaps.itemTo("shingle"));
        assertEquals("terrain_slabs:gravel_slab", ERRemaps.blockTo("shingle_slab"));
        assertEquals("terrain_slabs:gravel_slab", ERRemaps.itemTo("shingle_slab"));
    }

    @Test
    void riverMarbleTurnsToStoneAndTheWaterOnTheWallsGoes() {
        // 0.51.3 (Taran: "Can you get rid of the flowing water and river marble")
        for (String b : new String[]{"pale_river_marble", "river_marble", "dark_river_marble"}) {
            assertEquals("minecraft:stone", ERRemaps.blockTo(b), b);
            assertEquals("minecraft:stone", ERRemaps.itemTo(b), b);
        }
        assertEquals("", ERRemaps.blockTo("trickle"));
        for (String kept : new String[]{"peat", "foxfire", "river_crowfoot"}) {
            assertNull(ERRemaps.blockTo(kept), kept + " stays");
            assertNull(ERRemaps.itemTo(kept), kept + " stays");
        }
    }

    @Test
    void theDensLitterAndMarksGoQuietly() {
        // 0.32.4 (Taran: "In Mossback dens can you remove the bone piles, the bone scraps, the shed skin, the spore stalks,
        // and the claw marks? Scatter a few bone blocks instead.")
        for (String b : new String[]{"bone_scraps", "bone_pile", "shed_skin", "spore_stalks", "frost_spore_stalks", "claw_marks"}) {
            assertEquals("", ERRemaps.blockTo(b), b);
            assertEquals("", ERRemaps.itemTo(b), b);
        }
        for (String kept : new String[]{"mossback_nest", "moss_heap", "frost_moss_heap", "mossback_den"}) {
            assertNull(ERRemaps.blockTo(kept), "the den's " + kept + " stays");
            assertNull(ERRemaps.itemTo(kept), "the den's " + kept + " stays");
        }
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
