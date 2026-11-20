package net.okkara.logiflow.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.fabricator.AbstractFabricatorBlockEntity;
import net.okkara.logiflow.recipe.AbstractFabricatorRecipe;
import net.okkara.logiflow.recipe.FabricatorIngredient;

import java.util.function.Supplier;

/**
 * Output-only — taking the result is the single commit point where both the grid's ingredients
 * and the network's RF actually get spent (see {@link #onTake}), gated by {@link #mayPickup} so a
 * player can't grab it at all when the network can't currently afford the recipe's {@code rf_cost}.
 * Unlike vanilla's {@code ResultSlot} (which always removes exactly 1 from every non-empty grid
 * slot), this removes each {@link FabricatorIngredient}'s own declared count instead — the whole
 * reason one slot can represent "2 iron ingots" here.
 */
final class FabricatorResultSlot extends Slot {

    private final AbstractFabricatorBlockEntity fabricator;
    private final Container gridContainer;
    /** May return {@code null} when nothing is selected or the grid doesn't currently match it. */
    private final Supplier<? extends AbstractFabricatorRecipe> currentRecipe;

    FabricatorResultSlot(Container resultContainer, int slot, int x, int y,
                          AbstractFabricatorBlockEntity fabricator, Container gridContainer,
                          Supplier<? extends AbstractFabricatorRecipe> currentRecipe) {
        super(resultContainer, slot, x, y);
        this.fabricator = fabricator;
        this.gridContainer = gridContainer;
        this.currentRecipe = currentRecipe;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public boolean mayPickup(Player player) {
        AbstractFabricatorRecipe recipe = currentRecipe.get();
        return recipe != null && fabricator.canAffordCraft(recipe.rfCost());
    }

    @Override
    public void onTake(Player player, ItemStack stack) {
        AbstractFabricatorRecipe recipe = currentRecipe.get();
        if (recipe != null) {
            consumeIngredients(recipe);
            fabricator.consumeCraftEnergy(recipe.rfCost());
        }
        super.onTake(player, stack);
    }

    private void consumeIngredients(AbstractFabricatorRecipe recipe) {
        boolean[] used = new boolean[gridContainer.getContainerSize()];
        for (FabricatorIngredient requirement : recipe.fabricatorIngredients()) {
            for (int i = 0; i < gridContainer.getContainerSize(); i++) {
                if (used[i]) {
                    continue;
                }
                ItemStack stack = gridContainer.getItem(i);
                if (!stack.isEmpty() && requirement.matches(stack)) {
                    used[i] = true;
                    gridContainer.removeItem(i, requirement.count());
                    break;
                }
            }
        }
    }
}
