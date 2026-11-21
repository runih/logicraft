package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logiflow.blockentity.NetworkCraftable;
import net.okkara.logiflow.config.LogiFlowConfig;
import net.okkara.logiflow.logistics.LogisticsNetwork;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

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
     * ({@link RequestPipeBlockEntity#deficitFor}), or — if nothing wants it — to a Basic pipe's
     * attached inventory as a catch-all. Returns how many items were sent.
     */
    public static int tryExtract(BlockPos extractorPos, LogisticsNetwork network, int maxItems) {
        return pushUpTo(network.inventoryAt(extractorPos), extractorPos, network, maxItems);
    }

    /**
     * Shared implementation behind {@link #tryExtract}, also used directly by the Withdraw pipe to
     * push the Improved Crafting Grid's dedicated "insert to network" slot — a handler that isn't
     * the block's generically attached inventory, so it can't be reached through {@code
     * network.inventoryAt(sourcePos)} the way an Extractor pipe's source can. If nothing in the
     * network currently has room for the item (no Request pipe deficit and no reachable Basic
     * pipe), nothing is extracted and the item simply stays in {@code source} until a later call
     * finds room.
     */
    public static boolean tryPush(@Nullable IItemHandler source, BlockPos sourcePos, LogisticsNetwork network, int maxItems) {
        return pushUpTo(source, sourcePos, network, maxItems) > 0;
    }

    /**
     * Like {@link #tryPush}, but keeps moving stacks from further slots until {@code maxItems}
     * items in total have been sent, so a high-throughput extractor isn't capped by how many
     * items happen to sit in a single slot. Returns how many items were actually sent.
     */
    public static int pushUpTo(@Nullable IItemHandler source, BlockPos sourcePos, LogisticsNetwork network, int maxItems) {
        if (source == null || maxItems <= 0 || !network.hasPowerAt(sourcePos)) {
            return 0;
        }
        int moved = 0;
        for (int slot = 0; slot < source.getSlots() && moved < maxItems; slot++) {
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
                break;
            }
            moved += moveFromSlot(source, destinationInventory, slot, maxItems - moved, sourcePos, destinationPos, network);
        }
        return moved;
    }

    /**
     * Prefers a Request pipe with an unmet deficit over a Basic pipe's catch-all, same as
     * before — but within each tier, highest {@link PipeBlockEntity#priority()} wins, and a
     * priority tie goes to whichever candidate is closest to {@code fromPos} (see {@link
     * LogisticsNetwork#requestEndpointsNear}/{@link LogisticsNetwork#basicEndpointsNear}).
     */
    @Nullable
    private static BlockPos findDestination(ItemStack template, LogisticsNetwork network, BlockPos fromPos) {
        for (BlockPos requestPos : network.requestEndpointsNear(fromPos)) {
            if (network.blockEntityAt(requestPos) instanceof PipeBlockEntity requestPipe
                    && requestPipe.deficitFor(template, network) > 0) {
                return requestPos;
            }
        }
        List<BlockPos> basics = network.basicEndpointsNear(fromPos);
        for (BlockPos basicPos : basics) {
            if (network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                    && pipe.isBasicDestinationFor(template) && hasRoomFor(template, network, basicPos)) {
                return basicPos;
            }
        }
        for (BlockPos basicPos : basics) {
            if (network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                    && pipe.isBasicCatchAll() && hasRoomFor(template, network, basicPos)) {
                return basicPos;
            }
        }
        return null;
    }

    private static boolean hasRoomFor(ItemStack template, LogisticsNetwork network, BlockPos pipePos) {
        IItemHandler inventory = network.inventoryAt(pipePos);
        return inventory != null && ItemHandlerHelper.insertItemStacked(inventory, template.copyWithCount(1), true).isEmpty();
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
            if (moveFromSlot(from, to, slot, maxItems, fromPos, toPos, network) > 0) {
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
     * actual insert happens only once that transit visibly arrives at {@code toPos}. Returns how
     * many items were sent (0 if nothing was).
     */
    private static int moveFromSlot(IItemHandler from, IItemHandler to, int slot, int maxItems,
                                     BlockPos fromPos, BlockPos toPos, LogisticsNetwork network) {
        ItemStack simulated = from.extractItem(slot, maxItems, true);
        if (simulated.isEmpty()) {
            return 0;
        }
        ItemStack leftover = ItemHandlerHelper.insertItemStacked(to, simulated, true);
        int acceptable = simulated.getCount() - leftover.getCount();
        if (acceptable <= 0) {
            return 0;
        }
        List<BlockPos> path = network.pathBetween(fromPos, toPos);
        if (path.size() < 2) {
            return 0;
        }
        ItemStack extracted = from.extractItem(slot, acceptable, false);
        if (extracted.isEmpty()) {
            return 0;
        }
        network.beginTransit(path, extracted, toPos, false);
        return extracted.getCount();
    }

    /**
     * Used by {@code AutocrafterBlockEntity} right after assembling a result: unlike every other
     * push in this class, there's no source slot to extract from (the stack was just created), so
     * this takes the finished {@code result} directly, finds a destination the same way {@link
     * #tryPush} does, and either commits a visible transit toward it or hands the stack back
     * unchanged (whole, never partial — a destination either has room for all of it or is skipped)
     * for the caller to drop into the world instead.
     */
    public static ItemStack tryDeliverCrafted(BlockPos pipePos, LogisticsNetwork network, ItemStack result) {
        if (result.isEmpty() || !network.hasPowerAt(pipePos) || !network.tryConsumeEnergy(LogiFlowConfig.transferCostRF())) {
            return result;
        }
        BlockPos destinationPos = findDestination(result, network, pipePos);
        if (destinationPos == null) {
            return result;
        }
        IItemHandler destinationInventory = network.inventoryAt(destinationPos);
        if (destinationInventory == null) {
            return result;
        }
        ItemStack leftover = ItemHandlerHelper.insertItemStacked(destinationInventory, result, true);
        if (!leftover.isEmpty()) {
            return result;
        }
        List<BlockPos> path = network.pathBetween(pipePos, destinationPos);
        if (path.size() < 2) {
            return result;
        }
        network.beginTransit(path, result.copy(), destinationPos, false);
        return ItemStack.EMPTY;
    }

    /**
     * Used by {@code CraftingPipeBlockEntity} and the Modular Pipe's Crafting module alike. A
     * Crafting Pipe/module is passive: it must never pull ingredients or craft "just because" —
     * only when something elsewhere in the network currently has a genuine, unmet want for exactly
     * the item {@code target} produces ({@link #totalOutstandingDemand}) that the network's real,
     * already-on-hand stock ({@link #countNetworkStock}) can't already cover. When that's true, it
     * repeats pull-then-craft cycles (same per-cycle mechanics the old always-on version used) until
     * either the shortfall is covered or a cycle makes no progress at all — the network's simply run
     * out of an ingredient, so it gives up until the next time this is called finds the same want
     * still outstanding. A no-op if {@code craftable} is {@code null}, if nothing currently wants
     * what it makes, or if the network already has enough of it on hand.
     *
     * <p>{@code craftable} is already resolved by the caller rather than re-derived from a raw
     * {@code BlockEntity} here, since the caller (the Crafting Pipe/module) is also the thing that
     * knows how to adapt a non-{@link NetworkCraftable} target — a vanilla furnace, via {@code
     * FurnaceNetworkCraftable} — into one.
     *
     * <p>Delivering the result to whoever actually asked for it is deliberately left to the
     * ordinary network pull mechanisms (a Withdraw pipe's own pull toward its pending want, a
     * Request pipe's own filter pull) once the freshly-made stock lands in {@code craftable}'s own
     * supply — this method's only job is making sure there's something there to pull in the first
     * place, never pushing it anywhere itself.
     */
    public static boolean tryCraftOnDemand(BlockPos pipePos, @Nullable NetworkCraftable craftable, LogisticsNetwork network) {
        if (craftable == null) {
            return false;
        }
        ItemStack product = craftable.displayedResult();
        if (product.isEmpty()) {
            return false;
        }
        int demand = totalOutstandingDemand(product, network);
        if (demand <= 0) {
            return false;
        }
        int stock = countNetworkStock(product, network);
        boolean craftedAnything = false;
        int guard = 64;
        while (stock < demand && guard-- > 0) {
            boolean pulled = false;
            for (Map.Entry<Item, Integer> entry : craftable.pendingIngredientNeed().entrySet()) {
                ItemStack ingredientTemplate = new ItemStack(entry.getKey(), entry.getValue());
                pulled |= tryPullMatching(ingredientTemplate, craftable.ingredientInputHandler(), pipePos, network);
            }
            craftable.autoCraftTick();
            int newStock = countNetworkStock(product, network);
            if (newStock > stock) {
                craftedAnything = true;
            }
            boolean progressed = pulled || newStock > stock;
            stock = newStock;
            if (!progressed) {
                break;
            }
        }
        return craftedAnything;
    }

    /**
     * Sum of every request-capable pipe's outstanding {@link PipeBlockEntity#deficitFor} for
     * {@code product} — how much of it is genuinely still wanted somewhere in the network right
     * now, net of whatever's already sitting at each destination or already in flight toward it.
     * Zero means nobody's actually asking for it at the moment, which is what keeps {@link
     * #tryCraftOnDemand} passive the rest of the time.
     */
    private static int totalOutstandingDemand(ItemStack product, LogisticsNetwork network) {
        int total = 0;
        for (BlockPos pos : network.requestEndpoints()) {
            if (network.blockEntityAt(pos) instanceof PipeBlockEntity requestPipe) {
                total += Math.max(0, requestPipe.deficitFor(product, network));
            }
        }
        return total;
    }

    /**
     * Real stock of {@code template} actually sitting in the network's Supply endpoints right now
     * — never counts anything a Crafting pipe could still make but hasn't yet, unlike {@link
     * net.okkara.logiflow.logistics.LogisticsNetwork#aggregatedInventory()}'s own listing.
     */
    private static int countNetworkStock(ItemStack template, LogisticsNetwork network) {
        int total = 0;
        for (BlockPos supplyPos : network.supplyEndpoints()) {
            IItemHandler inventory = network.inventoryAt(supplyPos);
            if (inventory != null) {
                total += countMatching(inventory, template);
            }
        }
        return total;
    }

    /**
     * Non-committing counterpart to {@link #tryDeliverCrafted}: true if the network currently has
     * somewhere {@code result} could go in full right now — a Request endpoint with an outstanding
     * deficit, or a Basic pipe — without actually moving anything or spending power the way the
     * real delivery does. Used by {@code AutocrafterBlockEntity} to decide, before it even consumes
     * ingredients, whether a craft has anywhere to land at all.
     */
    public static boolean canDeliverCrafted(BlockPos pipePos, LogisticsNetwork network, ItemStack result) {
        if (result.isEmpty()) {
            return false;
        }
        BlockPos destinationPos = findDestination(result, network, pipePos);
        if (destinationPos == null) {
            return false;
        }
        IItemHandler destinationInventory = network.inventoryAt(destinationPos);
        return destinationInventory != null && ItemHandlerHelper.insertItemStacked(destinationInventory, result, true).isEmpty();
    }

    private PipeTransferLogic() {
    }
}
