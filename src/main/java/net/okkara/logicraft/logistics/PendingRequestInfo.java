package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * A Withdraw pipe's outstanding want that isn't fully covered yet — real stock, in-flight
 * transits, and whatever's already sitting at its own destination all subtracted out already
 * (see {@code WithdrawPipeBlockEntity#deficitFor}) — for the Power Controller's requests view.
 * {@code crafting} is true when some Crafting Pipe/module in the network is currently set up to
 * produce exactly this item, so the view can label the row "crafting" instead of just "waiting."
 */
public record PendingRequestInfo(BlockPos withdrawPipePos, ItemStack wanted, int outstanding, boolean crafting) {
}
