package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.item.EnergyCellItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnergyCellInventoryTest {

    @Test
    void cellEmptiesIntoStorageAndIsUsedUp() {
        EnergyStorage battery = new EnergyStorage(10_000);
        FluidCapsuleInventory inventory = FluidCapsuleInventory.forEnergy(battery);

        assertTrue(inventory.insertItem(0, EnergyCellItem.charged(3_800), false).isEmpty());
        assertEquals(3_800, battery.getEnergyStored());
    }

    @Test
    void cellIsRefusedWholeWhenStorageLacksRoom() {
        EnergyStorage battery = new EnergyStorage(3_000);
        FluidCapsuleInventory inventory = FluidCapsuleInventory.forEnergy(battery);
        ItemStack cell = EnergyCellItem.charged(3_800);

        assertEquals(cell, inventory.insertItem(0, cell, false));
        assertEquals(0, battery.getEnergyStored());
        assertFalse(inventory.isItemValid(0, EnergyCellItem.charged(0)));
    }

    @Test
    void chargeLosesFivePercentAndGrowsFourfoldPerMk() {
        assertEquals(3_800, EnergyCellItem.storedFrom(EnergyCellItem.drainFor(2)));
        assertEquals(EnergyCellItem.drainFor(2) * 4, EnergyCellItem.drainFor(3));
        assertEquals(256_000, EnergyCellItem.drainFor(5));
    }

    @Test
    void supplyChestTakesChargedCellsOnly() {
        ItemStackHandler chest = new ItemStackHandler(3);
        EnergyCellOnlyInventory inventory = new EnergyCellOnlyInventory(chest);
        ItemStack dirt = new ItemStack(Items.DIRT);

        assertEquals(dirt, inventory.insertItem(0, dirt, false));
        assertTrue(inventory.insertItem(0, EnergyCellItem.charged(3_800), false).isEmpty());
        assertEquals(3_800, EnergyCellItem.energy(chest.getStackInSlot(0)));
    }

    @Test
    void chargerStopsAtTheKeepLevel() {
        EnergyStorage source = new EnergyStorage(10_000, 10_000, 10_000, 6_000);

        assertTrue(PipeTransferLogic.keepsLevel(source, 1_000, 50));
        assertFalse(PipeTransferLogic.keepsLevel(source, 1_100, 50));
        assertTrue(PipeTransferLogic.keepsLevel(source, 6_000, 0));
    }
}
