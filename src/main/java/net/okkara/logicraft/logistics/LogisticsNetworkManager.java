package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.registry.ModEntityTypes;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owns every {@link LogisticsNetwork} (connected component of pipes) in one {@link ServerLevel}.
 * The graph is derived state: rebuilt/patched from the actual placed blocks whenever topology
 * changes, never trusted from saved NBT — so {@link #save} is a cheap no-op, the same way vanilla
 * never persists redstone-wire or fence connectivity either.
 */
public final class LogisticsNetworkManager extends SavedData {

    private static final String DATA_NAME = "logicraft_logistics_networks";

    private final ServerLevel level;
    private final Map<UUID, LogisticsNetwork> networks = new HashMap<>();
    private final Map<BlockPos, UUID> nodeNetwork = new HashMap<>();
    private final List<PipeItemTransit> transits = new ArrayList<>();

    private LogisticsNetworkManager(ServerLevel level) {
        this.level = level;
    }

    public static LogisticsNetworkManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(() -> new LogisticsNetworkManager(level), (tag, registries) -> new LogisticsNetworkManager(level)),
                DATA_NAME);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return tag;
    }

    @Nullable
    public LogisticsNetwork networkAt(BlockPos pos) {
        UUID id = nodeNetwork.get(pos);
        return id == null ? null : networks.get(id);
    }

    public void onPipeAdded(BlockPos pos) {
        rebuildAround(pos);
    }

    public void onPipeRemoved(BlockPos pos) {
        dropNetworkAt(pos);
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.relative(dir);
            if (level.getBlockState(neighbor).getBlock() instanceof PipeBlock) {
                rebuildAround(neighbor);
            }
        }
    }

    public void onTopologyChanged(BlockPos pos) {
        rebuildAround(pos);
    }

    /** Spawns the visible carrier for one pipe item transfer and starts tracking its progress. */
    public void beginTransit(List<BlockPos> path, ItemStack stack, BlockPos destinationPipePos, boolean terminal) {
        if (path.size() < 2) {
            return;
        }
        Vec3 start = PipeItemTransit.anchorPosition(path.get(0));
        PipeItemEntity entity = new PipeItemEntity(ModEntityTypes.PIPE_ITEM.get(), level);
        entity.setPos(start.x, start.y, start.z);
        entity.setItem(stack);
        entity.setNoGravity(true);
        entity.noPhysics = true;
        entity.setUnlimitedLifetime();
        entity.setNeverPickUp();
        entity.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(entity);
        PipeItemTransit transit = new PipeItemTransit(entity, path, destinationPipePos, terminal);
        entity.attach(transit);
        transits.add(transit);
    }

    /** Re-registers a carrier loaded from disk with the trip it was saved on; false if the saved trip is unusable. */
    boolean resumeTransit(PipeItemEntity entity, CompoundTag tag) {
        PipeItemTransit transit = PipeItemTransit.restore(entity, tag);
        entity.attach(transit);
        transits.add(transit);
        return true;
    }

    /** How often, in ticks, every pipe with a standing order tries to pull the rest of it out of the network's stock. */
    private static final int ORDER_PULL_INTERVAL_TICKS = 5;

    /** Lets every pipe with a standing order keep pulling it from stock; called once per level per server tick. */
    public void tickOrders() {
        if (level.getGameTime() % ORDER_PULL_INTERVAL_TICKS != 0) {
            return;
        }
        for (LogisticsNetwork network : List.copyOf(networks.values())) {
            for (BlockPos pos : network.orderTargets()) {
                if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                    pipe.tickPendingWant(network);
                }
            }
        }
    }

    /** Advances every in-flight transit by one tick; called once per level per server tick. */
    public void tickTransits() {
        transits.removeIf(transit -> transit.tick(level));
    }

    /**
     * How much of {@code template}'s item is already committed to a transit heading for {@code
     * destinationPipePos} but hasn't arrived yet — subtracted from a supply pipe's deficit so a
     * pull already in flight isn't double-counted and re-requested again before it lands.
     */
    public int countInFlightTo(BlockPos destinationPipePos, ItemStack template) {
        int count = 0;
        for (PipeItemTransit transit : transits) {
            ItemStack carried = transit.currentItem();
            if (transit.destinationPipePos().equals(destinationPipePos)
                    && ItemStack.isSameItemSameComponents(carried, template)) {
                count += carried.getCount();
            }
        }
        return count;
    }

    /** Every in-flight transit with either endpoint inside {@code network} — the Power Controller's requests view. */
    List<TransitInfo> transitsTouching(LogisticsNetwork network) {
        List<TransitInfo> result = new ArrayList<>();
        for (PipeItemTransit transit : transits) {
            if (network.pipePositions().contains(transit.sourcePipePos()) || network.pipePositions().contains(transit.destinationPipePos())) {
                result.add(new TransitInfo(transit.id(), transit.sourcePipePos(), transit.destinationPipePos(),
                        transit.currentItem().copy(), transit.isReturning(), transit.progress(network), transit.totalHops()));
            }
        }
        return result;
    }

    /** Cancels and drops one specific transit by {@link TransitInfo#id}; true if it was still in flight. */
    boolean cancelTransit(long transitId) {
        for (int i = 0; i < transits.size(); i++) {
            PipeItemTransit transit = transits.get(i);
            if (transit.id() == transitId) {
                transit.cancelAndDrop(level);
                transits.remove(i);
                return true;
            }
        }
        return false;
    }

    /** Sends every transit still heading for {@code destination} back to its source, so nothing more arrives there. */
    int recallTransitsTo(BlockPos destination) {
        int recalled = 0;
        for (PipeItemTransit transit : transits) {
            if (!transit.isReturning() && transit.destinationPipePos().equals(destination)) {
                transit.recall();
                recalled++;
            }
        }
        return recalled;
    }

    /** Cancels and drops every transit touching {@code network} — the "reset everything" action. */
    void cancelTransitsTouching(LogisticsNetwork network) {
        transits.removeIf(transit -> {
            boolean touches = network.pipePositions().contains(transit.sourcePipePos())
                    || network.pipePositions().contains(transit.destinationPipePos());
            if (touches) {
                transit.cancelAndDrop(level);
            }
            return touches;
        });
    }

    private void dropNetworkAt(BlockPos pos) {
        UUID id = nodeNetwork.remove(pos);
        if (id == null) {
            return;
        }
        LogisticsNetwork network = networks.remove(id);
        if (network != null) {
            for (BlockPos p : network.pipePositions()) {
                nodeNetwork.remove(p);
            }
        }
    }

    private void rebuildAround(BlockPos start) {
        if (!(level.getBlockState(start).getBlock() instanceof PipeBlock)) {
            dropNetworkAt(start);
            return;
        }

        Set<BlockPos> toDrop = new HashSet<>();
        toDrop.add(start);
        for (Direction dir : Direction.values()) {
            toDrop.add(start.relative(dir));
        }
        for (BlockPos pos : toDrop) {
            dropNetworkAt(pos);
        }

        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            if (!(level.getBlockState(current).getBlock() instanceof PipeBlock)) {
                continue;
            }
            BlockState currentState = level.getBlockState(current);
            for (Direction dir : Direction.values()) {
                if (!currentState.getValue(PipeBlock.propertyFor(dir))) {
                    continue;
                }
                BlockPos next = current.relative(dir);
                if (!visited.contains(next) && level.getBlockState(next).getBlock() instanceof PipeBlock) {
                    visited.add(next);
                    queue.add(next);
                }
            }
        }

        UUID id = UUID.randomUUID();
        LogisticsNetwork network = new LogisticsNetwork(id, level, this);
        for (BlockPos pipePos : visited) {
            BlockState state = level.getBlockState(pipePos);
            Set<Direction> linked = EnumSet.noneOf(Direction.class);
            for (Direction dir : Direction.values()) {
                if (state.getValue(PipeBlock.propertyFor(dir))) {
                    linked.add(dir);
                }
            }
            if (level.getBlockEntity(pipePos) instanceof PipeBlockEntity pipeBE) {
                // Independent ifs, not else-if: a Modular Pipe can hold modules for more than one
                // role at once, so it may legitimately register as several endpoint kinds together.
                if (pipeBE.actsAsSupplyEndpoint()) {
                    network.addSupplyEndpoint(pipePos);
                }
                if (pipeBE.actsAsProviderEndpoint()) {
                    network.addProviderEndpoint(pipePos);
                }
                if (pipeBE.actsAsFluidProviderEndpoint()) {
                    network.addFluidProviderEndpoint(pipePos);
                }
                if (pipeBE.actsAsBasicEndpoint()) {
                    network.addBasicEndpoint(pipePos);
                }
                if (!pipeBE.pendingWant().isEmpty()) {
                    network.setOrderTarget(pipePos, true);
                }
            }
            network.addPipe(pipePos, linked);
            nodeNetwork.put(pipePos, id);

            // A Power Controller is required to power a network — but only a Provider pipe may feed
            // it in, same as items; Connection and Supply pipes never satisfy
            // supportsControllerAttachment() so canLinkTowards never renders an arm toward one, and
            // this scan skips them here too. A bare generator touching a pipe directly does NOT
            // count either way — generators feed a Controller by sitting next to the Controller
            // itself (it actively pulls, see PowerControllerBlockEntity#tick), not by touching a
            // pipe directly.
            if (state.getBlock() instanceof PipeBlock pipeBlock && pipeBlock.attachesControllerAt(level, pipePos)) {
                Direction controllerSide = null;
                PipeBlock.Socket powerSocket = PipeBlock.Socket.NONE;
                boolean powerSocketExtended = false;
                for (Direction dir : Direction.values()) {
                    BlockPos neighborPos = pipePos.relative(dir);
                    if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
                        continue;
                    }
                    if (level.getBlockEntity(neighborPos) instanceof PowerControllerBlockEntity) {
                        network.addPowerSource(neighborPos, dir.getOpposite());
                        controllerSide = dir;
                        powerSocket = PipeBlock.Socket.fromDirection(dir);
                        powerSocketExtended = PipeBlock.neighborIsInset(level, neighborPos, dir.getOpposite());
                    }
                }
                if (!state.hasProperty(PipeBlock.POWER_SOCKET)) {
                    // A Modular Pipe keeps its power side on the block entity instead of in the blockstate.
                    if (level.getBlockEntity(pipePos) instanceof ModularPipeBlockEntity modular) {
                        modular.setPowerSide(level, controllerSide);
                    }
                } else if (state.getValue(PipeBlock.POWER_SOCKET) != powerSocket
                        || state.getValue(PipeBlock.POWER_SOCKET_EXTENDED) != powerSocketExtended) {
                    level.setBlockAndUpdate(pipePos, level.getBlockState(pipePos)
                            .setValue(PipeBlock.POWER_SOCKET, powerSocket)
                            .setValue(PipeBlock.POWER_SOCKET_EXTENDED, powerSocketExtended));
                }
            }
        }
        network.computePowerPropagation();
        networks.put(id, network);
    }
}
