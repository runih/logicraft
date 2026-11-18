package net.okkara.logiflow.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.okkara.logiflow.blockentity.pipe.PipeBlockEntity;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One connected component of the pipe graph: every pipe in it, which directions each pipe links
 * on, the request/supply endpoints reachable within it, and every RF source any pipe in it
 * happens to be adjacent to. Rebuilt from world state by {@link LogisticsNetworkManager} whenever
 * the topology changes — this object itself is never persisted, matching how vanilla never
 * persists redstone-wire or fence connectivity either.
 */
public final class LogisticsNetwork {

    private final UUID id;
    private final ServerLevel level;
    private final LogisticsNetworkManager manager;
    private final Map<BlockPos, Set<Direction>> connections = new HashMap<>();
    private final List<BlockPos> requestEndpoints = new ArrayList<>();
    private final List<BlockPos> supplyEndpoints = new ArrayList<>();
    private final List<BlockPos> defaultEndpoints = new ArrayList<>();
    // Source block position -> the side of that source block facing the adjacent pipe.
    // Any pipe type adjacent to an RF-producing block counts, not just a dedicated controller.
    private final Map<BlockPos, Direction> powerSources = new LinkedHashMap<>();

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

    public Set<BlockPos> pipePositions() {
        return Collections.unmodifiableSet(connections.keySet());
    }

    public Set<Direction> connectionsOf(BlockPos pos) {
        return connections.getOrDefault(pos, Set.of());
    }

    public List<BlockPos> requestEndpoints() {
        return Collections.unmodifiableList(requestEndpoints);
    }

    public List<BlockPos> supplyEndpoints() {
        return Collections.unmodifiableList(supplyEndpoints);
    }

    /** Default pipes: the network's fallback destination for anything no Request pipe claims. */
    public List<BlockPos> defaultEndpoints() {
        return Collections.unmodifiableList(defaultEndpoints);
    }

    /** Generic block-entity lookup, used by push-based logic that needs to inspect another pipe's own state (e.g. a Request pipe's filter). */
    @Nullable
    public BlockEntity blockEntityAt(BlockPos pos) {
        return level.getBlockEntity(pos);
    }

    public Set<BlockPos> powerSourcePositions() {
        return Collections.unmodifiableSet(powerSources.keySet());
    }

    /** The attached-inventory handler for a request/supply pipe at the given position, if any. */
    @Nullable
    public IItemHandler inventoryAt(BlockPos pipePos) {
        if (!(level.getBlockEntity(pipePos) instanceof PipeBlockEntity pipeBE)) {
            return null;
        }
        Direction side = pipeBE.inventorySide();
        if (side == null) {
            return null;
        }
        BlockPos neighborPos = pipePos.relative(side);
        var neighborBE = level.getBlockEntity(neighborPos);
        if (neighborBE == null) {
            return null;
        }
        return neighborBE.getCapability(ForgeCapabilities.ITEM_HANDLER, side.getOpposite()).resolve().orElse(null);
    }

    /**
     * One merged entry per distinct item+tag across every Supply endpoint's attached inventory —
     * what a Withdraw pipe's screen searches and lists. Counts can exceed 64; this is a display
     * total, never a real stack meant to go through normal stacking rules.
     */
    public List<ItemStack> aggregatedInventory() {
        List<ItemStack> merged = new ArrayList<>();
        for (BlockPos supplyPos : supplyEndpoints) {
            IItemHandler inventory = inventoryAt(supplyPos);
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
                    if (ItemStack.isSameItemSameTags(existing, stack)) {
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
        BlockEntity be = level.getBlockEntity(pos);
        return be == null ? null : be.getCapability(ForgeCapabilities.ENERGY, sideFacingPipe).resolve().orElse(null);
    }

    /**
     * BFS over the pipe graph only — a request/supply pipe's own inventory-facing direction is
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

    /** Hands a physical stack off to the manager to carry visibly along {@code path} to {@code destinationPipePos}. */
    public void beginTransit(List<BlockPos> path, ItemStack stack, BlockPos destinationPipePos) {
        manager.beginTransit(path, stack, destinationPipePos);
    }

    /** @see LogisticsNetworkManager#countInFlightTo */
    public int countInFlightTo(BlockPos destinationPipePos, ItemStack template) {
        return manager.countInFlightTo(destinationPipePos, template);
    }

    void addPipe(BlockPos pos, Set<Direction> linkedDirections) {
        connections.put(pos, linkedDirections);
    }

    void addRequestEndpoint(BlockPos pos) {
        requestEndpoints.add(pos);
    }

    void addSupplyEndpoint(BlockPos pos) {
        supplyEndpoints.add(pos);
    }

    void addDefaultEndpoint(BlockPos pos) {
        defaultEndpoints.add(pos);
    }

    void addPowerSource(BlockPos pos, Direction sideFacingPipe) {
        powerSources.put(pos, sideFacingPipe);
    }
}
