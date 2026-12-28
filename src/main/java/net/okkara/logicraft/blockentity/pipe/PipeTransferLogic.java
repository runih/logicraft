package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.config.LogiCraftConfig;
import net.okkara.logicraft.item.ChemicalCapsuleItem;
import net.okkara.logicraft.item.EnergyCellItem;
import net.okkara.logicraft.item.ChemicalContent;
import net.okkara.logicraft.item.FluidCapsuleItem;
import net.okkara.logicraft.logistics.CraftTrace;
import net.okkara.logicraft.logistics.LogisticsNetwork;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Shared pull logic used by fixed Supply pipes and (later) Supply modules alike. The item
 * leaves the supply inventory for real as soon as a pull commits, but lands in the requester's
 * inventory only once a visible {@link net.okkara.logicraft.logistics.PipeItemTransit} has carried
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
        return tryPullMatching(template, requesterInventory, requesterPipePos, network, true);
    }

    /**
     * @param partial false makes the pull all-or-nothing: nothing is fetched until the network's
     *                provider endpoints together hold the whole shortfall, which is then fetched at once.
     */
    public static boolean tryPullMatching(ItemStack template, IItemHandler requesterInventory, BlockPos requesterPipePos,
                                           LogisticsNetwork network, boolean partial) {
        return tryPullMatching(template, requesterInventory, requesterPipePos, network, partial, false);
    }

    /**
     * @param perSlot true treats {@code template.getCount()} as the amount every slot of the
     *                inventory should hold instead of a total, so each cell that can take the item
     *                is topped up to that count (see {@link PerSlotLimitHandler}).
     */
    public static boolean tryPullMatching(ItemStack template, IItemHandler requesterInventory, BlockPos requesterPipePos,
                                           LogisticsNetwork network, boolean partial, boolean perSlot) {
        if (template.isEmpty() || requesterInventory == null) {
            return false;
        }
        int deficit;
        if (perSlot) {
            deficit = perSlotDeficit(template, requesterInventory, requesterPipePos, network, partial);
            requesterInventory = new PerSlotLimitHandler(requesterInventory, List.of(template));
        } else {
            deficit = stockDeficit(template, requesterInventory, false) - network.countInFlightTo(requesterPipePos, template);
        }
        if (deficit <= 0 || !perSlot && !partial && availableInNetwork(template, requesterPipePos, network) < deficit) {
            return false;
        }
        return pullDeficit(template, deficit, requesterInventory, requesterPipePos, network) > 0;
    }

    /**
     * Pulls exactly {@code amount} (as far as the network and the inventory's room allow) with no
     * reference to what the inventory already holds — for an order that tracks what it has
     * received itself, like the Request pipe's standing want, so using up delivered items
     * doesn't make them be ordered again.
     */
    public static boolean tryPullAmount(ItemStack template, int amount, IItemHandler requesterInventory,
                                        BlockPos requesterPipePos, LogisticsNetwork network) {
        if (template.isEmpty() || amount <= 0 || requesterInventory == null) {
            return false;
        }
        return pullAmount(template, amount, requesterInventory, requesterPipePos, network) > 0;
    }

    /** Same as {@link #tryPullAmount}, but says how many items were actually committed to transit. */
    private static int pullAmount(ItemStack template, int amount, IItemHandler requesterInventory,
                                  BlockPos requesterPipePos, LogisticsNetwork network) {
        if (template.isEmpty() || amount <= 0 || requesterInventory == null) {
            return 0;
        }
        return pullDeficit(template, amount, requesterInventory, requesterPipePos, network);
    }

    private static int pullDeficit(ItemStack template, int deficit, IItemHandler requesterInventory,
                                   BlockPos requesterPipePos, LogisticsNetwork network) {
        if (!network.hasPowerAt(requesterPipePos) || !network.tryConsumeEnergy(network.transferCostAt(requesterPipePos))) {
            return 0;
        }
        // Takes the whole shortfall in one go, drawing on further slots and provider pipes when a
        // single stack doesn't cover it, so a multi-item need isn't trickled in a stack at a time.
        int remaining = deficit;
        for (BlockPos providerPos : network.providerEndpointsNear(requesterPipePos)) {
            IItemHandler providerInventory = network.inventoryAt(providerPos);
            if (providerInventory != null) {
                remaining -= moveMatching(providerInventory, requesterInventory, template, remaining, providerPos, requesterPipePos, network);
                if (remaining <= 0) {
                    break;
                }
            }
        }
        return deficit - remaining;
    }

    /**
     * What a per-slot request fetches this cycle. Arrivals already in flight count against the
     * slots they will fill first. With {@code partial} off, only whole slots are fetched: a slot
     * is topped up once the network holds everything it lacks, so each slot is all-or-nothing
     * rather than the whole inventory.
     */
    private static int perSlotDeficit(ItemStack template, IItemHandler inventory, BlockPos requesterPipePos,
                                      LogisticsNetwork network, boolean partial) {
        int inFlight = network.countInFlightTo(requesterPipePos, template);
        int available = partial ? Integer.MAX_VALUE : availableInNetwork(template, requesterPipePos, network);
        int deficit = 0;
        for (int room : PerSlotLimitHandler.slotRooms(inventory, template)) {
            int covered = Math.min(room, inFlight);
            inFlight -= covered;
            room -= covered;
            if (room <= 0) {
                continue;
            }
            if (!partial) {
                if (room > available) {
                    break;
                }
                available -= room;
            }
            deficit += room;
        }
        return deficit;
    }

    private static int availableInNetwork(ItemStack template, BlockPos requesterPipePos, LogisticsNetwork network) {
        int available = 0;
        for (BlockPos providerPos : network.providerEndpointsNear(requesterPipePos)) {
            IItemHandler providerInventory = network.inventoryAt(providerPos);
            if (providerInventory != null) {
                available += countMatching(providerInventory, template);
            }
        }
        return available;
    }

    /**
     * Pulls up to {@code amount} of {@code template}'s item from anywhere in the network toward
     * {@code destinationPipePos} — unlike {@link #tryPullMatching}, there's no destination
     * inventory to check acceptance against, since a Request pipe has none; the transit just
     * drops whatever arrives into the world instead (see {@code PipeItemTransit#complete}). May
     * draw from several Provider endpoints to fill one order. Returns how many were actually
     * committed, which can be less than {@code amount} if the network runs out of power or stock
     * partway through — the caller (the C2S request packet handler) decides what to do with that.
     */
    public static int tryRequest(ItemStack template, int amount, BlockPos destinationPipePos, LogisticsNetwork network) {
        if (!network.hasPowerAt(destinationPipePos)) {
            return 0;
        }
        int remaining = amount;
        for (BlockPos providerPos : network.providerEndpointsNear(destinationPipePos)) {
            if (remaining <= 0) {
                break;
            }
            IItemHandler providerInventory = network.inventoryAt(providerPos);
            if (providerInventory == null) {
                continue;
            }
            for (int slot = 0; slot < providerInventory.getSlots() && remaining > 0; slot++) {
                ItemStack existing = providerInventory.getStackInSlot(slot);
                if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, template)) {
                    continue;
                }
                if (!network.tryConsumeEnergy(network.transferCostAt(providerPos))) {
                    return amount - remaining;
                }
                List<BlockPos> path = network.pathBetween(providerPos, destinationPipePos);
                if (path.size() < 2) {
                    continue;
                }
                int take = Math.min(remaining, existing.getCount());
                ItemStack extracted = providerInventory.extractItem(slot, take, false);
                if (extracted.isEmpty()) {
                    continue;
                }
                // Only a Request pipe, which has no inventory, drops what arrives; any other pipe takes it into its inventory or sends it back.
                network.beginTransit(path, extracted, destinationPipePos, network.blockEntityAt(destinationPipePos) instanceof RequestPipeBlockEntity);
                remaining -= extracted.getCount();
            }
        }
        return amount - remaining;
    }

    /**
     * Active push counterpart to {@link #tryPullMatching}, used by the Extractor pipe: grabs up to
     * {@code maxItems} of one stack from the inventory attached at {@code extractorPos} and routes
     * it to whichever Supply pipe in the network currently has an unmet deficit for that item
     * ({@link SupplyPipeBlockEntity#deficitFor}), or — if nothing wants it — to a Basic pipe's
     * attached inventory as a catch-all. Returns how many items were sent.
     */
    public static int tryExtract(BlockPos extractorPos, LogisticsNetwork network, int maxItems, Predicate<ItemStack> allowed) {
        return pushUpTo(network.inventoryAt(extractorPos), extractorPos, network, maxItems, allowed);
    }

    /**
     * Shared implementation behind {@link #tryExtract}, also used directly by the Request pipe to
     * push the Improved Crafting Grid's dedicated "insert to network" slot — a handler that isn't
     * the block's generically attached inventory, so it can't be reached through {@code
     * network.inventoryAt(sourcePos)} the way an Extractor pipe's source can. If nothing in the
     * network currently has room for the item (no Supply pipe deficit and no reachable Basic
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
        return pushUpTo(source, sourcePos, network, maxItems, stack -> true);
    }

    /** Same, but only stacks {@code allowed} accepts are moved. */
    public static int pushUpTo(@Nullable IItemHandler source, BlockPos sourcePos, LogisticsNetwork network, int maxItems,
                               Predicate<ItemStack> allowed) {
        if (source == null || maxItems <= 0 || !network.hasPowerAt(sourcePos)) {
            return 0;
        }
        int moved = 0;
        for (int slot = 0; slot < source.getSlots() && moved < maxItems; slot++) {
            ItemStack existing = source.getStackInSlot(slot);
            if (existing.isEmpty() || !allowed.test(existing)) {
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
            if (!network.tryConsumeEnergy(network.transferCostAt(sourcePos))) {
                break;
            }
            moved += moveFromSlot(source, destinationInventory, slot, maxItems - moved, sourcePos, destinationPos, network);
        }
        return moved;
    }

    /**
     * Seals up to one bucket from {@code tank} into a new Fluid Capsule and sends it to the nearest
     * Fluid Outlet that has room for all of it; the outlet uses the capsule up on delivery. Nothing is
     * touched unless a destination and a route exist and the network can pay for the trip. Returns
     * whether a capsule was sent.
     */
    public static boolean tryExtractFluid(BlockPos extractorPos, IFluidHandler tank, LogisticsNetwork network,
                                          Predicate<FluidStack> allowed) {
        if (!network.hasPowerAt(extractorPos)) {
            return false;
        }
        FluidStack offered = firstAllowed(tank, allowed);
        if (offered.isEmpty()) {
            return false;
        }
        for (BlockPos outletPos : network.basicEndpointsNear(extractorPos)) {
            if (!(network.blockEntityAt(outletPos) instanceof PipeBlockEntity outlet) || !outlet.handlesFluidCapsules()) {
                continue;
            }
            if (!capsuleHasRoom(FluidCapsuleItem.filled(offered), network, outletPos, outlet)) {
                continue;
            }
            List<BlockPos> path = network.pathBetween(extractorPos, outletPos);
            if (path.size() < 2 || !network.tryConsumeEnergy(LogiCraftConfig.transferCostRF())) {
                continue;
            }
            FluidStack drained = tank.drain(offered, IFluidHandler.FluidAction.EXECUTE);
            if (drained.getAmount() < offered.getAmount()) {
                // The tank changed between the simulation and the real drain: don't send a partial capsule.
                tank.fill(drained, IFluidHandler.FluidAction.EXECUTE);
                return false;
            }
            network.beginTransit(path, FluidCapsuleItem.filled(drained), outletPos, false);
            return true;
        }
        return false;
    }

    /**
     * Drains {@code drain} RF from {@code source} into a new Energy Cell (minus the sealing loss) and sends it to
     * the nearest Energy Discharger that has room for all of it. Nothing is touched unless a destination and a
     * route exist and the network can pay for the trip. Returns whether a cell was sent.
     */
    public static boolean tryChargeCell(BlockPos chargerPos, IEnergyStorage source, int drain, int keepPercent, LogisticsNetwork network) {
        if (!network.hasPowerAt(chargerPos) || source.extractEnergy(drain, true) < drain || !keepsLevel(source, drain, keepPercent)) {
            return false;
        }
        ItemStack cell = EnergyCellItem.charged(EnergyCellItem.storedFrom(drain));
        for (BlockPos dischargerPos : network.basicEndpointsNear(chargerPos)) {
            if (!(network.blockEntityAt(dischargerPos) instanceof PipeBlockEntity discharger) || !discharger.handlesFluidCapsules()
                    || !capsuleHasRoom(cell, network, dischargerPos, discharger)) {
                continue;
            }
            List<BlockPos> path = network.pathBetween(chargerPos, dischargerPos);
            if (path.size() < 2 || !network.tryConsumeEnergy(LogiCraftConfig.transferCostRF())) {
                continue;
            }
            int drained = source.extractEnergy(drain, false);
            if (drained < drain) {
                // The source changed between the simulation and the real drain: don't send a partial cell.
                source.receiveEnergy(drained, false);
                return false;
            }
            network.beginTransit(path, cell, dischargerPos, false);
            return true;
        }
        return false;
    }

    /** Whether draining {@code drain} RF still leaves the source at or above {@code keepPercent} of its capacity. */
    static boolean keepsLevel(IEnergyStorage source, int drain, int keepPercent) {
        return keepPercent <= 0 || (source.getEnergyStored() - (long) drain) * 100 >= (long) keepPercent * source.getMaxEnergyStored();
    }

    /** Chemical twin of {@link #tryExtractFluid}. */
    public static boolean tryExtractChemical(BlockPos extractorPos, ChemicalPort source, LogisticsNetwork network,
                                             Predicate<ResourceLocation> allowed) {
        if (!network.hasPowerAt(extractorPos)) {
            return false;
        }
        ChemicalContent offered = firstAllowedChemical(source, allowed);
        if (offered == null) {
            return false;
        }
        for (BlockPos outletPos : network.basicEndpointsNear(extractorPos)) {
            if (!(network.blockEntityAt(outletPos) instanceof PipeBlockEntity outlet) || !outlet.handlesFluidCapsules()
                    || !capsuleHasRoom(ChemicalCapsuleItem.filled(offered), network, outletPos, outlet)) {
                continue;
            }
            List<BlockPos> path = network.pathBetween(extractorPos, outletPos);
            if (path.size() < 2 || !network.tryConsumeEnergy(LogiCraftConfig.transferCostRF())) {
                continue;
            }
            return sendChemical(source, offered, path, outletPos, network);
        }
        return false;
    }

    /** Chemical twin of {@link #tryPullFluid}: an outlet asks for the chemical already in its own tank, or any while empty. */
    public static boolean tryPullChemical(BlockPos outletPos, ChemicalPort own, LogisticsNetwork network,
                                          Predicate<ResourceLocation> allowed) {
        if (!network.hasPowerAt(outletPos) || !(network.blockEntityAt(outletPos) instanceof PipeBlockEntity outletPipe)) {
            return false;
        }
        List<ChemicalContent> held = own.contents();
        for (BlockPos providerPos : network.fluidProviderEndpointsNear(outletPos)) {
            if (!(network.blockEntityAt(providerPos) instanceof PipeBlockEntity provider)) {
                continue;
            }
            // The side touching the pipe may be input-only (Mekanism side config), so every side is tried.
            ChemicalPort source = null;
            ChemicalContent offered = null;
            for (ChemicalPort candidate : provider.chemicalPortsOnAllFaces()) {
                offered = firstAllowedChemical(candidate, id -> allowed.test(id)
                        && (held.isEmpty() || held.get(0).id().equals(id)));
                if (offered != null) {
                    source = candidate;
                    break;
                }
            }
            if (source == null || offered.amount() < FluidCapsuleItem.CAPACITY
                    || !capsuleHasRoom(ChemicalCapsuleItem.filled(offered), network, outletPos, outletPipe)) {
                continue;
            }
            List<BlockPos> path = network.pathBetween(providerPos, outletPos);
            if (path.size() < 2 || !network.tryConsumeEnergy(LogiCraftConfig.transferCostRF())) {
                continue;
            }
            return sendChemical(source, offered, path, outletPos, network);
        }
        return false;
    }

    private static boolean sendChemical(ChemicalPort source, ChemicalContent offered, List<BlockPos> path, BlockPos outletPos,
                                        LogisticsNetwork network) {
        ChemicalContent drained = source.extract(offered, false);
        if (drained.amount() < offered.amount()) {
            // The source changed between the simulation and the real extraction: don't send a partial capsule.
            source.insert(drained, false);
            return false;
        }
        network.beginTransit(path, ChemicalCapsuleItem.filled(drained), outletPos, false);
        return true;
    }

    /** A full capsule's worth of the first chemical in {@code port} that {@code allowed} accepts, or null. */
    @Nullable
    private static ChemicalContent firstAllowedChemical(ChemicalPort port, Predicate<ResourceLocation> allowed) {
        for (ChemicalContent inTank : port.contents()) {
            if (!allowed.test(inTank.id())) {
                continue;
            }
            ChemicalContent offered = port.extract(inTank.withAmount(FluidCapsuleItem.CAPACITY), true);
            if (offered.amount() > 0) {
                return offered;
            }
        }
        return null;
    }

    /**
     * Whether {@code pipe}'s tank can take this capsule on top of every capsule of the same fluid already on
     * its way there. Without counting those, an extractor firing every few ticks would send more capsules than
     * the tank can hold and the surplus would have to turn back.
     */
    private static boolean capsuleHasRoom(ItemStack capsule, LogisticsNetwork network, BlockPos pipePos, PipeBlockEntity pipe) {
        if (EnergyCellItem.isCell(capsule)) {
            IItemHandler cellChest = pipe.cellChest();
            if (cellChest != null) {
                int free = 0;
                long held = 0;
                for (int slot = 0; slot < cellChest.getSlots(); slot++) {
                    if (cellChest.insertItem(slot, capsule, true).isEmpty()) {
                        free++;
                    }
                    held += (long) EnergyCellItem.energy(cellChest.getStackInSlot(slot)) * cellChest.getStackInSlot(slot).getCount();
                }
                int inFlight = network.countInFlightTo(pipePos, capsule);
                int target = pipe.cellTargetRf();
                return free > inFlight && (target <= 0 || held + (long) EnergyCellItem.energy(capsule) * inFlight < target);
            }
            IEnergyStorage storage = pipe.currentEnergyStorage();
            long needed = (long) EnergyCellItem.energy(capsule) * (network.countInFlightTo(pipePos, capsule) + 1L);
            return storage != null && needed <= Integer.MAX_VALUE && storage.receiveEnergy((int) needed, true) >= needed;
        }
        IItemHandler chest = pipe.capsuleChest();
        if (chest != null) {
            int free = 0;
            for (int slot = 0; slot < chest.getSlots(); slot++) {
                if (chest.insertItem(slot, capsule, true).isEmpty()) {
                    free++;
                }
            }
            return free > network.countInFlightTo(pipePos, capsule);
        }
        ChemicalContent chemical = ChemicalCapsuleItem.chemical(capsule);
        if (chemical != null) {
            ChemicalPort port = pipe.currentChemicalPort();
            if (port == null || !pipe.acceptsChemical(chemical.id())) {
                return false;
            }
            long needed = FluidCapsuleItem.CAPACITY * (network.countInFlightTo(pipePos, capsule) + 1L);
            return port.insert(chemical.withAmount(needed), true) >= needed;
        }
        FluidStack fluid = FluidCapsuleItem.contents(capsule);
        IFluidHandler tank = pipe.currentFluidHandler();
        if (fluid.isEmpty() || tank == null || !pipe.acceptsFluid(fluid)) {
            return false;
        }
        int needed = FluidCapsuleItem.CAPACITY * (network.countInFlightTo(pipePos, capsule) + 1);
        return tank.fill(fluid.copyWithAmount(needed), IFluidHandler.FluidAction.SIMULATE) >= needed;
    }

    /** Where a capsule that couldn't be delivered can go instead, other than {@code excluded}. */
    @Nullable
    public static BlockPos findCapsuleDestination(ItemStack capsule, LogisticsNetwork network, BlockPos fromPos, @Nullable BlockPos excluded) {
        return findDestination(capsule, network, fromPos, excluded);
    }

    /** A full capsule's worth of the first fluid in {@code tank} that {@code allowed} accepts, or empty. */
    private static FluidStack firstAllowed(IFluidHandler tank, Predicate<FluidStack> allowed) {
        for (int i = 0; i < tank.getTanks(); i++) {
            FluidStack inTank = tank.getFluidInTank(i);
            if (inTank.isEmpty() || !allowed.test(inTank)) {
                continue;
            }
            FluidStack offered = tank.drain(inTank.copyWithAmount(FluidCapsuleItem.CAPACITY), IFluidHandler.FluidAction.SIMULATE);
            if (!offered.isEmpty()) {
                return offered;
            }
        }
        return FluidStack.EMPTY;
    }

    /**
     * An outlet's pull: seals a bucket from a Fluid Provider tank into a capsule bound for {@code outletPos}. It
     * asks for the fluid already in its own tank, or any fluid while that tank is empty, and only when a whole
     * capsule fits.
     */
    public static boolean tryPullFluid(BlockPos outletPos, IFluidHandler tank, LogisticsNetwork network,
                                       Predicate<FluidStack> allowed) {
        if (!network.hasPowerAt(outletPos) || !(network.blockEntityAt(outletPos) instanceof PipeBlockEntity outletPipe)) {
            return false;
        }
        FluidStack held = tank.getFluidInTank(0);
        for (BlockPos providerPos : network.fluidProviderEndpointsNear(outletPos)) {
            if (!(network.blockEntityAt(providerPos) instanceof PipeBlockEntity provider)) {
                continue;
            }
            IFluidHandler source = null;
            FluidStack offered = FluidStack.EMPTY;
            for (IFluidHandler candidate : provider.fluidHandlersOnAllFaces()) {
                offered = firstAllowed(candidate, fluid -> allowed.test(fluid)
                        && (held.isEmpty() || FluidStack.isSameFluidSameComponents(held, fluid)));
                if (!offered.isEmpty()) {
                    source = candidate;
                    break;
                }
            }
            if (source == null || offered.getAmount() < FluidCapsuleItem.CAPACITY
                    || !capsuleHasRoom(FluidCapsuleItem.filled(offered), network, outletPos, outletPipe)) {
                continue;
            }
            List<BlockPos> path = network.pathBetween(providerPos, outletPos);
            if (path.size() < 2 || !network.tryConsumeEnergy(LogiCraftConfig.transferCostRF())) {
                continue;
            }
            FluidStack drained = source.drain(offered, IFluidHandler.FluidAction.EXECUTE);
            if (drained.getAmount() < offered.getAmount()) {
                source.fill(drained, IFluidHandler.FluidAction.EXECUTE);
                return false;
            }
            network.beginTransit(path, FluidCapsuleItem.filled(drained), outletPos, false);
            return true;
        }
        return false;
    }

    /** The nearest Terminus-style overflow pipe that lists {@code stack}, has room for it and can be reached from {@code fromPos}. */
    @Nullable
    public static BlockPos findOverflowDestination(ItemStack stack, LogisticsNetwork network, BlockPos fromPos, BlockPos excluded) {
        for (BlockPos basicPos : network.basicEndpointsNear(fromPos)) {
            if (!basicPos.equals(excluded) && network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                    && pipe.isOverflowDestinationFor(stack) && hasRoomFor(stack, network, basicPos)
                    && network.pathBetween(fromPos, basicPos).size() >= 2) {
                return basicPos;
            }
        }
        return null;
    }

    /**
     * Prefers a Supply pipe with an unmet deficit, then a Basic destination that names the item
     * (or, if that one is full, a Terminus pipe that takes its overflow), then a pipe receiving the
     * item's mod (Supply Mod), then a Basic pipe's catch-all — and within
     * each tier, highest {@link PipeBlockEntity#priority()} wins, and a
     * priority tie goes to whichever candidate is closest to {@code fromPos} (see {@link
     * LogisticsNetwork#supplyEndpointsNear}/{@link LogisticsNetwork#basicEndpointsNear}).
     */
    @Nullable
    private static BlockPos findDestination(ItemStack template, LogisticsNetwork network, BlockPos fromPos) {
        return findDestination(template, network, fromPos, null);
    }

    @Nullable
    private static BlockPos findDestination(ItemStack template, LogisticsNetwork network, BlockPos fromPos,
                                            @Nullable BlockPos excluded) {
        boolean capsule = FluidCapsuleItem.isCapsule(template);
        if (capsule) {
            // Fluid Capsules only ever go to a fluid pipe that can empty them, never to a Supply or Basic destination.
            for (BlockPos pos : network.basicEndpointsNear(fromPos)) {
                if (!pos.equals(excluded) && network.blockEntityAt(pos) instanceof PipeBlockEntity pipe
                        && pipe.handlesFluidCapsules() && capsuleHasRoom(template, network, pos, pipe)) {
                    return pos;
                }
            }
            return null;
        }
        for (BlockPos requestPos : network.supplyEndpointsNear(fromPos)) {
            if (!requestPos.equals(excluded) && network.blockEntityAt(requestPos) instanceof PipeBlockEntity supplyPipe
                    && supplyPipe.totalPushDeficitFor(template, network) > 0) {
                return requestPos;
            }
        }
        List<BlockPos> basics = network.basicEndpointsNear(fromPos);
        boolean specificDestinationFull = false;
        for (BlockPos basicPos : basics) {
            if (!basicPos.equals(excluded) && network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                    && pipe.isBasicDestinationFor(template)) {
                if (hasRoomFor(template, network, basicPos)) {
                    return basicPos;
                }
                specificDestinationFull = true;
            }
        }
        if (specificDestinationFull) {
            // The item has a specific home that is full: a Terminus pipe takes the overflow instead
            // of a catch-all. If a Terminus lists it but is full too, the item waits rather than
            // falling through to the catch-all.
            boolean terminusExists = false;
            for (BlockPos basicPos : basics) {
                if (!basicPos.equals(excluded) && network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                        && pipe.isOverflowDestinationFor(template)) {
                    if (hasRoomFor(template, network, basicPos)) {
                        return basicPos;
                    }
                    terminusExists = true;
                }
            }
            if (terminusExists) {
                return null;
            }
        }
        for (BlockPos basicPos : basics) {
            if (!basicPos.equals(excluded) && network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                    && pipe.isModDestinationFor(template) && hasRoomFor(template, network, basicPos)) {
                return basicPos;
            }
        }
        for (BlockPos basicPos : basics) {
            if (!basicPos.equals(excluded) && network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                    && pipe.isBasicCatchAll() && hasRoomFor(template, network, basicPos)) {
                return basicPos;
            }
        }
        return null;
    }

    /**
     * Active Supply Mod: pulls up to {@code maxItems} of whatever Provider endpoints hold that
     * {@code wanted} accepts into {@code target}, as stacks in transit. Items a Basic pipe with room
     * names for itself are left alone, since that pipe outranks a mod match. Returns how many were sent.
     */
    public static int pullWanted(Predicate<ItemStack> wanted, @Nullable IItemHandler target, BlockPos pipePos,
                                 LogisticsNetwork network, int maxItems) {
        if (target == null || maxItems <= 0 || !network.hasPowerAt(pipePos)) {
            return 0;
        }
        int moved = 0;
        for (BlockPos providerPos : network.providerEndpointsNear(pipePos)) {
            IItemHandler supply = providerPos.equals(pipePos) ? null : network.inventoryAt(providerPos);
            if (supply == null) {
                continue;
            }
            for (int slot = 0; slot < supply.getSlots() && moved < maxItems; slot++) {
                ItemStack existing = supply.getStackInSlot(slot);
                if (existing.isEmpty() || !wanted.test(existing) || claimedByBasic(existing, pipePos, network)) {
                    continue;
                }
                ItemStack probe = supply.extractItem(slot, maxItems - moved, true);
                int fits = probe.getCount() - ItemHandlerHelper.insertItemStacked(target, probe, true).getCount();
                int take = fits - network.countInFlightTo(pipePos, existing);
                if (take <= 0) {
                    continue;
                }
                if (!network.tryConsumeEnergy(network.transferCostAt(providerPos))) {
                    return moved;
                }
                moved += moveFromSlot(supply, target, slot, take, providerPos, pipePos, network);
            }
        }
        return moved;
    }

    private static boolean claimedByBasic(ItemStack stack, BlockPos requesterPos, LogisticsNetwork network) {
        for (BlockPos basicPos : network.basicEndpointsNear(requesterPos)) {
            if (!basicPos.equals(requesterPos) && network.blockEntityAt(basicPos) instanceof PipeBlockEntity pipe
                    && pipe.isBasicDestinationFor(stack) && hasRoomFor(stack, network, basicPos)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRoomFor(ItemStack template, LogisticsNetwork network, BlockPos pipePos) {
        IItemHandler inventory = network.inventoryAt(pipePos);
        return inventory != null && ItemHandlerHelper.insertItemStacked(inventory, template.copyWithCount(1), true).isEmpty();
    }

    /** How many more of {@code target}'s item the inventory wants: the target minus what it holds, or with {@code perSlot} the sum of what each slot lacks. */
    static int stockDeficit(ItemStack target, IItemHandler inventory, boolean perSlot) {
        if (!perSlot) {
            return target.getCount() - countMatching(inventory, target);
        }
        int room = 0;
        for (int slotRoom : PerSlotLimitHandler.slotRooms(inventory, target)) {
            room += slotRoom;
        }
        return room;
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

    private static int moveMatching(IItemHandler from, IItemHandler to, ItemStack template, int maxItems,
                                     BlockPos fromPos, BlockPos toPos, LogisticsNetwork network) {
        int moved = 0;
        for (int slot = 0; slot < from.getSlots() && moved < maxItems; slot++) {
            ItemStack existing = from.getStackInSlot(slot);
            if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, template)) {
                continue;
            }
            moved += moveFromSlot(from, to, slot, maxItems - moved, fromPos, toPos, network);
        }
        return moved;
    }

    /**
     * Simulates the full extract+insert first (so a destination with no room is a no-op, nothing
     * drawn from the network), then — once a real route through the pipe network is confirmed —
     * commits the extraction and hands the physical stack off to a {@link
     * net.okkara.logicraft.logistics.PipeItemTransit} instead of inserting it immediately. The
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
     * Takes a stack that an outside block (a Digital Miner's auto-eject, a hopper, ...) is pushing
     * into the pipe at {@code pipePos} and routes it into the network the way an Extractor's items
     * are. {@code excludeSelf} keeps the pipe from handing the item straight back to the block it
     * came from. Returns what could not be taken, so the sender simply keeps the rest.
     */
    public static ItemStack acceptFromOutside(BlockPos pipePos, boolean excludeSelf, LogisticsNetwork network,
                                              ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || !network.hasPowerAt(pipePos)) {
            return stack;
        }
        BlockPos destinationPos = findDestination(stack, network, pipePos, excludeSelf ? pipePos : null);
        if (destinationPos == null) {
            return stack;
        }
        IItemHandler destinationInventory = network.inventoryAt(destinationPos);
        if (destinationInventory == null) {
            return stack;
        }
        ItemStack leftover = ItemHandlerHelper.insertItemStacked(destinationInventory, stack, true);
        int acceptable = stack.getCount() - leftover.getCount();
        if (acceptable <= 0) {
            return stack;
        }
        boolean local = destinationPos.equals(pipePos);
        List<BlockPos> path = local ? List.of() : network.pathBetween(pipePos, destinationPos);
        if (!local && path.size() < 2) {
            return stack;
        }
        if (simulate) {
            return stack.copyWithCount(stack.getCount() - acceptable);
        }
        if (!network.tryConsumeEnergy(network.transferCostAt(pipePos))) {
            return stack;
        }
        ItemStack moving = stack.copyWithCount(acceptable);
        if (local) {
            // Already at the destination pipe: hand it to the attached inventory directly.
            ItemStack rest = ItemHandlerHelper.insertItemStacked(destinationInventory, moving, false);
            if (network.blockEntityAt(destinationPos) instanceof PipeBlockEntity destinationPipe) {
                destinationPipe.onItemsDelivered(moving, moving.getCount() - rest.getCount());
            }
            return stack.copyWithCount(stack.getCount() - acceptable + rest.getCount());
        }
        network.beginTransit(path, moving, destinationPos, false);
        return stack.copyWithCount(stack.getCount() - acceptable);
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
        if (result.isEmpty() || !network.hasPowerAt(pipePos) || !network.tryConsumeEnergy(network.transferCostAt(pipePos))) {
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
     * ordinary network pull mechanisms (a Request pipe's own pull toward its pending want, a
     * Supply pipe's own filter pull) once the freshly-made stock lands in {@code craftable}'s own
     * supply — this method's only job is making sure there's something there to pull in the first
     * place, never pushing it anywhere itself.
     */
    /** Idle crafting passes (10 ticks each) before a crafter sends its leftover ingredients back — long enough to ride out gaps between orders. */
    private static final int RETURN_AFTER_IDLE_PASSES = 20;

    public static boolean tryCraftOnDemand(BlockPos pipePos, @Nullable NetworkCraftable craftable, LogisticsNetwork network) {
        if (craftable == null) {
            return false;
        }
        List<NetworkCraftable> variants = craftable.variants();
        if (variants.size() == 1 && variants.get(0) == craftable) {
            return craftOnDemand(pipePos, craftable, network, true);
        }
        // A crafter that can make many things (a Fabricator): only look at the ones somebody wants right now.
        List<NetworkCraftable> wanted = new ArrayList<>();
        boolean wantedFromOutside = false;
        long now = network.gameTime();
        for (NetworkCraftable variant : variants) {
            ItemStack product = variant.displayedResult();
            if (product.isEmpty()) {
                continue;
            }
            boolean outside = totalOutstandingDemand(product, network, false) > 0;
            if (outside || variant.plannedOutput(now) > 0) {
                wanted.add(variant);
                wantedFromOutside |= outside;
            }
        }
        // Parts other wanted recipes need go first, so the machine builds them before taking on the recipe that waits for them.
        // Ordered by how long a chain of wanted parts each recipe sits on top of, so a Mk4 never starts before its Mk3, Mk2 and Mk1.
        List<NetworkCraftable> ordered = new ArrayList<>(wanted);
        Map<NetworkCraftable, Integer> depth = new HashMap<>();
        for (NetworkCraftable variant : wanted) {
            depth.put(variant, dependencyDepth(variant, wanted, new HashSet<>()));
        }
        ordered.sort(Comparator.comparingInt(depth::get));
        boolean craftedAnything = false;
        for (NetworkCraftable variant : ordered) {
            // Standing orders this pipe placed upstream belong to all its variants, so one with nothing
            // wanted from outside mustn't cancel what another one just ordered.
            craftedAnything |= craftOnDemand(pipePos, variant, network, !wantedFromOutside);
        }
        return craftedAnything;
    }

    /** How many wanted recipes deep {@code variant} sits: 0 when it needs none of the others' results, else one more than the deepest it needs. */
    private static int dependencyDepth(NetworkCraftable variant, List<NetworkCraftable> wanted, Set<NetworkCraftable> visiting) {
        if (!visiting.add(variant)) {
            return 0;
        }
        int deepest = -1;
        for (NetworkCraftable other : wanted) {
            if (other != variant && variant.recipeIngredients().containsKey(other.displayedResult().getItem())) {
                deepest = Math.max(deepest, dependencyDepth(other, wanted, visiting));
            }
        }
        visiting.remove(variant);
        return deepest + 1;
    }

    private static boolean craftOnDemand(BlockPos pipePos, NetworkCraftable craftable, LogisticsNetwork network, boolean mayCancelOrders) {
        if (craftable.keepsGridStocked()) {
            keepGridStocked(pipePos, craftable, network);
            return false;
        }
        ItemStack product = craftable.displayedResult();
        if (product.isEmpty()) {
            return false;
        }
        long now = network.gameTime();
        // Something outside the crafters wants this: plan the whole chain behind it now, so every
        // crafter upstream starts building and buffering its share right away.
        // Delivering first keeps the plan's stock figures valid for the rest of this call.
        if (totalOutstandingDemand(product, network, false) > 0) {
            deliverFinished(pipePos, craftable, product, network);
        }
        int externalDemand = totalOutstandingDemand(product, network, false);
        if (externalDemand > 0) {
            CraftingPlanner.Plan plan = CraftingPlanner.plan(network, product.getItem(), externalDemand);
            plan.apply(pipePos, now);
            tracePlan(pipePos, product, externalDemand, plan);
        }
        if (externalDemand <= 0 && mayCancelOrders) {
            // Nobody outside wants it any more: drop every standing order this pipe placed, here
            // and upstream, before working out the target, or a stale one would be mistaken for
            // fresh demand and built again.
            for (BlockPos pos : network.pipePositions()) {
                if (network.blockEntityAt(pos) instanceof PipeBlockEntity other) {
                    for (NetworkCraftable crafter : other.networkCraftables()) {
                        crafter.setPlannedOutput(pipePos, 0, 0);
                    }
                }
            }
        }
        int stock = countNetworkStock(product, network);
        int demand = totalOutstandingDemand(product, network, true);
        int toBuild = Math.max(demand - stock, craftable.plannedOutput(now));
        CraftTrace.logOnChange(pipePos, product.getItem() + ":" + externalDemand + ":" + demand + ":" + stock + ":" + craftable.plannedOutput(now),
                "crafter pipe {} ({}): outside demand {}, total demand {}, network stock {}, planned output {} -> {} to build",
                pipePos, CraftTrace.describe(product), externalDemand, demand, stock, craftable.plannedOutput(now), Math.max(0, toBuild));
        PipeBlockEntity self = network.blockEntityAt(pipePos) instanceof PipeBlockEntity pipe ? pipe : null;
        if (toBuild <= 0) {
            if (self != null) {
                self.clearIngredientOrders();
            }
            int idle = self == null ? 0 : self.noteCraftIdle(craftable.plannedOutput(now) <= 0);
            if (CraftTrace.enabled()) {
                Map<Item, Integer> held = snapshotStaged(craftable, self);
                if (!held.isEmpty()) {
                    CraftTrace.logOnChange(pipePos + "/idle", CraftTrace.describe(held),
                            "crafter pipe {} is idle (pass {}/{}) but still holds unused ingredients: {}",
                            pipePos, idle, RETURN_AFTER_IDLE_PASSES, CraftTrace.describe(held));
                }
            }            if (craftable.plannedOutput(now) <= 0 && idle >= RETURN_AFTER_IDLE_PASSES) {
                // Nothing has wanted it for a while: whatever ingredients are still staged go back
                // into the network like an Extractor's, but only where something will take them.
                Map<Item, Integer> before = snapshotStaged(craftable, self);
                int returned = pushUpTo(craftable.returnableIngredients(), pipePos, network, 64);
                if (craftable.usesPipeBuffer() && self != null) {
                    returned += pushUpTo(self.craftBuffer(), pipePos, network, 64);
                }
                if (returned > 0) {
                    LogiCraftMod.LOGGER.info("LogiCraft: crafter at {} ({}) idle, returned {} leftover ingredient(s) to the network",
                            pipePos, product.getHoverName().getString(), returned);
                    traceReturned(pipePos, before, snapshotStaged(craftable, self));
                }
            }
            return false;
        }
        if (self != null) {
            self.noteCraftIdle(false);
        }
        if (craftable.plannedOutput(now) <= 0) {
            // Wanted by another crafter rather than from outside: switch it on for the build.
            craftable.setPlannedOutput(pipePos, toBuild, now + CraftingPlanner.PLAN_TTL_TICKS);
        }
        boolean craftedAnything = false;
        int guard = 64;
        int startStock = stock;
        int startToBuild = toBuild;
        int passes = 0;
        while (toBuild > 0 && guard-- > 0) {
            passes++;
            boolean fed = feedGridFromBuffer(pipePos, craftable, network);
            boolean pulled = pullPendingIngredients(pipePos, craftable, network);
            pulled |= prefetchIngredients(pipePos, craftable, network, toBuild);
            craftable.autoCraftTick();
            int newStock = countNetworkStock(product, network);
            int newToBuild = Math.max(demand - newStock, craftable.plannedOutput(now));
            if (newStock > stock || newToBuild < toBuild) {
                craftedAnything = true;
            }
            boolean progressed = fed || pulled || newStock > stock || newToBuild < toBuild;
            stock = newStock;
            toBuild = newToBuild;
            if (!progressed) {
                break;
            }
        }
        if (craftedAnything || passes > 0 && guard <= 0) {
            CraftTrace.log("crafter pipe {} ({}): {} pass(es), network stock {} -> {}, still to build {} (was {}){}",
                    pipePos, CraftTrace.describe(product), passes, startStock, stock, Math.max(0, toBuild), startToBuild,
                    guard <= 0 ? " — hit the 64-pass guard" : "");
        }
        return craftedAnything;
    }

    private static void tracePlan(BlockPos pipePos, ItemStack product, int demand, CraftingPlanner.Plan plan) {
        if (!CraftTrace.enabled()) {
            return;
        }
        StringBuilder steps = new StringBuilder();
        for (CraftingPlanner.Entry entry : plan.entries().values()) {
            if (steps.length() > 0) {
                steps.append("; ");
            }
            steps.append(entry.pos()).append(" builds ").append(entry.units()).append("x ").append(CraftTrace.name(entry.craftable().displayedResult().getItem()));
        }
        CraftTrace.logOnChange(pipePos + "/plan", steps + "|" + plan.missing(),
                "build plan from crafter pipe {} for {}x {}: [{}], raw items the network lacks: {}",
                pipePos, demand, CraftTrace.name(product.getItem()), steps, CraftTrace.describe(plan.missing()));
        if (!plan.missing().isEmpty()) {
            CraftTrace.logOnChange(pipePos + "/missing", plan.missing().toString(),
                    "WARNING plan from crafter pipe {} cannot be completed, the network lacks: {}", pipePos, CraftTrace.describe(plan.missing()));
        }
    }

    /** Everything a crafter currently holds that a recipe could use: its own grid plus the pipe's ingredient buffer. */
    private static Map<Item, Integer> snapshotStaged(NetworkCraftable craftable, @Nullable PipeBlockEntity pipe) {
        Map<Item, Integer> held = new java.util.LinkedHashMap<>(craftable.stagedIngredients());
        if (craftable.usesPipeBuffer() && pipe != null) {
            IItemHandler buffer = pipe.craftBuffer();
            for (int slot = 0; slot < buffer.getSlots(); slot++) {
                ItemStack stack = buffer.getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    held.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
        }
        return held;
    }

    private static void traceReturned(BlockPos pipePos, Map<Item, Integer> before, Map<Item, Integer> after) {
        if (!CraftTrace.enabled()) {
            return;
        }
        Map<Item, Integer> sentBack = new java.util.LinkedHashMap<>();
        before.forEach((item, count) -> {
            int gone = count - after.getOrDefault(item, 0);
            if (gone > 0) {
                sentBack.put(item, gone);
                CraftTrace.recordReturned(pipePos, item, gone);
            }
        });
        CraftTrace.log("crafter pipe {} sent unused ingredients back to the network: {}. Ledger: {}",
                pipePos, CraftTrace.describe(sentBack), CraftTrace.ledger(pipePos));
    }

    /**
     * Sends finished product sitting in the crafter's done buffer straight to whichever
     * outside request still lacks it, so the last items of an order never depend on the requester
     * managing to pull them. What's already in flight is subtracted by {@code deficitFor}.
     */
    private static void deliverFinished(BlockPos pipePos, NetworkCraftable craftable, ItemStack product, LogisticsNetwork network) {
        IItemHandler output = craftable.outputInventory();
        if (output == null || countMatching(output, product) <= 0 || !network.hasPowerAt(pipePos)) {
            return;
        }
        for (BlockPos requestPos : network.supplyEndpointsNear(pipePos)) {
            if (!(network.blockEntityAt(requestPos) instanceof PipeBlockEntity supplyPipe) || supplyPipe.networkCraftable() != null) {
                continue;
            }
            int deficit = supplyPipe.totalDeficitFor(product, network);
            IItemHandler destination = network.inventoryAt(requestPos);
            if (deficit <= 0 || destination == null || !network.tryConsumeEnergy(network.transferCostAt(pipePos))) {
                continue;
            }
            int sent = moveMatching(output, destination, product, deficit, pipePos, requestPos, network);
            if (sent > 0) {
                CraftTrace.log("crafter pipe {}: delivered {}x {} straight to supply pipe {} (it was short by {})",
                        pipePos, sent, CraftTrace.name(product.getItem()), requestPos, deficit);
            }
            if (countMatching(output, product) <= 0) {
                return;
            }
        }
    }

    /**
     * Keeps a crafter that {@link NetworkCraftable#keepsGridStocked} (an Autocrafter in Collect or
     * Drop mode) loaded with everything its pattern needs, ready for whatever triggers the craft:
     * plans everything it's missing (other crafters' products included), orders the whole chain at
     * once and pulls whatever's already available. If a player is waiting on it and the network
     * can't supply something with nothing on its way, that wait is failed with the reason;
     * otherwise the crafter itself finishes it once the grid is complete. Never crafts itself.
     */
    private static void keepGridStocked(BlockPos pipePos, NetworkCraftable craftable, LogisticsNetwork network) {
        CraftingPlanner.Plan plan = CraftingPlanner.planCrafts(network, pipePos, craftable, 1);
        plan.apply(pipePos, network.gameTime());
        Map<Item, Integer> pending = craftable.pendingIngredientNeed();
        if (CraftTrace.enabled()) {
            ItemStack product = craftable.displayedResult();
            tracePlan(pipePos, product, 1, plan);
            CraftTrace.logOnChange(pipePos + "/stocked", pending.toString(),
                    "crafter pipe {} keeps its grid stocked for {}: still missing {}", pipePos, CraftTrace.describe(product), CraftTrace.describe(pending));
        }
        if (pending.isEmpty()) {
            if (network.blockEntityAt(pipePos) instanceof PipeBlockEntity pipe) {
                pipe.clearIngredientOrders();
            }
            return;
        }
        boolean activity = pullPendingIngredients(pipePos, craftable, network);
        for (Item item : pending.keySet()) {
            activity |= network.countInFlightTo(pipePos, new ItemStack(item)) > 0;
        }
        if (activity) {
            return;
        }
        if (!plan.missing().isEmpty()) {
            CraftTrace.log("crafter pipe {}: manual request failed, network lacks {}", pipePos, CraftTrace.describe(plan.missing()));
            MutableComponent list = Component.empty();
            for (Map.Entry<Item, Integer> entry : plan.missing().entrySet()) {
                if (!list.getSiblings().isEmpty()) {
                    list.append(", ");
                }
                list.append(entry.getValue() + "x ").append(entry.getKey().getDescription());
            }
            craftable.failManualRequest(Component.translatable("message.logicraft.autocrafter.missing", list));
        } else if (!plan.hasUpstream(pipePos)) {
            CraftTrace.log("crafter pipe {}: manual request failed, nothing upstream can supply {}", pipePos, CraftTrace.describe(pending));
            craftable.failManualRequest(Component.translatable("message.logicraft.autocrafter.unavailable"));
        }
    }

    /** Moves what the grid is missing out of the pipe's ingredient buffer into the grid itself. */
    private static boolean feedGridFromBuffer(BlockPos pipePos, NetworkCraftable craftable, LogisticsNetwork network) {
        if (!craftable.usesPipeBuffer() || !(network.blockEntityAt(pipePos) instanceof PipeBlockEntity pipe)) {
            return false;
        }
        Map<Item, Integer> need = craftable.pendingIngredientNeed();
        if (need.isEmpty()) {
            return false;
        }
        IItemHandler grid = craftable.ingredientInputHandler();
        IItemHandler buffer = pipe.craftBuffer();
        boolean moved = false;
        for (int slot = 0; slot < buffer.getSlots(); slot++) {
            ItemStack stack = buffer.getStackInSlot(slot);
            if (stack.isEmpty() || !need.containsKey(stack.getItem())) {
                continue;
            }
            ItemStack probe = buffer.extractItem(slot, 9, true);
            int accepted = probe.getCount() - ItemHandlerHelper.insertItemStacked(grid, probe, true).getCount();
            if (accepted > 0) {
                ItemStack moving = buffer.extractItem(slot, accepted, false);
                ItemHandlerHelper.insertItemStacked(grid, moving, false);
                CraftTrace.log("crafter pipe {}: moved {}x {} from the pipe buffer into the crafter grid", pipePos, moving.getCount(), CraftTrace.name(moving.getItem()));
                moved = true;
            }
        }
        return moved;
    }

    /**
     * Orders ingredients for every craft still to do ({@code itemsWanted} of the result) into the
     * pipe's buffer at once, as far as there's room, so later crafts needn't wait on a fresh
     * request each. Counts what's already in the grid, the buffer and in flight toward them.
     */
    private static boolean prefetchIngredients(BlockPos pipePos, NetworkCraftable craftable, LogisticsNetwork network, int itemsWanted) {
        if (!craftable.usesPipeBuffer() || !(network.blockEntityAt(pipePos) instanceof PipeBlockEntity pipe)) {
            return false;
        }
        int crafts = (itemsWanted + Math.max(1, craftable.displayedResult().getCount()) - 1) / Math.max(1, craftable.displayedResult().getCount());
        IItemHandler sink = pipe.ingredientSink(craftable);
        boolean pulled = false;
        for (Map.Entry<Item, Integer> entry : craftable.recipeIngredients().entrySet()) {
            ItemStack one = new ItemStack(entry.getKey());
            if (!ItemHandlerHelper.insertItemStacked(sink, one, true).isEmpty()) {
                continue;
            }
            boolean sent = pullOrdered(pipe, entry.getKey(), entry.getValue() * crafts - countMatching(sink, one), sink, pipePos, network);
            if (sent) {
                LogiCraftMod.LOGGER.info("LogiCraft: crafter at {} ({}) prefetching for {} more item(s): {}x {}", pipePos,
                        craftable.displayedResult().getHoverName().getString(), itemsWanted, entry.getValue() * crafts, one.getHoverName().getString());
            }
            pulled |= sent;
        }
        return pulled;
    }

    /**
     * Pulls whatever {@code craftable}'s pattern is still missing from the network's supply into
     * its ingredient buffer. {@link NetworkCraftable#pendingIngredientNeed} is what's still
     * missing, while {@link #tryPullMatching} wants a stock target, so what's already in the
     * buffer is added back on.
     */
    public static boolean pullPendingIngredients(BlockPos pipePos, NetworkCraftable craftable, LogisticsNetwork network) {
        PipeBlockEntity pipe = network.blockEntityAt(pipePos) instanceof PipeBlockEntity found ? found : null;
        IItemHandler buffer = pipe != null ? pipe.ingredientSink(craftable) : craftable.ingredientInputHandler();
        boolean pulled = false;
        for (Map.Entry<Item, Integer> entry : craftable.pendingIngredientNeed().entrySet()) {
            int need = entry.getValue();
            if (pipe == null) {
                pulled |= tryPullMatching(new ItemStack(entry.getKey(), need + countMatching(buffer, new ItemStack(entry.getKey()))), buffer, pipePos, network);
            } else {
                pulled |= pullOrdered(pipe, entry.getKey(), need, buffer, pipePos, network);
            }
        }
        return pulled;
    }

    /**
     * Orders {@code item} for a crafter the way a Request pipe orders its want: the first time it
     * is short, the {@code missing} amount becomes an order recorded on the pipe, and only items arriving through the pipe work it off (see
     * {@link PipeBlockEntity#onItemsDelivered}). While the order stands the pipe keeps fetching
     * what is still outstanding and not already in flight, however fast the delivered items get
     * used, and never re-derives the amount from the grid. An order is trimmed when the crafter
     * no longer needs it in full.
     */
    private static boolean pullOrdered(PipeBlockEntity pipe, Item item, int missing, IItemHandler sink,
                                       BlockPos pipePos, LogisticsNetwork network) {
        ItemStack template = new ItemStack(item);
        int inFlight = network.countInFlightTo(pipePos, template);
        int order = pipe.ingredientOrder(item);
        order = order <= 0 ? missing : Math.min(order, missing);
        pipe.setIngredientOrder(item, order);
        // Items arriving at a sink with no room are turned around and sent back, so never launch more than will fit.
        int room = Math.max(0, sinkCapacity(sink, template) - inFlight);
        int wanted = Math.min(order - inFlight, room);
        if (wanted <= 0 && order - inFlight > 0) {
            CraftTrace.logOnChange(pipePos + "/room/" + CraftTrace.name(item), order + ":" + inFlight + ":" + room,
                    "crafter pipe {}: holding back {}x {} — buffer has no room (standing order {}, {} in flight, {} now in sink)",
                    pipePos, order - inFlight, CraftTrace.name(item), order, inFlight, countMatching(sink, template));
            return false;
        }
        int sent = pullAmount(template, wanted, sink, pipePos, network);
        if (sent > 0) {
            CraftTrace.recordOrdered(pipePos, item, sent);
            CraftTrace.log("crafter pipe {}: ordered {}x {} from the network (still missing {}, standing order {}, {} already in flight, {} now in sink). Ledger: {}",
                    pipePos, sent, CraftTrace.name(item), missing, order, inFlight, countMatching(sink, template), CraftTrace.ledger(pipePos));
            if (sent + inFlight > order) {
                CraftTrace.warn("crafter pipe {}: sent {}x {} plus {} in flight exceeds its standing order of {}",
                        pipePos, sent, CraftTrace.name(item), inFlight, order);
            }
        } else {
            explainStalledOrder(template, order - inFlight, sink, pipePos, network);
        }
        return sent > 0;
    }

    private static final Map<Long, Long> STALL_LOGGED = new java.util.HashMap<>();

    /** How many more of {@code template} {@code sink} could take right now, ignoring anything still in flight toward it. */
    private static int sinkCapacity(IItemHandler sink, ItemStack template) {
        int probe = 1 << 20;
        return probe - ItemHandlerHelper.insertItemStacked(sink, template.copyWithCount(probe), true).getCount();
    }

    /** Logs, at most every 10 seconds per pipe and item, why an ingredient order that should have been sent moved nothing. */
    private static void explainStalledOrder(ItemStack template, int amount, IItemHandler sink, BlockPos pipePos, LogisticsNetwork network) {
        long now = network.gameTime();
        long key = pipePos.asLong() * 31 + template.getItem().hashCode();
        Long last = STALL_LOGGED.get(key);
        if (last != null && now - last < 200) {
            return;
        }
        STALL_LOGGED.put(key, now);
        String name = template.getHoverName().getString();
        if (amount <= 0) {
            LogiCraftMod.LOGGER.info("LogiCraft: crafter at {} is waiting on {} already in flight ({} on its way)", pipePos, name, network.countInFlightTo(pipePos, template));
            return;
        }
        if (!network.hasPowerAt(pipePos)) {
            LogiCraftMod.LOGGER.info("LogiCraft: crafter at {} can't order {}: its pipe has no power", pipePos, name);
            return;
        }
        boolean anyHeld = false;
        for (BlockPos providerPos : network.providerEndpointsNear(pipePos)) {
            IItemHandler inventory = network.inventoryAt(providerPos);
            int held = inventory == null ? 0 : countMatching(inventory, template);
            if (held <= 0) {
                continue;
            }
            anyHeld = true;
            int offered = Math.min(amount, held);
            int accepted = offered - ItemHandlerHelper.insertItemStacked(sink, template.copyWithCount(offered), true).getCount();
            LogiCraftMod.LOGGER.info("LogiCraft: crafter at {} wants {}x {}; supply at {} holds {} but nothing was sent (path {} pipes, crafter would accept {})",
                    pipePos, amount, name, providerPos, held, network.pathBetween(providerPos, pipePos).size(), accepted);
        }
        if (!anyHeld) {
            LogiCraftMod.LOGGER.info("LogiCraft: crafter at {} wants {}x {} but no provider endpoint (of {}) holds any", pipePos, amount, name, network.providerEndpoints().size());
        }
    }

    /**
     * Sum of every request-capable pipe's outstanding {@link PipeBlockEntity#deficitFor} for
     * {@code product} — how much of it is genuinely still wanted somewhere in the network right
     * now, net of whatever's already sitting at each destination or already in flight toward it.
     * Zero means nobody's actually asking for it at the moment, which is what keeps {@link
     * #tryCraftOnDemand} passive the rest of the time. {@code includeCrafters} false leaves out
     * the ingredient needs of crafting pipes themselves, leaving only what's wanted from outside.
     */
    private static int totalOutstandingDemand(ItemStack product, LogisticsNetwork network, boolean includeCrafters) {
        int total = 0;
        for (BlockPos pos : network.supplyEndpoints()) {
            if (network.blockEntityAt(pos) instanceof PipeBlockEntity supplyPipe) {
                if (!includeCrafters && supplyPipe.networkCraftable() != null) {
                    continue;
                }
                total += supplyPipe.totalDeficitFor(product, network);
            }
        }
        return total;
    }

    /**
     * Real stock of {@code template} actually sitting in the network's Provider endpoints right now
     * — never counts anything a Crafting pipe could still make but hasn't yet, unlike {@link
     * net.okkara.logicraft.logistics.LogisticsNetwork#aggregatedInventory()}'s own listing.
     */
    static int countNetworkStock(ItemStack template, LogisticsNetwork network) {
        int total = 0;
        for (BlockPos providerPos : network.providerEndpoints()) {
            IItemHandler inventory = stockInventory(providerPos, network);
            if (inventory != null) {
                total += countMatching(inventory, template);
            }
        }
        return total;
    }

    /** A crafter's finished results only — its ingredient buffer isn't stock, even though a pipe sees it as part of the same inventory. */
    @Nullable
    private static IItemHandler stockInventory(BlockPos providerPos, LogisticsNetwork network) {
        if (network.blockEntityAt(providerPos) instanceof PipeBlockEntity pipe) {
            NetworkCraftable craftable = pipe.networkCraftable();
            IItemHandler output = craftable == null ? null : craftable.outputInventory();
            if (output != null) {
                return output;
            }
        }
        return network.inventoryAt(providerPos);
    }

    /**
     * Non-committing counterpart to {@link #tryDeliverCrafted}: true if the network currently has
     * somewhere {@code result} could go in full right now — a Supply endpoint with an outstanding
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
