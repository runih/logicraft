package net.okkara.logicraft.logistics;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobileChestFilterHandlerTest {

    @Test
    void anOversizedStackIsSplitOverSlotsInsteadOfPilingIntoOne() {
        SimpleContainer chest = new SimpleContainer(27);
        ItemStack rest = MobileChestFilterHandler.addAll(chest, new ItemStack(Items.COBBLESTONE, 448));
        assertTrue(rest.isEmpty());
        int total = 0;
        for (ItemStack stack : chest.getItems()) {
            assertTrue(stack.getCount() <= stack.getMaxStackSize());
            total += stack.getCount();
        }
        assertEquals(448, total);
    }

    @Test
    void whatDoesNotFitIsReturned() {
        SimpleContainer chest = new SimpleContainer(2);
        ItemStack rest = MobileChestFilterHandler.addAll(chest, new ItemStack(Items.COBBLESTONE, 200));
        assertEquals(72, rest.getCount());
    }
}
