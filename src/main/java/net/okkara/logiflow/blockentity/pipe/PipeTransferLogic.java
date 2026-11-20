package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logiflow.config.LogiFlowConfig;
import net.okkara.logiflow.logistics.LogisticsNetwork;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Shared pull logic used by fixed Request pipes and (later) Request modules alike. The item
 * leaves the supply inventory for real as soon as a pull commits, but lands in the requester's
 * inventory only once a visible {@link net.okkara.logiflow.logistics.PipeItemTransit} has carried
 * it along the actual pipe path — see {@link LogisticsNetwork#beginTransit}.
 */
public final class PipeTransferLogic {

    /**
     * Treats {@code template.getCount()} as a stock target, not a per-cycle pull amount: counts
     * how much of that item is already in {@code requesterInventory} — plus however much is
     * already committed to an in-flight transit still travelling toward this same pipe, so a pull
     * already underway isn't double-counted and re-requested again every cycle before it lands —
     * and only pulls the remaining shortfall. Take some out of the destination and the next cycle
     * sees the new deficit and pulls a replacement, as long as the network still has that item.
     */
    public static boolean tryPullMatching(ItemStack template, IItemHandler requesterInventory, BlockPos requesterPipePos,
                                           LogisticsNetwork network) {
        if (template.isEmpty() || requesterInventory == null) {
            return false;
        }
        int deficit = template.getCount() - countMatching(requesterInventory, template)
                - network.countInFlightTo(requesterPipePos, template);
        if (deficit <= 0 || !network.hasPowerAt(requesterPipePos) || !network.tryConsumeEnergy(LogiFlowConfig.transferCostRF())) {
            return false;
        }
        for (BlockPos supplyPos : network.supplyEndpointsNear(requesterPipePos)) {
            IItemHandler supplyInventory = network.inventoryAt(supplyPos);
            if (supplyInventory != null
                    && tryMoveMatchingStack(supplyInventory, requesterInventory, template, deficit, supplyPos, requesterPipePos, network)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pulls up to {@code amount} of {@code template}'s item from anywhere in the network toward
     * {@code destinationPipePos} — unlike {@link #tryPullMatching}, there's no destination
     * inventory to check acceptance against, since a Withdraw pipe has none; the transit just
     * drops whatever arrives into the world instead (see {@code PipeItemTransit#complete}). May
     * draw from several Supply endpoints to fill one order. Returns how many were actually
     * committed, which can be less than {@code amount} if the network runs out of power or stock
     * partway through — the caller (the C2S withdraw packet handler) decides what to do with that.
     */
    public static int tryWithdraw(ItemStack template, int amount, BlockPos destinationPipePos, LogisticsNetwork network) {
        if (!network.hasPowerAt(destinationPipePos)) {
            return 0;
        }
        int remaining = amount;
        for (BlockPos supplyPos : network.supplyEndpointsNear(destinationPipePos)) {
            if (remaining <= 0) {
                break;
            }
            IItemHandler supplyInventory = network.inventoryAt(supplyPos);
            if (supplyInventory == null) {
                continue;
            }
            for (int slot = 0; slot < supplyInventory.getSlots() && remaining > 0; slot++) {
                ItemStack existing = supplyInventory.getStackInSlot(slot);
                if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, template)) {
                    continue;
                }
                if (!network.tryConsumeEnergy(LogiFlowConfig.transferCostRF())) {
                    return amount - remaining;
                }
                List<BlockPos> path = network.pathBetween(supplyPos, destinationPipePos);
                if (path.size() < 2) {
                    continue;
                }
                int take = Math.min(remaining, existing.getCount());
                ItemStack extracted = supplyInventory.extractItem(slot, take, false);
                if (extracted.isEmpty()) {
                    continue;
                }
                network.beginTransit(path, extracted, destinationPipePos, true);
                remaining -= extracted.getCount();
            }
        }
        return amount - remaining;
    }

    /**
     * Active push counterpart to {@link #tryPullMatching}, used by the Extractor pipe: grabs up to
     * {@code maxItems} of one stack from the inventory attached at {@code extractorPos} and routes
     * it to whichever Request pipe in the network currently has an unmet deficit for that item
     * ({@link RequestPipeBlockEntity#deficitFor}), or — if nothing wants it — to a Default pipe's
     * attached inventory as a catch-all. Returns true if something moved.
     */
    public static boolean tryExtract(BlockPos extractorPos, LogisticsNetwork network, int maxItems) {
        return tryPush(network.inventoryAt(extractorPos), extractorPos, network, maxItems);
    }

    /**
     * Shared implementation behind {@link #tryExtract}, also used directly by the Withdraw pipe to
     * push the Improved Crafting Grid's dedicated "insert to network" slot — a handler that isn't
     * the block's generically attached inventory, so it can't be reached through {@code
     * network.inventoryAt(sourcePos)} the way an Extractor pipe's source can. If nothing in the
     * network currently has room for the item (no Request pipe deficit and no reachable Default
     * pipe), nothing is extracted and the item simply stays in {@code source} until a later call
     * finds room.
     */
    public static boolean tryPush(@Nullable IItemHandler source, BlockPos sourcePos, LogisticsNetwork network, int maxItems) {
        if (source == null || !network.hasPowerAt(sourcePos)) {
            return false;
        }
        for (int slot = 0; slot < source.getSlots(); slot++) {
            ItemStack existing = source.getStackInSlot(slot);
            if (existing.isEmpty()) {
                continue;
            }
            BlockPos destinationPos = findDestination(existing, network, sourcePos);
            if (destinationPos == null) {
                continue;
            }
            IItemHandler destinationInventory = network.inventoryAt(destinationPos);
            if (destinationInventory == null) {
                continue;
            }
            if (!network.tryConsumeEnergy(LogiFlowConfig.transferCostRF())) {
                return false;
            }
            if (moveFromSlot(source, destinationInventory, slot, maxItems, sourcePos, destinationPos, network)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Prefers a Request pipe with an unmet deficit over a Default pipe's catch-all, same as
     * before — but within each tier, highest {@link PipeBlockEntity#priority()} wins, and a
     * priority tie goes to whichever candidate is closest to {@code fromPos} (see {@link
     * LogisticsNetwork#requestEndpointsNear}/{@link LogisticsNetwork#defaultEndpointsNear}).
     */
    @Nullable
    private static BlockPos findDestination(ItemStack template, LogisticsNetwork network, BlockPos fromPos) {
        for (BlockPos requestPos : network.requestEndpointsNear(fromPos)) {
            if (network.blockEntityAt(requestPos) instanceof PipeBlockEntity requestPipe
                    && requestPipe.deficitFor(template, network) > 0) {
                return requestPos;
            }
        }
        for (BlockPos defaultPos : network.defaultEndpointsNear(fromPos)) {
            return defaultPos;
        }
        return null;
    }

    static int countMatching(IItemHandler inventory, ItemStack template) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, template)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static boolean tryMoveMatchingStack(IItemHandler from, IItemHandler to, ItemStack template, int maxItems,
                                                 BlockPos fromPos, BlockPos toPos, LogisticsNetwork network) {
        for (int slot = 0; slot < from.getSlots(); slot++) {
            ItemStack existing = from.getStackInSlot(slot);
            if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, template)) {
                continue;
            }
            if (moveFromSlot(from, to, slot, maxItems, fromPos, toPos, network)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Simulates the full extract+insert first (so a destination with no room is a no-op, nothing
     * drawn from the network), then — once a real route through the pipe network is confirmed —
     * commits the extraction and hands the physical stack off to a {@link
     * net.okkara.logiflow.logistics.PipeItemTransit} instead of inserting it immediately. The
     * actual insert happens only once that transit visibly arrives at {@code toPos}.
     */
    private static boolean moveFromSlot(IItemHandler from, IItemHandler to, int slot, int maxItems,
                                         BlockPos fromPos, BlockPos toPos, LogisticsNetwork network) {
        ItemStack simulated = from.extractItem(slot, maxItems, true);
        if (simulated.isEmpty()) {
            return false;
        }
        ItemStack leftover = ItemHandlerHelper.insertItemStacked(to, simulated, true);
        int acceptable = simulated.getCount() - leftover.getCount();
        if (acceptable <= 0) {
            return false;
        }
        List<BlockPos> path = network.pathBetween(fromPos, toPos);
        if (path.size() < 2) {
            return false;
        }
        ItemStack extracted = from.extractItem(slot, acceptable, false);
        if (extracted.isEmpty()) {
            return false;
        }
        network.beginTransit(path, extracted, toPos, false);
        return true;
    }

    private PipeTransferLogic() {
    }
}
