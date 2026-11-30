package com.explorationremix.registry;

import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

/**
 * The mod's plain items: the ones that are neither a block, a creature's drop ({@link EREntities}) nor a rune
 * ({@code rune.RuneRegistry}). They go in {@link ERBlocks#ITEMS} with everything else, so one register call covers
 * them all.
 */
public final class ERItems {
    private ERItems() {}

    /** Loads this class, so its items join {@link ERBlocks#ITEMS} before that register goes to the mod bus. */
    public static void load() { }

    /**
     * A sapphire shard (0.27.2): what a grown sapphire cluster drops, as an amethyst cluster drops amethyst shards (four
     * to a pickaxe, more with Fortune or a Bounty rune, two to anything else); four craft a block of sapphire.
     */
    public static final RegistryObject<Item> SAPPHIRE_SHARD = ERBlocks.ITEMS.register("sapphire_shard", () -> new Item(new Item.Properties()));
}
