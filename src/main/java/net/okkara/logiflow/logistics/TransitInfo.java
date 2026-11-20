package net.okkara.logiflow.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * A snapshot of one in-flight {@link PipeItemTransit}, for the Power Controller's requests view —
 * {@code id} is what a cancel click actually refers back to, since a transit's position in any
 * list is never stable from one snapshot to the next.
 */
public record TransitInfo(long id, BlockPos source, BlockPos destination, ItemStack item, boolean returning) {
}
