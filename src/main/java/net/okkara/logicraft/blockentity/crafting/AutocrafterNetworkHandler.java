package net.okkara.logicraft.blockentity.crafting;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The single capability a pipe attached to the Autocrafter's connector face actually sees: the 9
 * grid slots ({@link AutocrafterItemHandler} — insert-only, feeding ingredients in) followed by one
 * more slot backed by {@link AutocrafterBlockEntity#outputBuffer()}. Unlike the grid, that slot is
 * genuinely extractable, so the crafted result is real network supply — something a Request or
 * Withdraw pipe (or the network's aggregated-inventory listing) can see and pull from on its own,
 * the same way it would from any chest a Supply pipe is attached to, without first needing a
 * standing "want" registered for it.
 */
final class AutocrafterNetworkHandler implements IItemHandler {

    private static final int GRID_SLOTS = AutocrafterBlockEntity.GRID_SIZE;
    private static final int OUTPUT_SLOT = GRID_SLOTS;

    private final AutocrafterBlockEntity autocrafter;

    AutocrafterNetworkHandler(AutocrafterBlockEntity autocrafter) {
        this.autocrafter = autocrafter;
    }

    @Override
    public int getSlots() {
        return GRID_SLOTS + 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == OUTPUT_SLOT ? autocrafter.outputBuffer().getStackInSlot(0) : autocrafter.itemHandler().getStackInSlot(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        // The output slot is only ever filled by AutocrafterBlockEntity#ejectResult, never by
        // something arriving through the network — a pipe can feed ingredients into the grid, but
        // can never push an item straight into the finished-result slot.
        return slot == OUTPUT_SLOT ? stack : autocrafter.itemHandler().insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        // The grid never yields anything through the network either (same convention as
        // AutocrafterItemHandler#extractItem) — only the finished result does.
        return slot == OUTPUT_SLOT ? autocrafter.outputBuffer().extractItem(0, amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return slot == OUTPUT_SLOT ? autocrafter.outputBuffer().getSlotLimit(0) : autocrafter.itemHandler().getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot != OUTPUT_SLOT && autocrafter.itemHandler().isItemValid(slot, stack);
    }
}
