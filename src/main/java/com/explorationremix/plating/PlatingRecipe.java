package com.explorationremix.plating;

import com.explorationremix.registry.ERRecipes;
import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.level.Level;

/**
 * A smithing table plates a piece of armor (0.29.0, Taran's card pick "Smithing table"): the template slot left empty,
 * any piece of armor and one Mossback Hide or Skein Plate. The piece comes out as it went in (strength, enchantments,
 * runes, damage) with the plating on its tag ({@link Plating#plated}); a piece already plated takes the other
 * creature's over it, not the same again. One recipe, data/explorationremix/recipes/plating.json, written by
 * tools/plating.py.
 */
public class PlatingRecipe implements SmithingRecipe {
    private final ResourceLocation id;

    public PlatingRecipe(ResourceLocation id) { this.id = id; }

    @Override
    public boolean matches(Container c, Level level) {
        ItemStack armor = c.getItem(1);
        Plating.Kind kind = Plating.Kind.byMaterial(c.getItem(2));
        return c.getItem(0).isEmpty() && Plating.plateable(armor) && kind != null && Plating.of(armor) != kind;
    }

    @Override
    public ItemStack assemble(Container c, RegistryAccess access) {
        Plating.Kind kind = Plating.Kind.byMaterial(c.getItem(2));
        return kind == null || !Plating.plateable(c.getItem(1)) ? ItemStack.EMPTY : Plating.plated(c.getItem(1), kind);
    }

    /** No one result: it is the piece put in (so the recipe is special, kept out of recipe books). */
    @Override
    public ItemStack getResultItem(RegistryAccess access) { return ItemStack.EMPTY; }

    /** It takes no template: nothing goes in that slot for it. */
    @Override
    public boolean isTemplateIngredient(ItemStack stack) { return false; }

    @Override
    public boolean isBaseIngredient(ItemStack stack) { return Plating.plateable(stack); }

    @Override
    public boolean isAdditionIngredient(ItemStack stack) { return Plating.Kind.byMaterial(stack) != null; }

    @Override
    public boolean isSpecial() { return true; }

    @Override
    public boolean isIncomplete() { return false; }

    @Override
    public ResourceLocation getId() { return id; }

    @Override
    public RecipeSerializer<?> getSerializer() { return ERRecipes.PLATING.get(); }

    /** Nothing to read: the recipe is the same wherever it is written. */
    public static final class Serializer implements RecipeSerializer<PlatingRecipe> {
        @Override
        public PlatingRecipe fromJson(ResourceLocation id, JsonObject json) { return new PlatingRecipe(id); }

        @Override
        public PlatingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) { return new PlatingRecipe(id); }

        @Override
        public void toNetwork(FriendlyByteBuf buf, PlatingRecipe recipe) { }
    }
}
