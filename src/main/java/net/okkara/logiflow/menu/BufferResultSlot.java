package net.okkara.logiflow.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.RecipeCraftingHolder;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.EventHooks;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;

/**
 * The Improved Crafting Grid's output. The grid is only a phantom pattern, so taking the result
 * doesn't shrink anything in it — it consumes the ingredients from the terminal's buffer instead,
 * and can only be taken while the buffer holds a full set. The result item itself stays put (it's
 * derived from the pattern), so {@link #remove} hands out a copy rather than emptying the container.
 */
final class BufferResultSlot extends Slot {

    private final ImprovedCraftingGridBlockEntity terminal;
    private final CraftingContainer craftingContainer;

    BufferResultSlot(ImprovedCraftingGridBlockEntity terminal, CraftingContainer craftingContainer,
                     Container resultContainer, int x, int y) {
        super(resultContainer, 0, x, y);
        this.terminal = terminal;
        this.craftingContainer = craftingContainer;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public boolean mayPickup(Player player) {
        return hasItem() && terminal.hasIngredientsInBuffer();
    }

    @Override
    public ItemStack remove(int amount) {
        return getItem().copy();
    }

    @Override
    public void onTake(Player player, ItemStack stack) {
        stack.onCraftedBy(player.level(), player, stack.getCount());
        if (container instanceof RecipeCraftingHolder holder) {
            holder.awardUsedRecipes(player, craftingContainer.getItems());
        }
        EventHooks.firePlayerCraftingEvent(player, stack, craftingContainer);
        terminal.takeIngredients(false);
        terminal.keepRemainders(player);
    }
}
