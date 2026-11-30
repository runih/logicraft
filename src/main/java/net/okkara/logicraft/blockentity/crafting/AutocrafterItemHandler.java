package net.okkara.logicraft.blockentity.crafting;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Exposes {@link AutocrafterBlockEntity}'s 9 grid slots directly as a capability — insert-only
 * (extraction always returns empty, same convention as the Fabricators' grid slots), capped at one
 * item per slot ({@link #getSlotLimit}) regardless of the item's own stack size, and only into
 * whichever slot's {@link AutocrafterBlockEntity#slotTemplate()} already remembers that item type.
 * A Crafting Pipe/Module never invents a new slot assignment; it only ever refills, one at a time,
 * a pattern the player (or JEI's recipe-transfer) already set up by hand in the grid.
 */
final class AutocrafterItemHandler implements IItemHandler {

    private final AutocrafterBlockEntity autocrafter;

    AutocrafterItemHandler(AutocrafterBlockEntity autocrafter) {
        this.autocrafter = autocrafter;
    }

    @Override
    public int getSlots() {
        return AutocrafterBlockEntity.GRID_SIZE;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return autocrafter.grid().get(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || !isItemValid(slot, stack)) {
            return stack;
        }
        NonNullList<ItemStack> grid = autocrafter.grid();
        ItemStack existing = grid.get(slot);
        int limit = Math.min(stack.getMaxStackSize(), getSlotLimit(slot));

        if (existing.isEmpty()) {
            int toInsert = Math.min(stack.getCount(), limit);
            if (!simulate) {
                grid.set(slot, stack.copyWithCount(toInsert));
                autocrafter.onGridChanged();
            }
            return toInsert >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - toInsert);
        }

        if (!ItemStack.isSameItemSameComponents(existing, stack)) {
            return stack;
        }
        int room = limit - existing.getCount();
        if (room <= 0) {
            return stack;
        }
        int toInsert = Math.min(stack.getCount(), room);
        if (!simulate) {
            existing.grow(toInsert);
            autocrafter.onGridChanged();
        }
        return toInsert >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - toInsert);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        ItemStack template = autocrafter.slotTemplate().get(slot);
        return !template.isEmpty() && ItemStack.isSameItemSameComponents(template, stack);
    }
}
