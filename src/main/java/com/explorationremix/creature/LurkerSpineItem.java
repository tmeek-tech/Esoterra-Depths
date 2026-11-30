package com.explorationremix.creature;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.Neon;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A Chimney Spider Spine (the item chimney_lurker_fang). Since 0.29.1 each spine keeps its spider's colour, the neon of
 * its vent (Taran's card pick "Its spider's colour"): the string tag {@link #TAG}, a {@link Neon}'s name, which the
 * spider's loot table sets from its Colour (tools/gen_data.py). Progression Remix's Argon Tubes read the same tag: a
 * spine used on a tube lights its whole line in that colour. A spine from before 0.29.1 has no colour, and looks and
 * reads as it did.
 */
public class LurkerSpineItem extends Item {
    /** A spine's colour, a {@link Neon}'s name ("magenta", "violet", "lime", "light_blue"). */
    public static final String TAG = ExplorationRemix.MOD_ID + ":neon";
    /** Progression Remix's mod id: with it loaded, a coloured spine says what it is for. */
    private static final String PROGRESSION_REMIX = "mcremix";

    public LurkerSpineItem(Properties properties) {
        super(properties);
    }

    /** {@code stack}'s colour, or null for a spine from before 0.29.1. */
    @Nullable
    public static Neon colour(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG, Tag.TAG_STRING)) return null;
        String name = tag.getString(TAG);
        for (Neon n : Neon.values()) if (n.getSerializedName().equals(name)) return n;
        return null;
    }

    /** One {@code spine} in {@code colour}. */
    public static ItemStack stack(Item spine, Neon colour) {
        ItemStack stack = new ItemStack(spine);
        stack.getOrCreateTag().putString(TAG, colour.getSerializedName());
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
        Neon n = colour(stack);
        if (n == null) return;
        tips.add(Component.translatable(getDescriptionId() + ".neon." + n.getSerializedName()).withStyle(s -> s.withColor(n.rgb)));
        if (ModList.get().isLoaded(PROGRESSION_REMIX)) {
            tips.add(Component.translatable(getDescriptionId() + ".argon").withStyle(ChatFormatting.GRAY));
        }
    }
}
