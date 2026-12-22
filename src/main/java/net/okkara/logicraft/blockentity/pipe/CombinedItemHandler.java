package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;

/**
 * Presents several {@link IItemHandler}s (e.g. one per side a Provider pipe is attached to an
 * inventory on) as a single handler with one concatenated slot range — unlike Forge's own {@code
 * CombinedInvWrapper}, this doesn't require each one to be {@code IItemHandlerModifiable}.
 */
final class CombinedItemHandler implements IItemHandler {

    private final List<IItemHandler> handlers;

    CombinedItemHandler(List<IItemHandler> handlers) {
        this.handlers = handlers;
    }

    @Override
    public int getSlots() {
        int total = 0;
        for (IItemHandler handler : handlers) {
            total += handler.getSlots();
        }
        return total;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        Local local = locate(slot);
        return local.handler.getStackInSlot(local.slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        Local local = locate(slot);
        return local.handler.insertItem(local.slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        Local local = locate(slot);
        return local.handler.extractItem(local.slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        Local local = locate(slot);
        return local.handler.getSlotLimit(local.slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        Local local = locate(slot);
        return local.handler.isItemValid(local.slot, stack);
    }

    private Local locate(int slot) {
        int remaining = slot;
        for (IItemHandler handler : handlers) {
            int slots = handler.getSlots();
            if (remaining < slots) {
                return new Local(handler, remaining);
            }
            remaining -= slots;
        }
        throw new IndexOutOfBoundsException("Slot " + slot + " out of range for combined handler with " + getSlots() + " slots");
    }

    private record Local(IItemHandler handler, int slot) {
    }
}
