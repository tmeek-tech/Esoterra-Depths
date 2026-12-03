package com.explorationremix.entity.body;

import com.explorationremix.registry.EREntities;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A dead player's body opened (2026-12-03): a big chest's six rows of nine, laid out as their inventory was
 * ({@link BodyLayout}: armour and off hand along the top, the inventory's rows, the hotbar, a row for the rest), over the
 * looter's own inventory. Things can be taken out of it, never put in: it is a body, not a chest to keep things in.
 */
public class BodyMenu extends ChestMenu {
    public BodyMenu(int id, Inventory inv, Container body) {
        super(EREntities.BODY_MENU.get(), id, inv, body, BodyLayout.ROWS);
        for (int i = 0; i < BodyLayout.SIZE; i++) {
            Slot was = slots.get(i);
            Slot s = new Taken(body, was.getContainerSlot(), was.x, was.y);
            s.index = i;
            slots.set(i, s);
        }
    }

    /** A game's copy of the menu: its slots are filled from the server's. */
    public static BodyMenu client(int id, Inventory inv) {
        return new BodyMenu(id, inv, new SimpleContainer(BodyLayout.SIZE));
    }

    /** A shift click takes a thing out of the body; one on the looter's own things does nothing (none go in). */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= BodyLayout.SIZE) return ItemStack.EMPTY;
        return super.quickMoveStack(player, index);
    }

    /** One of the body's slots: its thing can be taken, nothing put. */
    static final class Taken extends Slot {
        Taken(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
