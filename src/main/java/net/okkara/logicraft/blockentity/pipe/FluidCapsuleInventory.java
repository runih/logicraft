package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.item.ChemicalCapsuleItem;
import net.okkara.logicraft.item.ChemicalContent;
import net.okkara.logicraft.item.EnergyCellItem;
import net.okkara.logicraft.item.FluidCapsuleItem;

import javax.annotation.Nullable;

import java.util.function.Predicate;

/**
 * Lets the item-based delivery code hand a filled capsule to a tank: inserting a capsule empties it
 * into the fluid handler and uses the capsule up. An Energy Cell is poured into an energy storage the same way.
 * A capsule or cell is taken whole or not at all, and the adapter never holds anything itself.
 */
final class FluidCapsuleInventory implements IItemHandler {

    @Nullable
    private final IFluidHandler tank;
    private final Predicate<FluidStack> accepts;
    @Nullable
    private final ChemicalPort chemicals;
    private final Predicate<ResourceLocation> acceptsChemical;
    @Nullable
    private final IEnergyStorage energy;

    /** An adapter that only takes Energy Cells, for an Energy Discharger. */
    static FluidCapsuleInventory forEnergy(@Nullable IEnergyStorage energy) {
        return new FluidCapsuleInventory(null, fluid -> false, null, id -> false, energy);
    }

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
        this(tank, accepts, chemicals, acceptsChemical, null);
    }

    private FluidCapsuleInventory(@Nullable IFluidHandler tank, Predicate<FluidStack> accepts,
                                  @Nullable ChemicalPort chemicals, Predicate<ResourceLocation> acceptsChemical,
                                  @Nullable IEnergyStorage energy) {
        this.energy = energy;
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
        if (EnergyCellItem.isCell(stack)) {
            return insertEnergy(stack, simulate);
        }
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

    private ItemStack insertEnergy(ItemStack stack, boolean simulate) {
        int stored = EnergyCellItem.energy(stack);
        if (energy == null || stored <= 0 || stack.getCount() != 1 || energy.receiveEnergy(stored, true) < stored) {
            return stack;
        }
        if (!simulate) {
            energy.receiveEnergy(stored, false);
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
        if (EnergyCellItem.isCell(stack)) {
            return energy != null && EnergyCellItem.energy(stack) > 0;
        }
        ChemicalContent chemical = ChemicalCapsuleItem.chemical(stack);
        if (chemical != null) {
            return chemicals != null && acceptsChemical.test(chemical.id());
        }
        FluidStack fluid = FluidCapsuleItem.contents(stack);
        return tank != null && !fluid.isEmpty() && accepts.test(fluid);
    }
}
