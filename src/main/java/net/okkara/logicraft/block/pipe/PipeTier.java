package net.okkara.logicraft.block.pipe;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * Material tiers shared by every functional pipe type except the Basic pipe. Items are sent in
 * small batches rather than one at a time so a fast tier doesn't spawn a carrier entity per item:
 * {@code batchSize} items every {@code intervalTicks} ticks adds up to {@code itemsPerSecond}.
 * Power Upgrades reuse the tiers too, for the RF they add to a Power Converter or Power module and the RF a Routing pipe passes.
 */
public enum PipeTier {

    IRON("iron", 1, 20, 1, 0xCDD0D6),
    GOLD("gold", 16, 5, 4, 0xFAC83C),
    DIAMOND("diamond", 32, 5, 8, 0x50E6EB),
    EMERALD("emerald", 64, 5, 16, 0x2DD769);

    private final String id;
    private final int itemsPerSecond;
    private final int intervalTicks;
    private final int batchSize;
    private final int color;

    PipeTier(String id, int itemsPerSecond, int intervalTicks, int batchSize, int color) {
        this.id = id;
        this.itemsPerSecond = itemsPerSecond;
        this.intervalTicks = intervalTicks;
        this.batchSize = batchSize;
        this.color = color;
    }

    /** Prefix for registry ids, e.g. {@code iron} in {@code iron_extractor_pipe}. */
    public String id() {
        return id;
    }

    public int itemsPerSecond() {
        return itemsPerSecond;
    }

    public int intervalTicks() {
        return intervalTicks;
    }

    public int batchSize() {
        return batchSize;
    }

    /** RF per tick a Power Upgrade of this tier adds to a Power Converter or Power module (four Emerald ones reach 16k). */
    public int upgradeRateBonus() {
        return switch (this) {
            case IRON -> 750;
            case GOLD -> 1500;
            case DIAMOND -> 2500;
            case EMERALD -> 3875;
        };
    }

    /** RF per tick a Routing pipe with a Power Upgrade of this tier can pass on. */
    public int routingRfPerTick() {
        return switch (this) {
            case IRON -> 2000;
            case GOLD -> 4000;
            case DIAMOND -> 8000;
            case EMERALD -> 16000;
        };
    }

    /** Power Upgrade effect on a router: RF per transfer and Connection pipe reach both scale by this (1, 2, 4, 8). */
    public int upgradeScale() {
        return 1 << ordinal();
    }

    public static final double BASE_TRANSIT_SPEED = 0.05;

    /** Blocks per tick items travel after a router with a Power Upgrade of this tier (1, 3, 6 and 12 blocks/s). */
    public double transitSpeedPerTick() {
        return switch (this) {
            case IRON -> BASE_TRANSIT_SPEED;
            case GOLD -> 0.15;
            case DIAMOND -> 0.3;
            case EMERALD -> 0.6;
        };
    }

    public Component routingTooltip() {
        return Component.translatable("tooltip.logicraft.routing_upgrade_rate", routingRfPerTick())
                .withStyle(Style.EMPTY.withColor(color));
    }

    public Component transitSpeedTooltip() {
        return Component.translatable("tooltip.logicraft.routing_upgrade_speed", Math.round(transitSpeedPerTick() * 20), upgradeScale(), upgradeScale())
                .withStyle(Style.EMPTY.withColor(color));
    }

    public Component upgradeTooltip() {
        return Component.translatable("tooltip.logicraft.power_upgrade_rate", upgradeRateBonus())
                .withStyle(Style.EMPTY.withColor(color));
    }

    public Component rateTooltip() {
        return Component.translatable("tooltip.logicraft.extractor_rate", itemsPerSecond)
                .withStyle(Style.EMPTY.withColor(color));
    }
}
