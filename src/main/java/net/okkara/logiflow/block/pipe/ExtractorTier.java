package net.okkara.logiflow.block.pipe;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * Throughput tiers shared by the Extractor pipes and Extractor modules. Items are sent in small
 * batches rather than one at a time so a fast tier doesn't spawn a carrier entity per item:
 * {@code batchSize} items every {@code intervalTicks} ticks adds up to {@code itemsPerSecond}.
 */
public enum ExtractorTier {

    IRON("iron", 1, 20, 1, 0xCDD0D6),
    GOLD("gold", 16, 5, 4, 0xFAC83C),
    DIAMOND("diamond", 32, 5, 8, 0x50E6EB),
    EMERALD("emerald", 64, 5, 16, 0x2DD769);

    private final String id;
    private final int itemsPerSecond;
    private final int intervalTicks;
    private final int batchSize;
    private final int color;

    ExtractorTier(String id, int itemsPerSecond, int intervalTicks, int batchSize, int color) {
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

    public Component rateTooltip() {
        return Component.translatable("tooltip.logiflow.extractor_rate", itemsPerSecond)
                .withStyle(Style.EMPTY.withColor(color));
    }
}
