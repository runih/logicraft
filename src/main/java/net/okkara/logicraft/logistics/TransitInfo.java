package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * A snapshot of one in-flight {@link PipeItemTransit}, for the Power Controller's and Withdraw terminals' requests views —
 * {@code id} is what a cancel click actually refers back to, since a transit's position in any
 * list is never stable from one snapshot to the next. {@code progress} runs 0..1 along the trip
 * (smooth, including the stretch between two pipes) and {@code totalHops} is how many pipe hops
 * that trip is long, so a screen can show either a bar or "3/4 hops".
 */
public record TransitInfo(long id, BlockPos source, BlockPos destination, ItemStack item, boolean returning,
                          float progress, int totalHops) {

    public int hopsDone() {
        return Math.min(totalHops, (int) (progress * totalHops));
    }
}
