package net.okkara.logicraft.blockentity.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.controller.PowerControllerBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.menu.PowerControllerMenu;
import net.okkara.logicraft.network.ControllerRequestsPacket;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Block entity of the Power Controller: the network's energy buffer. It receives RF from
 * outside, tracks the network's requests and hands out its GUI.
 */
public class PowerControllerBlockEntity extends BlockEntity implements MenuProvider {

    private static final int CAPACITY = 8_000;
    private static final int MAX_TRANSFER = 500;
    private static final int DEBUG_LOG_INTERVAL_TICKS = 20;
    private static final int STORAGE_SCAN_INTERVAL_TICKS = 20;
    private static final int REQUESTS_SNAPSHOT_INTERVAL_TICKS = 10;

    private final ControllerEnergyStorage energyStorage = new ControllerEnergyStorage(CAPACITY, MAX_TRANSFER);
    private int debugLogCooldown;
    private int storageScanCooldown;
    private int requestsSnapshotCooldown;
    private int freeStorage;
    private int totalStorage;

    public PowerControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POWER_CONTROLLER.get(), pos, state);
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }

        pullFromNeighbors();

        int chargeLevel = Math.min(PowerControllerBlock.MAX_CHARGE,
                energyStorage.getEnergyStored() * PowerControllerBlock.MAX_CHARGE / CAPACITY);
        BlockState state = getBlockState();
        if (state.getValue(PowerControllerBlock.CHARGE) != chargeLevel) {
            level.setBlockAndUpdate(worldPosition, state.setValue(PowerControllerBlock.CHARGE, chargeLevel));
        }

        if (--storageScanCooldown <= 0) {
            storageScanCooldown = STORAGE_SCAN_INTERVAL_TICKS;
            recomputeStorageStats();
        }

        if (--requestsSnapshotCooldown <= 0) {
            requestsSnapshotCooldown = REQUESTS_SNAPSHOT_INTERVAL_TICKS;
            broadcastRequestsSnapshot();
        }

        if (--debugLogCooldown <= 0) {
            debugLogCooldown = DEBUG_LOG_INTERVAL_TICKS;
            LogiCraftMod.LOGGER.debug("Power Controller at {}: {}/{} RF buffered",
                    getBlockPos(), energyStorage.getEnergyStored(), CAPACITY);
        }
    }

    /**
     * How much item-storage room the network(s) this Controller feeds power into currently have
     * free, and how much they have in total — shown as a gauge in this block's own GUI. Scanned
     * only every {@link #STORAGE_SCAN_INTERVAL_TICKS} ticks (it walks every pipe and attached
     * inventory in the network) rather than on every read, the same throttling every other
     * periodic network snapshot in this mod already uses.
     */
    private void recomputeStorageStats() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        Set<LogisticsNetwork> touchedNetworks = touchedNetworks();
        int free = 0;
        int total = 0;
        for (LogisticsNetwork network : touchedNetworks) {
            LogisticsNetwork.StorageStats stats = network.storageStats();
            free += stats.freeSlotsWorth();
            total += stats.totalSlotsWorth();
        }
        freeStorage = free;
        totalStorage = total;

        int storageLevel = total <= 0 ? 0 : Math.min(PowerControllerBlock.MAX_CHARGE, free * PowerControllerBlock.MAX_CHARGE / total);
        BlockState state = getBlockState();
        if (state.getValue(PowerControllerBlock.STORAGE_LEVEL) != storageLevel) {
            level.setBlockAndUpdate(worldPosition, state.setValue(PowerControllerBlock.STORAGE_LEVEL, storageLevel));
        }
    }

    public int freeStorage() {
        return freeStorage;
    }

    public int totalStorage() {
        return totalStorage;
    }

    /** Every {@link LogisticsNetwork} reachable from one of this Controller's 6 faces — shared by the storage gauge and the requests view. */
    private Set<LogisticsNetwork> touchedNetworks() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return Set.of();
        }
        Set<LogisticsNetwork> touched = new HashSet<>();
        for (Direction dir : Direction.values()) {
            if (level.getBlockState(worldPosition.relative(dir)).getBlock() instanceof PipeBlock) {
                LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition.relative(dir));
                if (network != null) {
                    touched.add(network);
                }
            }
        }
        return touched;
    }

    /** Pushes a fresh in-flight-transits/pending-requests snapshot to every player currently viewing this Controller's own menu. */
    private void broadcastRequestsSnapshot() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        for (ServerPlayer player : serverLevel.players()) {
            if (player.containerMenu instanceof PowerControllerMenu menu && worldPosition.equals(menu.controllerPos())) {
                pushRequestsSnapshot(player);
            }
        }
    }

    /** @see #broadcastRequestsSnapshot */
    public void pushRequestsSnapshot(ServerPlayer player) {
        List<TransitInfo> transits = new ArrayList<>();
        List<PendingRequestInfo> pendingRequests = new ArrayList<>();
        for (LogisticsNetwork network : touchedNetworks()) {
            transits.addAll(network.activeTransits());
            pendingRequests.addAll(network.pendingRequests());
        }
        PacketDistributor.sendToPlayer(player, new ControllerRequestsPacket(transits, pendingRequests));
    }

    /** Cancels one specific transit, wherever among this Controller's touched networks it happens to be. */
    public boolean cancelTransit(long transitId) {
        for (LogisticsNetwork network : touchedNetworks()) {
            if (network.cancelTransit(transitId)) {
                return true;
            }
        }
        return false;
    }

    /** Clears one specific Withdraw pipe's standing want. */
    public void cancelPendingWant(BlockPos withdrawPipePos) {
        for (LogisticsNetwork network : touchedNetworks()) {
            network.cancelPendingWant(withdrawPipePos);
        }
    }

    /** The requests view's "reset everything" action, across every network this Controller touches. */
    public void resetAllRequests() {
        for (LogisticsNetwork network : touchedNetworks()) {
            network.resetAllRequests();
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.power_controller");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PowerControllerMenu(containerId, playerInventory, this);
    }

    /**
     * Actively pulls RF from whatever is touching any of its 6 faces (a Dynamo, another mod's
     * generator, anything exposing Forge Energy) — the Controller is the network's required power
     * hub, so it has to go get the power itself rather than waiting for something to push it in.
     */
    private void pullFromNeighbors() {
        for (Direction dir : Direction.values()) {
            int roomLeft = energyStorage.receiveEnergy(MAX_TRANSFER, true);
            if (roomLeft <= 0) {
                return;
            }
            IEnergyStorage neighborEnergy = level.getCapability(Capabilities.EnergyStorage.BLOCK, worldPosition.relative(dir), dir.getOpposite());
            if (neighborEnergy == null) {
                continue;
            }
            int simulated = neighborEnergy.extractEnergy(roomLeft, true);
            if (simulated <= 0) {
                continue;
            }
            int extracted = neighborEnergy.extractEnergy(simulated, false);
            if (extracted > 0) {
                energyStorage.receiveEnergy(extracted, false);
            }
        }
    }

    public int getEnergyStored() {
        return energyStorage.getEnergyStored();
    }

    public int getCapacity() {
        return CAPACITY;
    }

    /** Exposed on every side — the capability provider registered for this block entity type reaches this directly. */
    public IEnergyStorage energyStorage() {
        return energyStorage;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energyStorage.getEnergyStored());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energyStorage.setEnergy(tag.getInt("Energy"));
    }

    /** Adds a direct setter so loading saved NBT isn't limited by the capability's per-tick transfer cap. */
    private static final class ControllerEnergyStorage extends EnergyStorage {
        ControllerEnergyStorage(int capacity, int maxTransfer) {
            super(capacity, maxTransfer, maxTransfer);
        }

        void setEnergy(int amount) {
            energy = Math.max(0, Math.min(capacity, amount));
        }
    }
}
