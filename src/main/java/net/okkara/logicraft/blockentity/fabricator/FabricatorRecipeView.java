package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.blockentity.CraftActivity;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.recipe.FabricatorIngredient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One recipe of a Fabricator as the logistics network sees it: a crafter that makes exactly that
 * item. A Fabricator can build any of its recipes, so a Crafting Pipe attached to it gets one of
 * these per recipe (see {@link NetworkCraftable#variants()}) and a Request pipe can request any of
 * them. They all share the one machine: the fabricator is switched to this recipe the moment this
 * view is asked for ingredients, but only while it is idle and not still busy with another order.
 */
final class FabricatorRecipeView implements NetworkCraftable {

    private final AbstractFabricatorBlockEntity fabricator;
    private final ResourceLocation recipeId;
    private final AbstractFabricatorRecipe recipe;

    FabricatorRecipeView(AbstractFabricatorBlockEntity fabricator, ResourceLocation recipeId, AbstractFabricatorRecipe recipe) {
        this.fabricator = fabricator;
        this.recipeId = recipeId;
        this.recipe = recipe;
    }

    AbstractFabricatorRecipe recipe() {
        return recipe;
    }

    private boolean isSelected() {
        return recipeId.equals(fabricator.selectedRecipeId());
    }

    private Item resultItem() {
        return recipe.rawResult().getItem();
    }

    @Override
    public List<NetworkCraftable> variants() {
        return List.of(this);
    }

    @Override
    public ItemStack displayedResult() {
        return recipe.rawResult().copy();
    }

    @Override
    public List<ItemStack> displayedIngredients() {
        List<ItemStack> ingredients = new ArrayList<>();
        for (FabricatorIngredient requirement : recipe.fabricatorIngredients()) {
            ItemStack[] options = requirement.ingredient().getItems();
            if (options.length > 0 && ingredients.stream().noneMatch(existing -> ItemStack.isSameItemSameComponents(existing, options[0]))) {
                ingredients.add(options[0].copyWithCount(1));
            }
        }
        return ingredients;
    }

    @Override
    public Map<Item, Integer> recipeIngredients() {
        Map<Item, Integer> ingredients = new LinkedHashMap<>();
        for (FabricatorIngredient requirement : recipe.fabricatorIngredients()) {
            ItemStack[] options = requirement.ingredient().getItems();
            if (options.length > 0) {
                ingredients.merge(options[0].getItem(), requirement.count(), Integer::sum);
            }
        }
        return ingredients;
    }

    /** What's in the grid counts as this recipe's only while the machine is set to it. */
    @Override
    public Map<Item, Integer> stagedIngredients() {
        return isSelected() ? fabricator.stagedIngredients() : Map.of();
    }

    /** Only asks for anything while an order wants more of this item, and only once the machine can be switched over to it. */
    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        if (fabricator.getLevel() == null || remainingOrder() <= 0 || !fabricator.claimRecipe(recipeId, recipe)) {
            return Map.of();
        }
        return fabricator.missingIngredients(recipe);
    }

    private int remainingOrder() {
        return fabricator.plannedOutput(resultItem(), fabricator.getLevel().getGameTime()) - fabricator.craftingCountOf(resultItem());
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return fabricator.itemHandler();
    }

    @Override
    public void autoCraftTick() {
        if (isSelected()) {
            fabricator.startCraft();
        }
    }

    @Override
    public IItemHandler outputInventory() {
        return fabricator.outputInventory();
    }

    @Override
    public void setPlannedOutput(BlockPos source, int units, long expiresAtGameTime) {
        fabricator.setPlannedOutput(resultItem(), source, units, expiresAtGameTime);
    }

    @Override
    public CraftActivity craftActivity() {
        return fabricator.activityFor(recipe, isSelected());
    }

    @Override
    public int unitsInProgress() {
        return fabricator.craftingCountOf(resultItem());
    }

    @Override
    public int plannedOutput(long gameTime) {
        return fabricator.plannedOutput(resultItem(), gameTime);
    }
}
