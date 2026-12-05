package net.okkara.logicraft.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.okkara.logicraft.registry.ModRecipes;

import java.util.List;

/** A Pipe Fabricator recipe: a list of ingredients plus an RF cost that produces a pipe. */
public final class PipeFabricatorRecipe extends AbstractFabricatorRecipe {

    public PipeFabricatorRecipe(List<FabricatorIngredient> ingredients, ItemStack result, int rfCost) {
        super(ingredients, result, rfCost);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.PIPE_FABRICATING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.PIPE_FABRICATING_TYPE.get();
    }
}
