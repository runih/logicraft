package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.item.ChemicalCapsuleItem;
import net.okkara.logicraft.item.ChemicalContent;
import net.okkara.logicraft.item.FluidCapsuleItem;

import javax.annotation.Nullable;

import java.util.function.Predicate;

/**
 * Lets the item-based delivery code hand a filled capsule to a tank: inserting a capsule empties it
 * into the fluid handler and uses the capsule up. A capsule is taken whole or not at all, and the
 * adapter never holds anything itself.
 */
final class FluidCapsuleInventory implements IItemHandler {

    @Nullable
    private final IFluidHandler tank;
    private final Predicate<FluidStack> accepts;
    @Nullable
    private final ChemicalPort chemicals;
    private final Predicate<ResourceLocation> acceptsChemical;

    FluidCapsuleInventory(IFluidHandler tank) {
        this(tank, fluid -> true);
    }

    /** {@code accepts} lets an outlet refuse fluids it isn't set to take; the capsule then goes elsewhere or back. */
    FluidCapsuleInventory(IFluidHandler tank, Predicate<FluidStack> accepts) {
        this(tank, accepts, null, id -> true);
    }

    /** Either handler may be {@code null}; a capsule of a kind without a handler is refused. */
    FluidCapsuleInventory(@Nullable IFluidHandler tank, Predicate<FluidStack> accepts,
                          @Nullable ChemicalPort chemicals, Predicate<ResourceLocation> acceptsChemical) {
        this.tank = tank;
        this.accepts = accepts;
        this.chemicals = chemicals;
        this.acceptsChemical = acceptsChemical;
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
        ChemicalContent chemical = ChemicalCapsuleItem.chemical(stack);
        if (chemical != null) {
            return insertChemical(chemical, stack, simulate);
        }
        FluidStack fluid = FluidCapsuleItem.contents(stack);
        if (tank == null || fluid.isEmpty() || !accepts.test(fluid)) {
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

    private ItemStack insertChemical(ChemicalContent chemical, ItemStack stack, boolean simulate) {
        if (chemicals == null || stack.getCount() != 1 || !acceptsChemical.test(chemical.id())
                || chemicals.insert(chemical, true) < chemical.amount()) {
            return stack;
        }
        if (!simulate) {
            chemicals.insert(chemical, false);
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
        ChemicalContent chemical = ChemicalCapsuleItem.chemical(stack);
        if (chemical != null) {
            return chemicals != null && acceptsChemical.test(chemical.id());
        }
        FluidStack fluid = FluidCapsuleItem.contents(stack);
        return tank != null && !fluid.isEmpty() && accepts.test(fluid);
    }
}
