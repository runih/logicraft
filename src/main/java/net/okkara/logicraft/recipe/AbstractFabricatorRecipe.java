package net.okkara.logicraft.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Shared shape for a Pipe Fabricator / Module Fabricator recipe: up to 3 {@link
 * FabricatorIngredient} requirements (one per grid slot — see that class for why a slot holds a
 * quantity rather than exactly one item) and a flat RF cost charged from the machine's own RF buffer on craft (see
 * {@code AbstractFabricatorBlockEntity#consumeCraftEnergy}), letting a higher tier legitimately
 * cost more power than a cheap one instead of every craft costing the same.
 */
public abstract class AbstractFabricatorRecipe implements Recipe<FabricatorRecipeInput> {

    private final List<FabricatorIngredient> ingredients;
    private final ItemStack result;
    private final int rfCost;

    protected AbstractFabricatorRecipe(List<FabricatorIngredient> ingredients, ItemStack result, int rfCost) {
        this.ingredients = ingredients;
        this.result = result;
        this.rfCost = rfCost;
    }

    public List<FabricatorIngredient> fabricatorIngredients() {
        return ingredients;
    }

    public ItemStack rawResult() {
        return result;
    }

    public int rfCost() {
        return rfCost;
    }

    /**
     * Every requirement must be satisfied by a distinct, otherwise-unused slot, and no other slot
     * may hold anything — same "exact ingredient set, no extras" semantics as a vanilla shapeless
     * recipe, just with slot quantities instead of one-slot-per-instance.
     */
    @Override
    public boolean matches(FabricatorRecipeInput input, Level level) {
        int nonEmptySlots = 0;
        for (int i = 0; i < input.size(); i++) {
            if (!input.getItem(i).isEmpty()) {
                nonEmptySlots++;
            }
        }
        if (nonEmptySlots != ingredients.size()) {
            return false;
        }
        boolean[] used = new boolean[input.size()];
        for (FabricatorIngredient requirement : ingredients) {
            boolean found = false;
            for (int i = 0; i < input.size(); i++) {
                if (used[i]) {
                    continue;
                }
                ItemStack stack = input.getItem(i);
                if (!stack.isEmpty() && requirement.matches(stack)) {
                    used[i] = true;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack assemble(FabricatorRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= ingredients.size();
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }
}
