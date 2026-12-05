package net.okkara.logicraft.block.pipe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeTierTest {

    private static final int TICKS_PER_SECOND = 20;

    @Test
    void itemsPerSecondMatchesBatchSizeAndInterval() {
        for (PipeTier tier : PipeTier.values()) {
            assertEquals(tier.itemsPerSecond(), tier.batchSize() * TICKS_PER_SECOND / tier.intervalTicks(),
                    tier + " rate does not match its batch size and interval");
        }
    }

    @Test
    void tiersGetFasterAndStrongerInOrder() {
        PipeTier[] tiers = PipeTier.values();
        for (int i = 1; i < tiers.length; i++) {
            assertTrue(tiers[i].itemsPerSecond() > tiers[i - 1].itemsPerSecond());
            assertTrue(tiers[i].upgradeRateBonus() > tiers[i - 1].upgradeRateBonus());
            assertTrue(tiers[i].routingRfPerTick() > tiers[i - 1].routingRfPerTick());
        }
    }

    @Test
    void fourEmeraldUpgradesOnTheBaseRateReachSixteenThousand() {
        int baseRate = 500;
        assertEquals(16_000, baseRate + 4 * PipeTier.EMERALD.upgradeRateBonus());
    }

    @Test
    void registryIdsAreLowercaseNames() {
        for (PipeTier tier : PipeTier.values()) {
            assertEquals(tier.name().toLowerCase(), tier.id());
        }
    }
}
