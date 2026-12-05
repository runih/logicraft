package net.okkara.logicraft.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.okkara.logicraft.registry.ModRecipes;

import java.util.List;

/** A Module Fabricator recipe: a list of ingredients plus an RF cost that produces a module or upgrade. */
public final class ModuleFabricatorRecipe extends AbstractFabricatorRecipe {

    public ModuleFabricatorRecipe(List<FabricatorIngredient> ingredients, ItemStack result, int rfCost) {
        super(ingredients, result, rfCost);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.MODULE_FABRICATING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.MODULE_FABRICATING_TYPE.get();
    }
}
