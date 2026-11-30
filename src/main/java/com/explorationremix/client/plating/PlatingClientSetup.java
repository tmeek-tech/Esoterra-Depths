package com.explorationremix.client.plating;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.plating.Plating;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.IItemDecorator;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** The plating's client registrations, on the mod bus: a plated piece in a slot shows its plating's drop in a corner. */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PlatingClientSetup {
    private PlatingClientSetup() {}

    @SubscribeEvent
    public static void decorations(RegisterItemDecorationsEvent event) {
        // every piece of armor, other mods' too: the same items plating takes to (Plating.plateable)
        for (Item item : ForgeRegistries.ITEMS) {
            if (item instanceof ArmorItem) event.register(item, Badge.INSTANCE);
        }
    }

    /** A plated piece in any slot shows a small Mossback Hide or Skein Plate at its top left. */
    static final class Badge implements IItemDecorator {
        static final Badge INSTANCE = new Badge();
        private static final ResourceLocation HIDE = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/item/mossback_hide.png");
        private static final ResourceLocation PLATE = new ResourceLocation(ExplorationRemix.MOD_ID, "textures/item/skein_plate.png");

        private Badge() {}

        @Override
        public boolean render(GuiGraphics g, Font font, ItemStack stack, int x, int y) {
            Plating.Kind kind = Plating.of(stack);
            if (kind == null) return false;
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);          // over the item, as the stack count is drawn
            g.blit(kind == Plating.Kind.MOSSBACK ? HIDE : PLATE, x, y, 8, 8, 0.0F, 0.0F, 16, 16, 16, 16);
            g.pose().popPose();
            return false;
        }
    }
}
