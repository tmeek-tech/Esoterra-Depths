package com.explorationremix.registry;

import com.explorationremix.block.FoxfireBlock;
import com.explorationremix.block.RiverCrowfootBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;

/**
 * The blocks of the caves close under the wet lands (0.49.3, Taran: "make it so that caves near the surface in swamps and
 * rivers have their own look and dripping water"): the swamps' peat and foxfire, and the water flowers on the river caves'
 * pools ({@code world.terrain.WetCaves}, {@code tools/wet_caves.py}). The river caves' marble and the water that ran down the
 * walls left in 0.51.3 (Taran: "get rid of the flowing water and river marble"; {@link ERRemaps}).
 */
public final class ERWetCaves {
    private ERWetCaves() {}

    /** How long a block of peat burns in a furnace, in ticks: a quarter as long as coal. */
    private static final int PEAT_BURNS = 400;

    // ------------------------------------------------------------------------------------------- under the swamps
    /** What the swamp has buried of itself: soft, dug with a shovel, good to plant in, and it burns. */
    public static final RegistryObject<Block> PEAT = ERBlocks.BLOCKS.register("peat", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.6F).sound(SoundType.ROOTED_DIRT)));
    static {
        ERBlocks.ITEMS.register("peat", () -> new BlockItem(PEAT.get(), new Item.Properties()) {
            @Override
            public int getBurnTime(ItemStack stack, @Nullable RecipeType<?> type) { return PEAT_BURNS; }
        });
    }
    /** The glow of rotting wood, on any side of a block. */
    public static final RegistryObject<Block> FOXFIRE = ERBlocks.block("foxfire", () -> new FoxfireBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.GLOW_LICHEN).noCollission().strength(0.2F).sound(SoundType.FUNGUS).lightLevel(s -> 8)
                    .pushReaction(PushReaction.DESTROY)));

    // ------------------------------------------------------------------------------------------- along the rivers
    /** White stars on still water, lit light blue (its item is set on water, as a lily pad's is). */
    public static final RegistryObject<Block> RIVER_CROWFOOT = ERBlocks.BLOCKS.register("river_crowfoot", () -> new RiverCrowfootBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().instabreak().sound(SoundType.WET_GRASS).lightLevel(s -> 9)
                    .pushReaction(PushReaction.DESTROY)));
    static { ERBlocks.ITEMS.register("river_crowfoot", () -> new PlaceOnWaterBlockItem(RIVER_CROWFOOT.get(), new Item.Properties())); }

    /** Loads the class, so that its blocks are there when the registry is built. */
    public static void init() {}
}
