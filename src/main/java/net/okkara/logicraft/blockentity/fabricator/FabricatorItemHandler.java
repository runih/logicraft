package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The capability view of a Fabricator: slots 0-2 are the grid (insert-only — nothing may pull a
 * part-assembled ingredient back out through here), slot 3 is the output (extract-only, like a
 * furnace's). Backed directly by the block entity's own {@link AbstractFabricatorBlockEntity#grid}
 * and {@link AbstractFabricatorBlockEntity#output} lists, so changes through this handler are real
 * changes to the block, not a copy.
 */
final class FabricatorItemHandler implements IItemHandler {

    private final AbstractFabricatorBlockEntity fabricator;

    FabricatorItemHandler(AbstractFabricatorBlockEntity fabricator) {
        this.fabricator = fabricator;
    }

    @Override
    public int getSlots() {
        return 4;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot < 3 ? fabricator.grid().get(slot) : fabricator.output().get(0);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (slot >= 3 || stack.isEmpty()) {
            return stack;
        }
        ItemStack existing = fabricator.grid().get(slot);
        if (existing.isEmpty()) {
            int accepted = Math.min(stack.getCount(), stack.getMaxStackSize());
            if (!simulate) {
                fabricator.grid().set(slot, stack.copyWithCount(accepted));
                fabricator.syncToClients();
            }
            ItemStack remainder = stack.copy();
            remainder.shrink(accepted);
            return remainder;
        }
        if (!ItemStack.isSameItemSameComponents(existing, stack)) {
            return stack;
        }
        int room = existing.getMaxStackSize() - existing.getCount();
        int accepted = Math.min(room, stack.getCount());
        if (accepted <= 0) {
            return stack;
        }
        if (!simulate) {
            existing.grow(accepted);
            fabricator.syncToClients();
        }
        ItemStack remainder = stack.copy();
        remainder.shrink(accepted);
        return remainder;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot != 3 || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack existing = fabricator.output().get(0);
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int take = Math.min(amount, existing.getCount());
        ItemStack extracted = existing.copyWithCount(take);
        if (!simulate) {
            existing.shrink(take);
            if (existing.isEmpty()) {
                fabricator.output().set(0, ItemStack.EMPTY);
            }
            fabricator.syncToClients();
        }
        return extracted;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot < 3;
    }
}
