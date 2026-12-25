package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.okkara.logicraft.item.ChemicalCapsuleItem;
import net.okkara.logicraft.item.ChemicalContent;
import net.okkara.logicraft.item.FluidCapsuleItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidCapsuleInventoryTest {

    private static ItemStack waterCapsule() {
        return FluidCapsuleItem.filled(new FluidStack(Fluids.WATER, FluidCapsuleItem.CAPACITY));
    }

    @Test
    void capsuleEmptiesIntoTankAndIsUsedUp() {
        FluidTank tank = new FluidTank(4000);
        FluidCapsuleInventory inventory = new FluidCapsuleInventory(tank);

        assertTrue(inventory.insertItem(0, waterCapsule(), false).isEmpty());
        assertEquals(FluidCapsuleItem.CAPACITY, tank.getFluidAmount());
        assertEquals(Fluids.WATER, tank.getFluid().getFluid());
    }

    @Test
    void capsuleIsRefusedWholeWhenTankLacksRoom() {
        FluidTank tank = new FluidTank(500);
        FluidCapsuleInventory inventory = new FluidCapsuleInventory(tank);
        ItemStack capsule = waterCapsule();

        assertEquals(capsule.getCount(), inventory.insertItem(0, capsule, false).getCount());
        assertEquals(0, tank.getFluidAmount());
    }

    @Test
    void tankWithADifferentFluidRefusesAndItemsAreNeverAccepted() {
        FluidTank tank = new FluidTank(4000);
        tank.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE);
        FluidCapsuleInventory inventory = new FluidCapsuleInventory(tank);

        assertEquals(1, inventory.insertItem(0, waterCapsule(), false).getCount());
        assertEquals(1, inventory.insertItem(0, new ItemStack(Items.COBBLESTONE), false).getCount());
        assertEquals(Fluids.LAVA, tank.getFluid().getFluid());
    }

    @Test
    void chemicalCapsuleGoesIntoAChemicalPortOnly() {
        ResourceLocation hydrogen = ResourceLocation.parse("mekanism:hydrogen");
        ItemStack capsule = ChemicalCapsuleItem.filled(new ChemicalContent(hydrogen, 1000));
        long[] stored = {0};
        ChemicalPort port = new ChemicalPort() {
            public List<ChemicalContent> contents() {
                return List.of();
            }

            public long insert(ChemicalContent chemical, boolean simulate) {
                long accepted = Math.min(chemical.amount(), 4000 - stored[0]);
                if (!simulate) {
                    stored[0] += accepted;
                }
                return accepted;
            }

            public ChemicalContent extract(ChemicalContent chemical, boolean simulate) {
                return chemical.withAmount(0);
            }
        };

        assertEquals(1, new FluidCapsuleInventory(new FluidTank(4000)).insertItem(0, capsule, false).getCount());
        FluidCapsuleInventory withPort = new FluidCapsuleInventory(null, f -> true, port, id -> true);
        assertTrue(withPort.insertItem(0, capsule, false).isEmpty());
        assertEquals(1000, stored[0]);
        assertEquals(1, new FluidCapsuleInventory(null, f -> true, port, id -> false).insertItem(0, capsule, false).getCount());
        assertEquals(1, withPort.insertItem(0, waterCapsule(), false).getCount());
    }
}
