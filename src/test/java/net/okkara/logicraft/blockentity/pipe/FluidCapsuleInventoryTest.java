package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.okkara.logicraft.item.FluidCapsuleItem;
import org.junit.jupiter.api.Test;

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
}
