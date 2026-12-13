package net.okkara.logicraft.item.module;

import net.okkara.logicraft.item.MaskCardItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogicCardConfigTest {

    private static final boolean[] ALL_KEYED = {true, true, true, true};

    @Test
    void maskAcceptsOnlySwitchedOnLevels() {
        int mask = 1 << 3 | 1 << 5 | 1 << 6;
        assertTrue(MaskCardItem.accepts(mask, 5));
        assertFalse(MaskCardItem.accepts(mask, 4));
        assertFalse(MaskCardItem.accepts(mask, 16));
        assertEquals("3, 5, 6", MaskCardItem.describe(mask));
    }

    @Test
    void noMaskCardCountsEveryLevelAboveZero() {
        assertFalse(MaskCardItem.accepts(LogicCardConfig.NO_MASK, 0));
        assertTrue(MaskCardItem.accepts(LogicCardConfig.NO_MASK, 1));
        assertTrue(MaskCardItem.accepts(LogicCardConfig.NO_MASK, 15));
    }

    @Test
    void combineRowsLookAtTheirOwnKey() {
        int[] masks = {1 << 4, 1 << 2, LogicCardConfig.NO_MASK, LogicCardConfig.NO_MASK};
        boolean[] rows = LogicCardConfig.rowsOn(LogicCardConfig.MODE_COMBINE, ALL_KEYED, masks, new int[]{4, 3, 0, 9});
        assertArrayEquals(new boolean[]{true, false, false, true}, rows);
    }

    @Test
    void splitSortsOneKeyIntoFourRows() {
        int[] masks = {1 << 1 | 1 << 3, 1 << 2, 1 << 3, 0};
        boolean[] rows = LogicCardConfig.rowsOn(LogicCardConfig.MODE_SPLIT, new boolean[]{true, false, false, false}, masks, new int[]{3, 0, 0, 0});
        assertArrayEquals(new boolean[]{true, false, true, false}, rows);
    }

    @Test
    void rowWithoutKeyIsNeverOn() {
        boolean[] rows = LogicCardConfig.rowsOn(LogicCardConfig.MODE_COMBINE, new boolean[]{false, true, false, false},
                new int[]{MaskCardItem.ALL, MaskCardItem.ALL, MaskCardItem.ALL, MaskCardItem.ALL}, new int[]{5, 5, 5, 5});
        assertArrayEquals(new boolean[]{false, true, false, false}, rows);
    }
}
