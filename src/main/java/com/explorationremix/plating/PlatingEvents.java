package com.explorationremix.plating;

import com.explorationremix.ExplorationRemix;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A grindstone takes plating off (0.29.0): one plated piece alone in it comes out bare of its plating, with nothing
 * back and no experience, its enchantments and runes still on (a second turn grinds those as usual: RuneEvents leaves
 * a plated piece to this). Two pieces ground together come out as vanilla makes them, with the top one's plating.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlatingEvents {
    private PlatingEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void grindstone(GrindstoneEvent.OnPlaceItem e) {
        ItemStack top = e.getTopItem(), bottom = e.getBottomItem();
        if (!top.isEmpty() && !bottom.isEmpty()) return;
        ItemStack one = top.isEmpty() ? bottom : top;
        if (one.getCount() != 1 || Plating.of(one) == null) return;
        e.setOutput(Plating.unplated(one));
        e.setXp(0);
    }
}
