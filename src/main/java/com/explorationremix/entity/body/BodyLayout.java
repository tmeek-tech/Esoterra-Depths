package com.explorationremix.entity.body;

/**
 * Where a dead player's things lie in their body (2026-12-03, Taran's "the player's body should stay until it's looted";
 * the card: laid out like the inventory). Six rows of nine, as a big chest opens:
 * <pre>
 *   row 0   head chest legs feet | off hand | four for anything else that fell
 *   rows 1-3  the inventory's three rows (its slots 9 to 35, each in its own place)
 *   row 4   the hotbar (slots 0 to 8)
 *   row 5   nine more for anything else (other mods' drops)
 * </pre>
 * A thing's home is the inventory slot it came from (0-35 the inventory, 36-39 the armour feet to head, 40 the off
 * hand), so a sneak right click puts each back where it was. Pure numbers: tested in BodyLayoutTest.
 */
public final class BodyLayout {
    private BodyLayout() {}

    /** The body's slots (six rows of nine). */
    public static final int SIZE = 54;
    /** Rows of nine. */
    public static final int ROWS = 6;
    /** The body's slots of the armour, head first, and the off hand. */
    public static final int HEAD = 0, CHEST = 1, LEGS = 2, FEET = 3, OFF_HAND = 4;
    /** The first slot of the hotbar's row. */
    public static final int HOTBAR = 36;
    /** The slots that hold anything that came from no slot of the inventory, in the order they fill. */
    public static final int[] EXTRAS = {5, 6, 7, 8, 45, 46, 47, 48, 49, 50, 51, 52, 53};

    /** The inventory slot body slot {@code slot} holds things from, or -1 for a slot for anything else. */
    public static int home(int slot) {
        if (slot < 0 || slot >= SIZE) return -1;
        if (slot <= FEET) return 39 - slot;
        if (slot == OFF_HAND) return 40;
        if (slot < 9) return -1;
        if (slot < HOTBAR) return slot;
        if (slot < HOTBAR + 9) return slot - HOTBAR;
        return -1;
    }

    /** The body slot for a thing from inventory slot {@code home}, or -1 if it has none (it goes to the extras). */
    public static int slotOf(int home) {
        if (home >= 36 && home <= 39) return 39 - home;
        if (home == 40) return OFF_HAND;
        if (home >= 9 && home <= 35) return home;
        if (home >= 0 && home <= 8) return HOTBAR + home;
        return -1;
    }

    /** The body slot that holds what was in the hand: hotbar slot {@code selected} (0 to 8). */
    public static int held(int selected) {
        return HOTBAR + Math.max(0, Math.min(8, selected));
    }
}
