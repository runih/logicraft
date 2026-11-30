package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * An attached crafter's own handler followed by the pipe's ingredient buffer. The buffer is
 * insert-only here — nothing in the network can pull ingredients back out through it — and with
 * {@code visible} false it also reads as empty, so it never shows up as supply stock. Only the
 * pipe's own pulls use the visible form, so what's already buffered counts toward what's wanted.
 */
final class CraftingIngredientView implements IItemHandler {

    private final IItemHandler crafter;
    private final IItemHandler buffer;
    private final boolean visible;

    CraftingIngredientView(IItemHandler crafter, IItemHandler buffer, boolean visible) {
        this.crafter = crafter;
        this.buffer = buffer;
        this.visible = visible;
    }

    @Override
    public int getSlots() {
        return crafter.getSlots() + buffer.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        int split = crafter.getSlots();
        if (slot < split) {
            return crafter.getStackInSlot(slot);
        }
        return visible ? buffer.getStackInSlot(slot - split) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        int split = crafter.getSlots();
        return slot < split ? crafter.insertItem(slot, stack, simulate) : buffer.insertItem(slot - split, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        int split = crafter.getSlots();
        return slot < split ? crafter.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        int split = crafter.getSlots();
        return slot < split ? crafter.getSlotLimit(slot) : buffer.getSlotLimit(slot - split);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        int split = crafter.getSlots();
        return slot < split ? crafter.isItemValid(slot, stack) : buffer.isItemValid(slot - split, stack);
    }
}
