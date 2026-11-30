package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * View of an inventory that always leaves one item of each kind behind: the last slot holding a
 * kind reports one less than it has and can't be drained past that. Insertion is untouched. This
 * is what a Polymorph module's pipe shows the network, so the kind it keeps stocked never
 * disappears from the attached chest.
 */
final class ReserveLastHandler implements IItemHandler {

    private final IItemHandler delegate;

    ReserveLastHandler(IItemHandler delegate) {
        this.delegate = delegate;
    }

    @Override
    public int getSlots() {
        return delegate.getSlots();
    }

    private int visibleCount(int slot) {
        ItemStack stack = delegate.getStackInSlot(slot);
        if (stack.isEmpty()) {
            return 0;
        }
        for (int i = slot + 1; i < delegate.getSlots(); i++) {
            if (ItemStack.isSameItemSameComponents(stack, delegate.getStackInSlot(i))) {
                return stack.getCount();
            }
        }
        return stack.getCount() - 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        ItemStack stack = delegate.getStackInSlot(slot);
        int visible = visibleCount(slot);
        return visible <= 0 ? ItemStack.EMPTY : stack.copyWithCount(visible);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return delegate.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        int visible = visibleCount(slot);
        return visible <= 0 ? ItemStack.EMPTY : delegate.extractItem(slot, Math.min(amount, visible), simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return delegate.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return delegate.isItemValid(slot, stack);
    }
}
