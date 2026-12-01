package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * View of an inventory where each slot takes at most a target amount of a kind: a stack matching
 * one of {@code targets} stops being accepted once the slot holds that target's count. Stacking
 * inserts therefore spread over the slots instead of piling into the first one, which is how a
 * Request set to "per slot" fills every cell of a chest with the filter's amount. Anything not
 * matching a target, and every extraction, is untouched.
 */
final class PerSlotLimitHandler implements IItemHandler {

    private final IItemHandler delegate;
    private final List<ItemStack> targets;

    PerSlotLimitHandler(IItemHandler delegate, List<ItemStack> targets) {
        this.delegate = delegate;
        this.targets = targets;
    }

    /**
     * What each slot that can still take {@code template}'s item lacks to reach its target count,
     * in the order a stacking insert would fill them: slots already holding the item first, then empty ones.
     */
    static List<Integer> slotRooms(IItemHandler inventory, ItemStack template) {
        PerSlotLimitHandler limited = new PerSlotLimitHandler(inventory, List.of(template));
        int probeCount = Math.max(1, template.getMaxStackSize());
        List<Integer> holding = new ArrayList<>();
        List<Integer> empty = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            int room = probeCount - limited.insertItem(slot, template.copyWithCount(probeCount), true).getCount();
            if (room > 0) {
                (inventory.getStackInSlot(slot).isEmpty() ? empty : holding).add(room);
            }
        }
        holding.addAll(empty);
        return holding;
    }

    private ItemStack targetFor(ItemStack stack) {
        for (ItemStack target : targets) {
            if (!target.isEmpty() && ItemStack.isSameItemSameComponents(target, stack)) {
                return target;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlots() {
        return delegate.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return delegate.getStackInSlot(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack target = targetFor(stack);
        if (target.isEmpty()) {
            return delegate.insertItem(slot, stack, simulate);
        }
        int room = target.getCount() - delegate.getStackInSlot(slot).getCount();
        if (room <= 0) {
            return stack;
        }
        if (stack.getCount() <= room) {
            return delegate.insertItem(slot, stack, simulate);
        }
        ItemStack rest = delegate.insertItem(slot, stack.copyWithCount(room), simulate);
        return stack.copyWithCount(stack.getCount() - room + rest.getCount());
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return delegate.extractItem(slot, amount, simulate);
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
