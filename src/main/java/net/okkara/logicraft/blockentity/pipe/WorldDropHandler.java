package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Stands in for an inventory on a pipe that has none attached: it accepts everything and, instead
 * of storing it, drops each inserted stack as an item entity at the pipe. Never holds anything, so
 * there is nothing to extract.
 */
final class WorldDropHandler implements IItemHandler {

    private static final int PICKUP_DELAY_TICKS = 20;

    private final Level level;
    private final BlockPos pipePos;

    WorldDropHandler(Level level, BlockPos pipePos) {
        this.level = level;
        this.pipePos = pipePos;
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
        if (!simulate && !stack.isEmpty() && !level.isClientSide) {
            Vec3 center = Vec3.atCenterOf(pipePos);
            ItemEntity dropped = new ItemEntity(level, center.x, center.y, center.z, stack.copy());
            dropped.setPickUpDelay(PICKUP_DELAY_TICKS);
            level.addFreshEntity(dropped);
        }
        return ItemStack.EMPTY;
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
