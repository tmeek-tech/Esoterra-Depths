package com.explorationremix.plating;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.EREntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Plated armor (0.29.0, Taran 2026-11-30: "Can you make plated armor for both Mossback Hides and Skien Plates? It would
 * be mostly for aesthetics but also should make each of those creatures passive towards you."). Any piece of armor,
 * other mods' too, takes one Mossback Hide or one Skein Plate at a smithing table, with no template ({@link
 * PlatingRecipe}; Taran's card pick "Smithing table"), and keeps its strength, enchantments and runes: the plating is
 * only a word on its tag ({@link #TAG}), drawn over the piece (client.plating.PlatingLook) and over its icon
 * (client.plating.PlatingIcons, 0.29.5). A grindstone takes it off, with nothing back ({@link PlatingEvents}).
 *
 * <p>A full set of one creature's plating (Taran's pick "All four pieces"; mixed plating calms neither) makes that
 * creature leave the wearer be ({@link #calms}): the Mossbacks, their den guards too ("They let you through"), or the
 * Skeins, the giant Skein too ("Giant leaves you be"). One that is struck fights back until it loses the striker
 * ({@link Grudge}; "It fights back").
 */
public final class Plating {
    /** The armor's tag entry naming its plating ({@link Kind#id}). */
    public static final String TAG = "explorationremix:plating";

    private Plating() {}

    /** A creature's plating: its name on the tag, and the drop it is made of. */
    public enum Kind {
        MOSSBACK("mossback"),
        SKEIN("skein");

        public final String id;

        Kind(String id) { this.id = id; }

        /** The drop it is made of: a Mossback Hide or a Skein Plate. */
        public Item material() { return this == MOSSBACK ? EREntities.MOSSBACK_HIDE.get() : EREntities.SKEIN_PLATE.get(); }

        @Nullable
        public static Kind byId(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            return null;
        }

        /**
         * Its overlay on the icon of a {@code piece} (ArmorItem.Type's name) of the shape {@code shape} (one of {@link
         * #ICON_SHAPES}): the model, and its texture, item/plating/&lt;kind&gt;_&lt;piece&gt;[_&lt;shape&gt;].
         */
        public ResourceLocation icon(String piece, String shape) {
            return new ResourceLocation(ExplorationRemix.MOD_ID, "item/plating/" + id + "_" + piece + (shape.isEmpty() ? "" : "_" + shape));
        }

        /** The plating {@code material} makes, or null if it makes none. */
        @Nullable
        public static Kind byMaterial(ItemStack material) {
            for (Kind k : values()) if (!material.isEmpty() && material.is(k.material())) return k;
            return null;
        }
    }

    /**
     * The shapes of armor icon each kind of piece (ArmorItem.Type's name) has an overlay for, the usual one ("") first
     * (tools/plating.py SHAPES): vanilla's icons share their outlines but for the turtle shell, a pixel lower than other
     * helmets, and netherite boots, narrower at the top. A piece's icon takes the one that best fits it.
     */
    public static final Map<String, List<String>> ICON_SHAPES = Map.of(
            "helmet", List.of("", "turtle"),
            "chestplate", List.of(""),
            "leggings", List.of(""),
            "boots", List.of("", "netherite"));

    /** The four armor slots a full set fills. */
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** Whether {@code stack} takes plating: any piece of armor, other mods' too. */
    public static boolean plateable(ItemStack stack) { return stack.getItem() instanceof ArmorItem; }

    /** The plating on {@code stack}, or null. */
    @Nullable
    public static Kind of(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || !tag.contains(TAG, Tag.TAG_STRING) ? null : Kind.byId(tag.getString(TAG));
    }

    /** One of {@code armor}, plated with {@code kind} (over whatever plating it had). */
    public static ItemStack plated(ItemStack armor, Kind kind) {
        ItemStack out = armor.copyWithCount(1);
        out.getOrCreateTag().putString(TAG, kind.id);
        return out;
    }

    /** A copy of {@code armor} with its plating taken off (and its tag too, if nothing else was on it). */
    public static ItemStack unplated(ItemStack armor) {
        ItemStack out = armor.copy();
        CompoundTag tag = out.getTag();
        if (tag != null) {
            tag.remove(TAG);
            if (tag.isEmpty()) out.setTag(null);
        }
        return out;
    }

    /** The plating all four of {@code wearer}'s pieces share, or null (a piece missing, bare, or of another kind). */
    @Nullable
    public static Kind fullSet(LivingEntity wearer) {
        Kind set = null;
        for (EquipmentSlot s : SLOTS) {
            Kind k = of(wearer.getItemBySlot(s));
            if (k == null || (set != null && k != set)) return null;
            set = k;
        }
        return set;
    }

    /** Whether a creature of {@code kind} leaves {@code player} be: a full set of its plating, and no grudge for a blow. */
    public static boolean calms(Player player, Kind kind, Grudge grudge) {
        return fullSet(player) == kind && !grudge.holds(player.getUUID());
    }
}
