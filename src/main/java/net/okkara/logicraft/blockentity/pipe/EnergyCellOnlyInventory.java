package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.item.EnergyCellItem;

/** Wraps a chest so that only charged Energy Cells go in, which keeps an Energy Supply pipe from becoming a catch-all for ordinary items. */
final class EnergyCellOnlyInventory implements IItemHandler {

    private final IItemHandler inner;

    EnergyCellOnlyInventory(IItemHandler inner) {
        this.inner = inner;
    }

    @Override
    public int getSlots() {
        return inner.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return inner.getStackInSlot(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return isItemValid(slot, stack) ? inner.insertItem(slot, stack, simulate) : stack;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return inner.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return inner.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return EnergyCellItem.energy(stack) > 0 && inner.isItemValid(slot, stack);
    }
}
