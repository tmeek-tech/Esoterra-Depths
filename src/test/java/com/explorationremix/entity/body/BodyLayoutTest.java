package com.explorationremix.entity.body;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where a dead player's things lie in their body (2026-12-03): each inventory slot its own place, and back again. */
class BodyLayoutTest {
    @Test
    void everySlotOfTheInventoryHasItsOwnPlaceAndComesBackToIt() {
        Set<Integer> used = new HashSet<>();
        for (int home = 0; home <= 40; home++) {
            int slot = BodyLayout.slotOf(home);
            assertTrue(slot >= 0 && slot < BodyLayout.SIZE, "inventory slot " + home + " has no place in the body: " + slot);
            assertTrue(used.add(slot), "two inventory slots share body slot " + slot);
            assertEquals(home, BodyLayout.home(slot), "body slot " + slot + " doesn't lead back to inventory slot " + home);
        }
        assertEquals(41, used.size());
    }

    @Test
    void theArmourIsTheTopRowHeadFirstThenTheOffHand() {
        assertEquals(BodyLayout.HEAD, BodyLayout.slotOf(39));
        assertEquals(BodyLayout.CHEST, BodyLayout.slotOf(38));
        assertEquals(BodyLayout.LEGS, BodyLayout.slotOf(37));
        assertEquals(BodyLayout.FEET, BodyLayout.slotOf(36));
        assertEquals(BodyLayout.OFF_HAND, BodyLayout.slotOf(40));
        // the hotbar is the fifth row, the inventory's rows above it where they are in the inventory
        for (int i = 0; i < 9; i++) assertEquals(BodyLayout.HOTBAR + i, BodyLayout.slotOf(i));
        assertEquals(9, BodyLayout.slotOf(9));
        assertEquals(35, BodyLayout.slotOf(35));
        assertEquals(BodyLayout.HOTBAR + 4, BodyLayout.held(4));
        assertEquals(BodyLayout.HOTBAR + 8, BodyLayout.held(12));
        assertEquals(BodyLayout.SIZE, BodyLayout.ROWS * 9);
    }

    @Test
    void theExtrasAreExactlyTheSlotsWithNoHome() {
        Set<Integer> extras = new HashSet<>();
        for (int e : BodyLayout.EXTRAS) {
            assertTrue(extras.add(e), "extra slot " + e + " listed twice");
            assertEquals(-1, BodyLayout.home(e), "extra slot " + e + " is some inventory slot's home");
        }
        int homeless = 0;
        for (int s = 0; s < BodyLayout.SIZE; s++) if (BodyLayout.home(s) < 0) homeless++;
        assertEquals(homeless, extras.size(), "a slot with no home is not among the extras");
        assertEquals(-1, BodyLayout.slotOf(41));
        assertEquals(-1, BodyLayout.slotOf(-1));
        assertEquals(-1, BodyLayout.home(BodyLayout.SIZE));
    }
}
