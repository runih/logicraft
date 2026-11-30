package net.okkara.logicraft.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.RecipeCraftingHolder;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.EventHooks;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;

/**
 * The Improved Crafting Grid's output. Pattern cells aren't real items, so taking the result
 * consumes their ingredients from the terminal's buffer, plus one of each real item placed in the
 * grid, and can only be taken while a full set is there. The result item itself stays put (it's
 * derived from the pattern), so {@link #remove} hands out a copy rather than emptying the container.
 */
final class BufferResultSlot extends Slot {

    private final ImprovedCraftingGridBlockEntity terminal;
    private final CraftingContainer craftingContainer;
    private final Runnable afterTake;

    BufferResultSlot(ImprovedCraftingGridBlockEntity terminal, CraftingContainer craftingContainer,
                     Container resultContainer, int x, int y, Runnable afterTake) {
        super(resultContainer, 0, x, y);
        this.terminal = terminal;
        this.craftingContainer = craftingContainer;
        this.afterTake = afterTake;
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
        afterTake.run();
    }
}
