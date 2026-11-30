package com.explorationremix.client.plating;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.plating.Plating;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * The plating's tooltips, on the Forge bus: a plated piece names its plating under its own name, and what a full set
 * of it does; a Mossback Hide or a Skein Plate says what it is for. After the runes' lines are put in, so it sits above
 * them.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class PlatingTooltips {
    /** The plating's colours in a tooltip: the hide's fern green, the plates' light blue rim. */
    private static final int MOSSBACK = 0x7AAE4B, SKEIN = 0x7FB2E3;

    private PlatingTooltips() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> tip = event.getToolTip();
        Plating.Kind kind = Plating.of(stack);
        if (kind != null) {
            int colour = kind == Plating.Kind.MOSSBACK ? MOSSBACK : SKEIN;
            String key = "plating." + ExplorationRemix.MOD_ID + "." + kind.id;
            tip.add(Math.min(1, tip.size()), Component.translatable(key).withStyle(s -> s.withColor(colour)));
            tip.add(Math.min(2, tip.size()), Component.translatable(key + ".set").withStyle(ChatFormatting.GRAY));
        } else if (Plating.Kind.byMaterial(stack) != null) {
            tip.add(Math.min(1, tip.size()), Component.translatable("plating." + ExplorationRemix.MOD_ID + ".material").withStyle(ChatFormatting.GRAY));
        }
    }
}
