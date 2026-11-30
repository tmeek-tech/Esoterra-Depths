package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.plating.PlatingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The mod's own kinds of recipe: plating a piece of armor at a smithing table (0.29.0, plating.PlatingRecipe). */
public final class ERRecipes {
    private ERRecipes() {}

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,
            ExplorationRemix.MOD_ID);

    public static final RegistryObject<RecipeSerializer<PlatingRecipe>> PLATING = SERIALIZERS.register("plating", PlatingRecipe.Serializer::new);
}
