package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PipeTransferLogicTest {

    @Test
    void countMatchingSumsOnlyTheSameItem() {
        ItemStackHandler chest = new ItemStackHandler(4);
        chest.setStackInSlot(0, new ItemStack(Items.DIRT, 10));
        chest.setStackInSlot(1, new ItemStack(Items.STONE, 7));
        chest.setStackInSlot(3, new ItemStack(Items.DIRT, 5));

        assertEquals(15, PipeTransferLogic.countMatching(chest, new ItemStack(Items.DIRT)));
        assertEquals(0, PipeTransferLogic.countMatching(chest, new ItemStack(Items.GLASS)));
    }

    @Test
    void totalDeficitIsTargetMinusWhatTheInventoryHolds() {
        ItemStackHandler chest = new ItemStackHandler(3);
        chest.setStackInSlot(0, new ItemStack(Items.DIRT, 20));
        chest.setStackInSlot(2, new ItemStack(Items.DIRT, 10));

        assertEquals(34, PipeTransferLogic.stockDeficit(new ItemStack(Items.DIRT, 64), chest, false));
    }

    @Test
    void perSlotDeficitSumsWhatEachSlotLacks() {
        ItemStackHandler chest = new ItemStackHandler(3);
        chest.setStackInSlot(0, new ItemStack(Items.DIRT, 20));

        // Slot 0 lacks 12 to reach 32, and the two empty slots lack 32 each.
        assertEquals(12 + 32 + 32, PipeTransferLogic.stockDeficit(new ItemStack(Items.DIRT, 32), chest, true));
    }

    @Test
    void perSlotDeficitSkipsSlotsHoldingSomethingElse() {
        ItemStackHandler chest = new ItemStackHandler(2);
        chest.setStackInSlot(0, new ItemStack(Items.STONE, 1));

        assertEquals(16, PipeTransferLogic.stockDeficit(new ItemStack(Items.DIRT, 16), chest, true));
    }
}
