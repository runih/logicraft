package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.okkara.logicraft.registry.ModBlocks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerminusPipeBlockEntityTest {

    private static TerminusPipeBlockEntity terminus() {
        return new TerminusPipeBlockEntity(BlockPos.ZERO, ModBlocks.TERMINUS_PIPE.get().defaultBlockState());
    }

    @Test
    void takesOverflowOnlyForListedItems() {
        TerminusPipeBlockEntity pipe = terminus();
        pipe.filterSlots().setStackInSlot(0, new ItemStack(Items.COBBLESTONE));

        assertTrue(pipe.isOverflowDestinationFor(new ItemStack(Items.COBBLESTONE)));
        assertFalse(pipe.isOverflowDestinationFor(new ItemStack(Items.DIRT)));
    }

    @Test
    void everythingToggleTakesAnyOverflow() {
        TerminusPipeBlockEntity pipe = terminus();
        pipe.setAcceptsEverything(true);

        assertTrue(pipe.isOverflowDestinationFor(new ItemStack(Items.DIRT)));
    }

    @Test
    void neverActsAsASpecificDestinationOrCatchAll() {
        TerminusPipeBlockEntity pipe = terminus();
        pipe.filterSlots().setStackInSlot(0, new ItemStack(Items.COBBLESTONE));
        pipe.setAcceptsEverything(true);

        assertFalse(pipe.isBasicDestinationFor(new ItemStack(Items.COBBLESTONE)));
        assertFalse(pipe.isBasicCatchAll());
    }
}
