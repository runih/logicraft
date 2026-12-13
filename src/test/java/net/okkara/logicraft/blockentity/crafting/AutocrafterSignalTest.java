package net.okkara.logicraft.blockentity.crafting;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AutocrafterSignalTest {

    private static final int[] DEFAULTS = {1, 2, 4, 8};

    @Test
    void activeStatesAreOrTogetherSoTheSignalReadsBackAsBits() {
        assertEquals(0, AutocrafterBlockEntity.combineLevels(0b0000, DEFAULTS));
        assertEquals(1 | 4, AutocrafterBlockEntity.combineLevels(0b0101, DEFAULTS));
        assertEquals(15, AutocrafterBlockEntity.combineLevels(0b1111, DEFAULTS));
    }

    @Test
    void overlappingLevelsMergeAndNeverExceedFifteen() {
        assertEquals(3, AutocrafterBlockEntity.combineLevels(0b0011, new int[] {3, 3, 0, 0}));
        assertEquals(15, AutocrafterBlockEntity.combineLevels(0b1111, new int[] {15, 15, 15, 15}));
    }
}
