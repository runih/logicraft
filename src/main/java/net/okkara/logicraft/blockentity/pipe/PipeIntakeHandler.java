package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;

/**
 * Insert-only face of a pipe, so blocks that push items out on their own (a Mekanism Digital
 * Miner's auto-eject, hoppers, ...) can feed the network. Anything inserted is routed like an
 * Extractor's output; nothing can be taken back out.
 */
final class PipeIntakeHandler implements IItemHandler {

    private final PipeBlockEntity pipe;
    private final boolean fromAttachedInventory;

    PipeIntakeHandler(PipeBlockEntity pipe, boolean fromAttachedInventory) {
        this.pipe = pipe;
        this.fromAttachedInventory = fromAttachedInventory;
    }

    @Override
    public int getSlots() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!(pipe.getLevel() instanceof ServerLevel serverLevel)) {
            return stack;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(pipe.getBlockPos());
        if (network == null) {
            return stack;
        }
        return PipeTransferLogic.acceptFromOutside(pipe.getBlockPos(), fromAttachedInventory, network, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return true;
    }
}
