package net.okkara.logicraft.item.module;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedstoneModuleConfigTest {

    private static boolean eval(int gate, boolean not, boolean[] keyed, boolean... satisfied) {
        return RedstoneModuleConfig.evaluate(gate, not, keyed, satisfied);
    }

    @Test
    void andNeedsEveryKeyedInputAndIgnoresEmptySlots() {
        boolean[] keyed = {true, true, false, false};
        assertTrue(eval(RedstoneModuleConfig.GATE_AND, false, keyed, true, true, false, false));
        assertFalse(eval(RedstoneModuleConfig.GATE_AND, false, keyed, true, false, false, false));
    }

    @Test
    void orNeedsOneAndXorExactlyOne() {
        boolean[] keyed = {true, true, true, false};
        assertTrue(eval(RedstoneModuleConfig.GATE_OR, false, keyed, false, true, true, false));
        assertFalse(eval(RedstoneModuleConfig.GATE_XOR, false, keyed, false, true, true, false));
        assertTrue(eval(RedstoneModuleConfig.GATE_XOR, false, keyed, false, true, false, false));
    }

    @Test
    void notOutFlipsTheResultButNoInputsStaysOff() {
        boolean[] keyed = {true, false, false, false};
        assertFalse(eval(RedstoneModuleConfig.GATE_OR, true, keyed, true, false, false, false));
        assertTrue(eval(RedstoneModuleConfig.GATE_OR, true, keyed, false, false, false, false));
        assertFalse(eval(RedstoneModuleConfig.GATE_AND, true, new boolean[4], false, false, false, false));
    }

    @Test
    void thresholdAndInvertDecideWhetherALevelCounts() {
        assertTrue(RedstoneModuleConfig.isSatisfied(8, 8, false));
        assertFalse(RedstoneModuleConfig.isSatisfied(7, 8, false));
        assertTrue(RedstoneModuleConfig.isSatisfied(0, 1, true));
    }

    @Test
    void passSidesToggleIndependentlyPerSide() {
        ItemStack module = new ItemStack(Items.STICK);
        assertEquals(0, RedstoneModuleConfig.passSides(module));
        RedstoneModuleConfig.togglePassSide(module, 1);
        RedstoneModuleConfig.togglePassSide(module, 5);
        assertEquals(0b100010, RedstoneModuleConfig.passSides(module));
        RedstoneModuleConfig.togglePassSide(module, 1);
        assertEquals(0b100000, RedstoneModuleConfig.passSides(module));
    }
}
