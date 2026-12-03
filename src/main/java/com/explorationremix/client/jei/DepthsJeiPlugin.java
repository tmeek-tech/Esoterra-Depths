package com.explorationremix.client.jei;

import com.explorationremix.ExplorationRemix;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.vanilla.IJeiAnvilRecipe;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * JEI without enchanted books (0.37.2, Taran: "Remove enchanted books from JEI."). Runes take the place of enchanting
 * ({@code rune.loot.Plain}): the enchanting table sets runes, and a book the world hands out comes as a rune or a plain
 * book, so no enchanted book is ever found, bought or made. JEI would still list one for every level of every
 * enchantment (vanilla's and Create's), and its anvil would show every tool and piece of armour taking each of them.
 * <p>
 * Each time JEI starts (on joining a world, once it has the server's recipes and tags) this takes every enchanted book
 * out of its list and hides the anvil recipes with one in them, in either slot or coming out: the tool-and-book ones JEI
 * makes for each enchantment, and any that another mod adds. The anvil's repairs stay. Nothing is taken from the game itself:
 * the creative inventory and {@code /give} still have the books.
 * <p>
 * JEI finds this class by its {@link JeiPlugin} annotation and makes it on the client alone; nothing in the mod names it,
 * so without JEI it is never loaded (JEI's API is a compile-only dependency, build.gradle).
 */
@JeiPlugin
public final class DepthsJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = new ResourceLocation(ExplorationRemix.MOD_ID, "jei");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        IIngredientManager ingredients = runtime.getIngredientManager();
        List<ItemStack> books = ingredients.getAllItemStacks().stream().filter(DepthsJeiPlugin::isEnchantedBook).toList();
        if (!books.isEmpty()) ingredients.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, books);

        IRecipeManager recipes = runtime.getRecipeManager();
        List<IJeiAnvilRecipe> withBooks = recipes.createRecipeLookup(RecipeTypes.ANVIL).get().filter(DepthsJeiPlugin::hasEnchantedBook).toList();
        if (!withBooks.isEmpty()) recipes.hideRecipes(RecipeTypes.ANVIL, withBooks);

        ExplorationRemix.LOGGER.info("JEI: took {} enchanted books out of the list and hid {} anvil recipes with one; {} left in the list, {} anvil recipes shown",
                books.size(), withBooks.size(), ingredients.getAllItemStacks().stream().filter(DepthsJeiPlugin::isEnchantedBook).count(),
                recipes.createRecipeLookup(RecipeTypes.ANVIL).get().count());
    }

    private static boolean isEnchantedBook(ItemStack stack) {
        return stack.is(Items.ENCHANTED_BOOK);
    }

    /** An anvil recipe with an enchanted book in it: put in on the right (JEI's own), on the left, or coming out. */
    private static boolean hasEnchantedBook(IJeiAnvilRecipe recipe) {
        return recipe.getRightInputs().stream().anyMatch(DepthsJeiPlugin::isEnchantedBook)
                || recipe.getLeftInputs().stream().anyMatch(DepthsJeiPlugin::isEnchantedBook)
                || recipe.getOutputs().stream().anyMatch(DepthsJeiPlugin::isEnchantedBook);
    }
}
