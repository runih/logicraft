package net.okkara.logicraft.item.storage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StorageCardItemTest {

    @Test
    void noTierMeansNoCapacity() {
        assertEquals(0, StorageCardItem.capacityOfTier(0));
        assertEquals(0, StorageCardItem.capacityOfTier(-1));
    }

    @Test
    void everyTierDoublesTheCapacity() {
        assertEquals(54, StorageCardItem.capacityOfTier(1));
        for (int tier = 2; tier <= StorageCardItem.MAX_TIER; tier++) {
            assertEquals(2 * StorageCardItem.capacityOfTier(tier - 1), StorageCardItem.capacityOfTier(tier));
        }
    }
}
