package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.minecraft.world.level.block.Block;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.CraftActivity;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;
import net.okkara.logicraft.config.LogiCraftConfig;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One connected component of the pipe graph: every pipe in it, which directions each pipe links
 * on, the request/provider endpoints reachable within it, and every RF source any pipe in it
 * happens to be adjacent to. Rebuilt from world state by {@link LogisticsNetworkManager} whenever
 * the topology changes — this object itself is never persisted, matching how vanilla never
 * persists redstone-wire or fence connectivity either.
 */
public final class LogisticsNetwork {

    private final UUID id;
    private final ServerLevel level;
    private final LogisticsNetworkManager manager;
    private final Map<BlockPos, Set<Direction>> connections = new HashMap<>();
    private final List<BlockPos> supplyEndpoints = new ArrayList<>();
    /** Pipes with a standing order (see {@link PipeBlockEntity#pendingWant()}); they count as request destinations while it lasts. */
    private final Set<BlockPos> orderTargets = new LinkedHashSet<>();
    private final List<BlockPos> providerEndpoints = new ArrayList<>();
    private final List<BlockPos> fluidProviderEndpoints = new ArrayList<>();
    private final List<BlockPos> basicEndpoints = new ArrayList<>();
    // Source block position -> the side of that source block facing the adjacent pipe.
    // Any pipe type adjacent to an RF-producing block counts, not just a dedicated controller.
    private final Map<BlockPos, Direction> powerSources = new LinkedHashMap<>();
    // Every pipe position within LogiCraftConfig#maxConnectionPipeRun() plain-Connection-pipe hops
    // of a power source, where a powered Routing pipe resets the hop count — see
    // #computePowerPropagation. Position-specific, unlike #hasReachablePower().
    private final Set<BlockPos> poweredPositions = new HashSet<>();

    LogisticsNetwork(UUID id, ServerLevel level, LogisticsNetworkManager manager) {
        this.id = id;
        this.level = level;
        this.manager = manager;
    }

    public UUID id() {
        return id;
    }

    public int pipeCount() {
        return connections.size();
    }

    public long gameTime() {
        return level.getGameTime();
    }

    public Set<BlockPos> pipePositions() {
        return Collections.unmodifiableSet(connections.keySet());
    }

    public Set<Direction> connectionsOf(BlockPos pos) {
        return connections.getOrDefault(pos, Set.of());
    }

    /** Highest {@link PipeBlockEntity#priority()} first, so a player can prefer one Supply pipe over another when stock is scarce. */
    public List<BlockPos> supplyEndpoints() {
        return sortedByPriorityDescending(allRequestPositions());
    }

    /** Highest {@link PipeBlockEntity#priority()} first, so a player can prefer one Provider pipe's inventory over another's. */
    public List<BlockPos> providerEndpoints() {
        return sortedByPriorityDescending(providerEndpoints);
    }

    /**
     * Basic pipes: the network's fallback destination for anything no Supply pipe claims.
     * Highest {@link PipeBlockEntity#priority()} first, in case more than one is in the network.
     */
    public List<BlockPos> basicEndpoints() {
        return sortedByPriorityDescending(basicEndpoints);
    }

    /**
     * {@link #supplyEndpoints()}, but ties in priority are broken by distance from {@code origin}
     * instead of arbitrary BFS-visit order — "always look for the closest routed [endpoint] if
     * there isn't a higher priority" elsewhere in the network.
     */
    public List<BlockPos> supplyEndpointsNear(BlockPos origin) {
        return sortedByPriorityThenDistance(allRequestPositions(), origin);
    }

    private List<BlockPos> allRequestPositions() {
        if (orderTargets.isEmpty()) {
            return supplyEndpoints;
        }
        List<BlockPos> all = new ArrayList<>(supplyEndpoints);
        for (BlockPos target : orderTargets) {
            if (!all.contains(target)) {
                all.add(target);
            }
        }
        return all;
    }

    /** A copy of the pipes that currently have a standing order. */
    List<BlockPos> orderTargets() {
        return List.copyOf(orderTargets);
    }

    /** Marks or unmarks {@code pos} as a pipe with a standing order, so it counts as a request destination while it has one. */
    public void setOrderTarget(BlockPos pos, boolean hasOrder) {
        if (hasOrder) {
            orderTargets.add(pos);
        } else {
            orderTargets.remove(pos);
        }
    }

    /** @see #supplyEndpointsNear */
    public List<BlockPos> fluidProviderEndpointsNear(BlockPos origin) {
        return sortedByPriorityThenDistance(fluidProviderEndpoints, origin);
    }

    public List<BlockPos> providerEndpointsNear(BlockPos origin) {
        return sortedByPriorityThenDistance(providerEndpoints, origin);
    }

    /** @see #supplyEndpointsNear */
    public List<BlockPos> basicEndpointsNear(BlockPos origin) {
        return sortedByPriorityThenDistance(basicEndpoints, origin);
    }

    /**
     * Copies {@code positions}, sorted by each one's own {@link PipeBlockEntity#priority()} —
     * highest first — so callers choosing among several same-type endpoints naturally prefer
     * whichever one a player has bumped up. Ties keep their original (BFS visit) order.
     */
    private List<BlockPos> sortedByPriorityDescending(List<BlockPos> positions) {
        List<BlockPos> sorted = new ArrayList<>(positions);
        sorted.sort(Comparator.comparingInt(this::priorityAt).reversed());
        return sorted;
    }

    /**
     * Same ordering as {@link #sortedByPriorityDescending}, but using each endpoint's effective
     * priority from {@code origin} (see {@link #effectivePriority}), and a tie is broken by hop
     * distance from {@code origin} — ascending, so the closest one wins — rather than left
     * arbitrary. An endpoint with no surviving path to {@code origin} sorts last, not excluded:
     * callers already handle a candidate that turns out to be unreachable when they try it.
     */
    private List<BlockPos> sortedByPriorityThenDistance(List<BlockPos> positions, BlockPos origin) {
        Map<BlockPos, int[]> keys = new HashMap<>();
        for (BlockPos pos : positions) {
            List<BlockPos> path = pathBetween(origin, pos);
            keys.put(pos, new int[]{effectivePriority(pos, path), path.isEmpty() ? Integer.MAX_VALUE : path.size() - 1});
        }
        List<BlockPos> sorted = new ArrayList<>(positions);
        sorted.sort(Comparator.<BlockPos>comparingInt(pos -> keys.get(pos)[0]).reversed()
                .thenComparingInt(pos -> keys.get(pos)[1]));
        return sorted;
    }

    /**
     * The endpoint's own priority plus the priority of every plain Routing pipe strictly between
     * the origin and the endpoint on {@code path}, so a Routing pipe's priority boosts everything
     * behind it as seen from where the item starts.
     */
    private int effectivePriority(BlockPos endpoint, List<BlockPos> path) {
        int total = priorityAt(endpoint);
        for (int i = 1; i < path.size() - 1; i++) {
            if (level.getBlockEntity(path.get(i)) instanceof PipeBlockEntity pipeBE
                    && pipeBE.getType() == ModBlockEntities.ROUTING_PIPE.get()) {
                total += pipeBE.priority();
            }
        }
        return total;
    }

    private int priorityAt(BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE ? pipeBE.priority() : 0;
    }

    /**
     * For the pipe's own GUI: every other "smart" pipe (anything but a plain Connection pipe)
     * reachable from {@code origin}, how many hops away, and which of {@code origin}'s own links
     * starts the shortest path to it — closest first. A single BFS rooted at {@code origin}
     * computes every entry at once: a node's first hop is inherited from whichever neighbor
     * discovered it, tracing back only one more step than {@link #pathBetween} already does for a
     * single destination, so this is no more expensive in kind than routing already is.
     */
    public List<RouteEntry> routingTableFrom(BlockPos origin) {
        if (!connections.containsKey(origin)) {
            return List.of();
        }
        Map<BlockPos, Integer> distance = new HashMap<>();
        Map<BlockPos, Direction> firstHop = new HashMap<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        distance.put(origin, 0);
        queue.add(origin);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            int currentDistance = distance.get(current);
            for (Direction dir : connections.getOrDefault(current, Set.of())) {
                BlockPos next = current.relative(dir);
                if (!connections.containsKey(next) || distance.containsKey(next)) {
                    continue;
                }
                distance.put(next, currentDistance + 1);
                firstHop.put(next, current.equals(origin) ? dir : firstHop.get(current));
                queue.add(next);
            }
        }

        List<RouteEntry> table = new ArrayList<>();
        for (var entry : distance.entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.equals(origin)) {
                continue;
            }
            Block block = level.getBlockState(pos).getBlock();
            if (block instanceof PipeBlock pipeBlock && pipeBlock.isBareConnectionPipe()) {
                continue;
            }
            table.add(new RouteEntry(pos, block.getDescriptionId(), entry.getValue(), firstHop.get(pos)));
        }
        table.sort(Comparator.comparingInt(RouteEntry::distance));
        return table;
    }

    /** Generic block-entity lookup, used by push-based logic that needs to inspect another pipe's own state (e.g. a Supply pipe's filter). */
    @Nullable
    public BlockEntity blockEntityAt(BlockPos pos) {
        return level.getBlockEntity(pos);
    }

    public Set<BlockPos> powerSourcePositions() {
        return Collections.unmodifiableSet(powerSources.keySet());
    }

    /**
     * The handler items for a pipe at the given position are inserted into/taken from, if any —
     * delegates to the pipe's own {@link PipeBlockEntity#deliveryInventory()}, so a Provider pipe's
     * combined view across every side it's attached on works here automatically, same as
     * everywhere else that calls this.
     */
    @Nullable
    public IItemHandler inventoryAt(BlockPos pipePos) {
        return level.getBlockEntity(pipePos) instanceof PipeBlockEntity pipeBE ? pipeBE.deliveryInventory() : null;
    }

    /** @see #storageStats() */
    public record StorageStats(int freeSlotsWorth, int totalSlotsWorth) {
    }

    /**
     * Free vs. total item-storage capacity across every inventory any pipe in the network is
     * attached to — what the Power Controller's gauge shows. Deliberately excludes the Improved
     * Crafting Grid's buffer: it's a working inventory a recipe actively drains and refills, not
     * network storage, and counting it would make the gauge swing with crafting activity rather
     * than reflect actual spare capacity. Each inventory is counted once even if a Provider pipe
     * reaches it on multiple sides at once, via {@link PipeBlockEntity#attachedInventorySides()}.
     * "Slots worth" rather than a literal slot count, since a partly-filled slot contributes its
     * remaining headroom (stack size minus what's there), not a flat 0 or 1.
     */
    public StorageStats storageStats() {
        Set<BlockPos> visitedInventories = new HashSet<>();
        int free = 0;
        int total = 0;
        for (BlockPos pipePos : connections.keySet()) {
            if (!(level.getBlockEntity(pipePos) instanceof PipeBlockEntity pipeBE)) {
                continue;
            }
            for (Direction dir : pipeBE.attachedInventorySides()) {
                BlockPos invPos = pipePos.relative(dir);
                if (!visitedInventories.add(invPos)) {
                    continue;
                }
                if (level.getBlockEntity(invPos) instanceof ImprovedCraftingGridBlockEntity) {
                    continue;
                }
                IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, invPos, dir.getOpposite());
                if (handler == null) {
                    continue;
                }
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    ItemStack stack = handler.getStackInSlot(slot);
                    int maxStack = stack.isEmpty() ? 64 : stack.getMaxStackSize();
                    total += maxStack;
                    free += stack.isEmpty() ? maxStack : Math.max(0, maxStack - stack.getCount());
                }
            }
        }
        return new StorageStats(free, total);
    }

    /**
     * One merged entry per distinct item+tag across every Provider endpoint's attached inventory —
     * what a Request pipe's screen searches and lists. Counts can exceed 64; this is a display
     * total, never a real stack meant to go through normal stacking rules. Only items actually in
     * stock are listed: what the network can make but has none of shows up in {@link #knownRecipes()}
     * instead (a zero-count stack can't be used for it, since it reports itself as air).
     */
    public List<ItemStack> aggregatedInventory() {
        List<ItemStack> merged = new ArrayList<>();
        for (BlockPos providerPos : providerEndpoints) {
            IItemHandler inventory = inventoryAt(providerPos);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < inventory.getSlots(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                boolean mergedIntoExisting = false;
                for (ItemStack existing : merged) {
                    if (ItemStack.isSameItemSameComponents(existing, stack)) {
                        existing.setCount(existing.getCount() + stack.getCount());
                        mergedIntoExisting = true;
                        break;
                    }
                }
                if (!mergedIntoExisting) {
                    ItemStack copy = stack.copy();
                    merged.add(copy);
                }
            }
        }
        return merged;
    }

    /**
     * One entry per distinct recipe any crafting-capable pipe in the network (a Crafting Pipe or a
     * Modular Pipe's Crafting module, via {@link PipeBlockEntity#networkCraftable()}) is currently
     * set up to produce — what a Request/Improved Crafting Grid screen's recipes panel browses.
     * Deduplicated by result+ingredients, so two Autocrafters both set up to make the same thing
     * only show up once.
     */
    public List<NetworkRecipe> knownRecipes() {
        List<NetworkRecipe> recipes = new ArrayList<>();
        for (BlockPos pos : connections.keySet()) {
            if (!(level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE)) {
                continue;
            }
            for (NetworkCraftable craftable : pipeBE.networkCraftables()) {
                ItemStack result = craftable.displayedResult();
                if (result.isEmpty()) {
                    continue;
                }
                Map<net.minecraft.world.item.Item, Integer> perCraft = craftable.recipeIngredients();
                List<ItemStack> ingredients = new ArrayList<>();
                for (ItemStack shown : craftable.displayedIngredients()) {
                    ingredients.add(shown.copyWithCount(Math.max(1, perCraft.getOrDefault(shown.getItem(), 1))));
                }
                CraftActivity activity = craftable.craftActivity();
                int duplicateAt = -1;
                for (int i = 0; i < recipes.size(); i++) {
                    NetworkRecipe existing = recipes.get(i);
                    if (ItemStack.isSameItemSameComponents(existing.result(), result) && sameIngredients(existing.ingredients(), ingredients)) {
                        duplicateAt = i;
                        break;
                    }
                }
                if (duplicateAt < 0) {
                    recipes.add(new NetworkRecipe(ingredients, result, activity));
                } else if (activity.ordinal() > recipes.get(duplicateAt).activity().ordinal()) {
                    recipes.set(duplicateAt, new NetworkRecipe(ingredients, result, activity));
                }
            }
        }
        return recipes;
    }

    private static boolean sameIngredients(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (ItemStack stack : a) {
            if (b.stream().noneMatch(other -> ItemStack.isSameItemSameComponents(stack, other))) {
                return false;
            }
        }
        return true;
    }

    /**
     * True at {@code pos} only if it's both within {@link LogiCraftConfig#maxConnectionPipeRun()}
     * plain-Connection-pipe hops of a power source (a powered Routing pipe resets that count, so
     * it can relay power further than the limit alone would reach) and the network actually has RF
     * to give. Unlike {@link #hasReachablePower}, this is position-specific — it's what a Routing
     * pipe checks before it trusts itself to forward anything.
     */
    public boolean hasPowerAt(BlockPos pos) {
        return poweredPositions.contains(pos) && hasReachablePower();
    }

    /**
     * Multi-source BFS from every power source's entry pipe, counting consecutive plain Connection
     * pipe hops. Any pipe that {@link PipeBlock#routesDeterministically()} — every type except a
     * bare Connection pipe — resets the count to 0 for whatever continues past it, as long as it
     * itself is in range, the same way a redstone repeater relays a signal further than it would
     * otherwise travel. Called once per rebuild, after {@link #connections} and {@link
     * #powerSources} are both fully populated.
     */
    void computePowerPropagation() {
        poweredPositions.clear();
        int maxRun = LogiCraftConfig.maxConnectionPipeRun();
        // Remaining plain Connection pipes a position can still power onward; a relay refills it to its own reach.
        Map<BlockPos, Integer> hops = new HashMap<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        for (var entry : powerSources.entrySet()) {
            BlockPos entryPipe = entry.getKey().relative(entry.getValue());
            if (connections.containsKey(entryPipe) && !hops.containsKey(entryPipe)) {
                hops.put(entryPipe, isRelay(entryPipe) ? reachAt(entryPipe, maxRun) : maxRun);
                queue.add(entryPipe);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            int budget = hops.get(current);
            for (Direction dir : connections.getOrDefault(current, Set.of())) {
                BlockPos next = current.relative(dir);
                int candidate = isRelay(next) ? reachAt(next, maxRun) : budget - 1;
                if (candidate < 0) {
                    continue;
                }
                Integer existing = hops.get(next);
                if (existing == null || candidate > existing) {
                    hops.put(next, candidate);
                    queue.add(next);
                }
            }
        }
        poweredPositions.addAll(hops.keySet());
    }

    private boolean isRelay(BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof PipeBlock pipeBlock && pipeBlock.routesDeterministically();
    }

    /** How many plain Connection pipes in a row a relay at {@code pos} can power: the configured run, scaled by its Power Upgrade. */
    private int reachAt(BlockPos pos, int baseRun) {
        return level.getBlockEntity(pos) instanceof RoutingPipeBlockEntity router ? baseRun * router.upgradeScale() : baseRun;
    }

    /** RF one transfer starting at {@code sourcePipePos} costs: faster (upgraded) routers draw proportionally more. */
    public int transferCostAt(BlockPos sourcePipePos) {
        int scale = level.getBlockEntity(sourcePipePos) instanceof RoutingPipeBlockEntity router ? router.upgradeScale() : 1;
        return LogiCraftConfig.transferCostRF() * scale;
    }

    /** True if any reachable power source currently has RF buffered. */
    public boolean hasReachablePower() {
        for (var entry : powerSources.entrySet()) {
            IEnergyStorage storage = energyAt(entry.getKey(), entry.getValue());
            if (storage != null && storage.getEnergyStored() > 0) {
                return true;
            }
        }
        return false;
    }

    public int totalBufferedEnergy() {
        int total = 0;
        for (var entry : powerSources.entrySet()) {
            IEnergyStorage storage = energyAt(entry.getKey(), entry.getValue());
            if (storage != null) {
                total += storage.getEnergyStored();
            }
        }
        return total;
    }

    public int totalEnergyCapacity() {
        int total = 0;
        for (var entry : powerSources.entrySet()) {
            IEnergyStorage storage = energyAt(entry.getKey(), entry.getValue());
            if (storage != null) {
                total += storage.getMaxEnergyStored();
            }
        }
        return total;
    }

    /**
     * Draws {@code amount} RF from a single reachable power source for one transfer operation.
     * No multi-source splitting — simplest correct v1, revisit only if a single operation ever
     * needs more than one source's per-tick transfer cap.
     */
    public boolean tryConsumeEnergy(int amount) {
        for (var entry : powerSources.entrySet()) {
            IEnergyStorage storage = energyAt(entry.getKey(), entry.getValue());
            if (storage == null) {
                continue;
            }
            int simulated = storage.extractEnergy(amount, true);
            if (simulated >= amount) {
                storage.extractEnergy(amount, false);
                return true;
            }
        }
        return false;
    }

    @Nullable
    private IEnergyStorage energyAt(BlockPos pos, Direction sideFacingPipe) {
        return level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, sideFacingPipe);
    }

    /**
     * BFS over the pipe graph only — a request/provider pipe's own inventory-facing direction is
     * also flagged `true` in its link booleans, but the neighbor on that side is never itself a
     * key in {@code connections}, so it's naturally skipped rather than mistaken for a pipe hop.
     * Returns an empty list if there's no route (shouldn't happen for two endpoints drawn from
     * this same network, but callers must still handle it).
     */
    public List<BlockPos> pathBetween(BlockPos from, BlockPos to) {
        if (from.equals(to)) {
            return List.of(from);
        }
        if (!connections.containsKey(from) || !connections.containsKey(to)) {
            return List.of();
        }
        Map<BlockPos, BlockPos> cameFrom = new HashMap<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        cameFrom.put(from, from);
        queue.add(from);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            if (current.equals(to)) {
                List<BlockPos> path = new ArrayList<>();
                for (BlockPos step = to; ; step = cameFrom.get(step)) {
                    path.add(step);
                    if (step.equals(from)) {
                        break;
                    }
                }
                Collections.reverse(path);
                return path;
            }
            for (Direction dir : connections.getOrDefault(current, Set.of())) {
                BlockPos next = current.relative(dir);
                if (!cameFrom.containsKey(next) && connections.containsKey(next)) {
                    cameFrom.put(next, current);
                    queue.add(next);
                }
            }
        }
        return List.of();
    }

    /**
     * Hands a physical stack off to the manager to carry visibly along {@code path} towards {@code
     * destinationPipePos}. If {@code terminal} is true (a Request pipe's order), arriving with
     * nowhere to put it just drops it right there — that's the intended outcome, not a failure.
     * Otherwise a destination that rejects the stack sends it back towards the source instead.
     */
    public void beginTransit(List<BlockPos> path, ItemStack stack, BlockPos destinationPipePos, boolean terminal) {
        manager.beginTransit(path, stack, destinationPipePos, terminal);
    }

    /** @see LogisticsNetworkManager#countInFlightTo */
    public int countInFlightTo(BlockPos destinationPipePos, ItemStack template) {
        return manager.countInFlightTo(destinationPipePos, template);
    }

    /** @see LogisticsNetworkManager#recallTransitsTo */
    public int recallTransitsTo(BlockPos destinationPipePos) {
        return manager.recallTransitsTo(destinationPipePos);
    }

    /** @see LogisticsNetworkManager#transitsTouching */
    public List<TransitInfo> activeTransits() {
        return manager.transitsTouching(this);
    }

    /** @see LogisticsNetworkManager#cancelTransit */
    public boolean cancelTransit(long transitId) {
        return manager.cancelTransit(transitId);
    }

    /**
     * Every Request pipe in this network with a standing {@link
     * net.okkara.logicraft.blockentity.pipe.PipeBlockEntity#pendingWant} that isn't fully
     * covered yet — the Power Controller's requests view. {@code crafting} flags a row whose item
     * some Crafting Pipe/module in this network is currently set up to produce, since that's what
     * {@link net.okkara.logicraft.blockentity.pipe.PipeTransferLogic#tryCraftOnDemand} is reacting
     * to on its own next tick, not something this has to trigger itself.
     */
    private final Map<Item, Long> lastDelivery = new HashMap<>();

    /** Marks that this item was delivered to a pipe; a request only counts as stale if nothing it depends on has moved for a while. */
    public void noteProgress(Item item) {
        lastDelivery.put(item, level.getGameTime());
    }

    /** Ticks since anything the wanted item is made from (or the item itself) last arrived somewhere. */
    private int ticksSinceProgress(Item wanted) {
        long latest = 0;
        Set<Item> seen = new HashSet<>();
        Deque<Item> todo = new ArrayDeque<>();
        todo.add(wanted);
        while (!todo.isEmpty() && seen.size() < 64) {
            Item item = todo.poll();
            if (!seen.add(item)) {
                continue;
            }
            latest = Math.max(latest, lastDelivery.getOrDefault(item, 0L));
            for (BlockPos pos : connections.keySet()) {
                if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
                    for (NetworkCraftable craftable : pipeBE.networkCraftables()) {
                        if (craftable.displayedResult().is(item)) {
                            todo.addAll(craftable.recipeIngredients().keySet());
                        }
                    }
                }
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, level.getGameTime() - latest));
    }

    public List<PendingRequestInfo> pendingRequests() {
        List<PendingRequestInfo> result = new ArrayList<>();
        for (BlockPos pos : connections.keySet()) {
            if (!(level.getBlockEntity(pos) instanceof PipeBlockEntity orderedPipe)) {
                continue;
            }
            ItemStack wanted = orderedPipe.pendingWant();
            if (wanted.isEmpty()) {
                continue;
            }
            int outstanding = orderedPipe.orderDeficit(wanted, this);
            if (outstanding <= 0) {
                continue;
            }
            result.add(new PendingRequestInfo(pos, wanted, outstanding, isAnyCraftingPipeProducing(wanted), Math.min(orderedPipe.pendingWantAge(), ticksSinceProgress(wanted.getItem()))));
        }
        return result;
    }

    private boolean isAnyCraftingPipeProducing(ItemStack template) {
        for (BlockPos pos : connections.keySet()) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
                for (NetworkCraftable craftable : pipeBE.networkCraftables()) {
                    if (ItemStack.isSameItemSameComponents(craftable.displayedResult(), template)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Clears one Request pipe's standing want — the Power Controller requests view's per-row cancel. */
    public void cancelPendingWant(BlockPos requestPipePos) {
        if (level.getBlockEntity(requestPipePos) instanceof PipeBlockEntity orderedPipe) {
            orderedPipe.setPendingWant(ItemStack.EMPTY);
        }
    }

    /**
     * The Power Controller requests view's "reset everything" action: cancels and drops every
     * in-flight transit touching this network, and clears every Request pipe's standing want in
     * it, so nothing is left queued up or moving.
     */
    public void resetAllRequests() {
        manager.cancelTransitsTouching(this);
        for (BlockPos pos : connections.keySet()) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity orderedPipe) {
                orderedPipe.setPendingWant(ItemStack.EMPTY);
            }
        }
    }

    void addPipe(BlockPos pos, Set<Direction> linkedDirections) {
        connections.put(pos, linkedDirections);
    }

    void addSupplyEndpoint(BlockPos pos) {
        supplyEndpoints.add(pos);
    }

    void addProviderEndpoint(BlockPos pos) {
        providerEndpoints.add(pos);
    }

    void addFluidProviderEndpoint(BlockPos pos) {
        fluidProviderEndpoints.add(pos);
    }

    void addBasicEndpoint(BlockPos pos) {
        basicEndpoints.add(pos);
    }

    void addPowerSource(BlockPos pos, Direction sideFacingPipe) {
        powerSources.put(pos, sideFacingPipe);
    }
}
