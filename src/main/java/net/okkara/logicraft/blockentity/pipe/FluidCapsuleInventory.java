package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.item.FluidCapsuleItem;

import java.util.function.Predicate;

/**
 * Lets the item-based delivery code hand a filled capsule to a tank: inserting a capsule empties it
 * into the fluid handler and uses the capsule up. A capsule is taken whole or not at all, and the
 * adapter never holds anything itself.
 */
final class FluidCapsuleInventory implements IItemHandler {

    private final IFluidHandler tank;
    private final Predicate<FluidStack> accepts;

    FluidCapsuleInventory(IFluidHandler tank) {
        this(tank, fluid -> true);
    }

    /** {@code accepts} lets an outlet refuse fluids it isn't set to take; the capsule then goes elsewhere or back. */
    FluidCapsuleInventory(IFluidHandler tank, Predicate<FluidStack> accepts) {
        this.tank = tank;
        this.accepts = accepts;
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
        FluidStack fluid = FluidCapsuleItem.contents(stack);
        if (fluid.isEmpty() || !accepts.test(fluid)) {
            return stack;
        }
        int total = fluid.getAmount() * stack.getCount();
        if (stack.getCount() != 1 || tank.fill(fluid, IFluidHandler.FluidAction.SIMULATE) < total) {
            return stack;
        }
        if (!simulate) {
            tank.fill(fluid, IFluidHandler.FluidAction.EXECUTE);
        }
        return ItemStack.EMPTY;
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
        FluidStack fluid = FluidCapsuleItem.contents(stack);
        return !fluid.isEmpty() && accepts.test(fluid);
    }
}
