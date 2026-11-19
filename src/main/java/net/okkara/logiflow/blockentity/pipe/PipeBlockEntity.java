package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.okkara.logiflow.block.pipe.PipeBlock;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;

import javax.annotation.Nullable;

/** Shared base for every pipe block entity: tracks which single side (if any) has an attached inventory. */
public abstract class PipeBlockEntity extends BlockEntity {

    /** Priority wraps within [0, PRIORITY_RANGE) — higher is preferred wherever multiple same-type pipes compete. */
    public static final int PRIORITY_RANGE = 10;

    @Nullable
    private Direction inventorySide;
    private int priority;

    protected PipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Higher values are preferred wherever multiple pipes of the same type compete for the same job — see {@link #cyclePriority()}. */
    public int priority() {
        return priority;
    }

    /** Advances priority by one, wrapping back to 0 past {@link #PRIORITY_RANGE} — 1, and returns the new value. */
    public int cyclePriority() {
        priority = (priority + 1) % PRIORITY_RANGE;
        setChanged();
        return priority;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Priority", priority);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        priority = tag.getInt("Priority");
    }

    @Nullable
    public Direction inventorySide() {
        return inventorySide;
    }

    /** The inventory this pipe is attached to, if any. */
    @Nullable
    public IItemHandler currentInventory() {
        if (level == null || inventorySide == null) {
            return null;
        }
        BlockPos neighborPos = worldPosition.relative(inventorySide);
        var neighborBE = level.getBlockEntity(neighborPos);
        if (neighborBE == null) {
            return null;
        }
        return neighborBE.getCapability(ForgeCapabilities.ITEM_HANDLER, inventorySide.getOpposite()).resolve().orElse(null);
    }

    /**
     * Re-registers this pipe into the (derived, never-persisted) network graph if it's fallen out
     * of it — the only way that happens short of the pipe actually being removed is a fresh
     * {@link LogisticsNetworkManager} starting empty after a world/chunk reload, since nothing
     * re-fires the placement event for blocks that were already sitting in the world. Call once per
     * tick from every concrete pipe type so the network self-heals instead of staying empty forever.
     */
    protected void ensureNetworkMembership() {
        if (level instanceof ServerLevel serverLevel
                && LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition) == null) {
            LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
        }
    }

    /** Re-picks the attachment side if the current one is no longer valid, preferring to keep a still-valid one. */
    public void recomputeInventoryAttachment() {
        if (level == null || !(getBlockState().getBlock() instanceof PipeBlock pipeBlock) || !pipeBlock.supportsInventoryAttachment()) {
            return;
        }
        if (inventorySide != null && hasInventory(inventorySide)) {
            return;
        }
        Direction found = null;
        for (Direction dir : Direction.values()) {
            if (hasInventory(dir)) {
                found = dir;
                break;
            }
        }
        if (found != inventorySide) {
            inventorySide = found;
            BlockState state = getBlockState();
            PipeBlock.Socket socket = PipeBlock.Socket.fromDirection(found);
            boolean extended = found != null && PipeBlock.neighborIsInset(level, worldPosition.relative(found), found.getOpposite());
            if (state.getValue(PipeBlock.SOCKET) != socket || state.getValue(PipeBlock.SOCKET_EXTENDED) != extended) {
                level.setBlockAndUpdate(worldPosition, state.setValue(PipeBlock.SOCKET, socket).setValue(PipeBlock.SOCKET_EXTENDED, extended));
            }
            if (level instanceof ServerLevel serverLevel) {
                LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
            }
        }
    }

    /**
     * Updates the shared {@link PipeBlock#CONNECTION_STATUS} indicator (0 = not attached to an
     * inventory, 1 = attached but unpowered, 2 = attached and powered) from current network state.
     * Used by Request/Supply (and, later, Modular) pipes — not Connection pipes, which have no
     * inventory attachment to be "disconnected" from.
     */
    protected void updateConnectionStatus() {
        if (level == null) {
            return;
        }
        int status;
        if (currentInventory() == null) {
            status = 0;
        } else {
            LogisticsNetwork network = level instanceof ServerLevel serverLevel
                    ? LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition)
                    : null;
            status = (network != null && network.hasPowerAt(worldPosition)) ? 2 : 1;
        }

        BlockState state = getBlockState();
        if (state.getValue(PipeBlock.CONNECTION_STATUS) != status) {
            level.setBlockAndUpdate(worldPosition, state.setValue(PipeBlock.CONNECTION_STATUS, status));
        }
    }

    /** Whether the neighbor on {@code dir} exposes an item handler capability — never another pipe. */
    protected boolean hasInventory(Direction dir) {
        if (level == null) {
            return false;
        }
        BlockPos neighborPos = worldPosition.relative(dir);
        if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
            return false;
        }
        var neighborBE = level.getBlockEntity(neighborPos);
        return neighborBE != null && neighborBE.getCapability(ForgeCapabilities.ITEM_HANDLER, dir.getOpposite()).isPresent();
    }
}
