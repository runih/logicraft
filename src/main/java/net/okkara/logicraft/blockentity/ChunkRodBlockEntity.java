package net.okkara.logicraft.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.chunk.ChunkRodLoading;
import net.okkara.logicraft.item.LinkAccess;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.logistics.DimensionLinks;
import net.okkara.logicraft.profiling.ChunkProfiler;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Remembers how the {@link net.okkara.logicraft.block.ChunkRodBlock} is displayed and, on the server, the facts about its chunk
 * that a client can't work out by itself. The position, region and biome are left for the renderer to compute.
 */
public class ChunkRodBlockEntity extends BlockEntity {

    public static final int MODE_FULL = 0;
    public static final int MODE_BORDERS = 1;
    public static final int MODE_OFF = 2;
    public static final int MODES = 3;
    /** A plain rod, a player's master in the dimension link, or a satellite that joined a master with one of its cards. */
    public static final int ROLE_OFF = 0;
    public static final int ROLE_MASTER = 1;
    public static final int ROLE_SATELLITE = 2;
    public static final int ENERGY_CAPACITY = 20_000;
    /** RF per second a rod draws while it has a role, to keep the link up. */
    public static final int IDLE_DRAIN = 80;
    /** How many one-second load samples the client keeps for the graph. */
    public static final int HISTORY = 60;

    private static final int REFRESH_TICKS = 20;
    private static final String MODE_KEY = "Mode";
    private static final String SIDE_KEY = "Side";
    private static final String LOADING_KEY = "Loading";
    private static final String FORCED_KEY = "Forced";
    private static final String SLIME_KEY = "Slime";
    private static final String ENTITIES_KEY = "Entities";
    private static final String TILES_KEY = "Tiles";
    private static final String LOAD_KEY = "Load";
    private static final String TOP_KEY = "Top";

    private final LinkAccess linkAccess = new LinkAccess();
    private int role = ROLE_OFF;
    private final RodEnergy energy = new RodEnergy();
    private final ItemStackHandler keySlot = new ItemStackHandler(1) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            ItemStack card = getStackInSlot(0);
            if (role == ROLE_MASTER && level != null && card.getItem() instanceof RemoteKeyCardItem && RemoteLink.get(card) == null) {
                RemoteLink.stamp(card, linkAccess.id(), GlobalPos.of(level.dimension(), worldPosition));
            }
            setChanged();
        }
    };
    private int mode = MODE_FULL;
    private int panelSide;
    private boolean forced;
    /** -1 when the dimension has no slime chunks. */
    private int slime = -1;
    private int entities;
    private int tiles;
    private double loadMs;
    private final float[] history = new float[HISTORY];
    private int historySize;
    private List<ChunkProfiler.Entry> top = List.of();

    /** Game time at which the border animation started on this client, or NaN when it should start afresh. */
    private float clientRevealStart = Float.NaN;
    /** Whether a redstone signal is keeping the chunk loaded. */
    private boolean loading;
    /** Game time at which the current wake-up pulse series began on this client, or NaN while not loading. */
    private float clientWakeStart = Float.NaN;

    public ChunkRodBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHUNK_ROD.get(), pos, state);
    }

    public int mode() {
        return mode;
    }

    public LinkAccess linkAccess() {
        return linkAccess;
    }

    public int role() {
        return role;
    }

    /** Only changes while the card slot is empty, so a card never sits in a rod of the wrong role. */
    public boolean setRole(int newRole) {
        if (newRole < ROLE_OFF || newRole > ROLE_SATELLITE || !keySlot.getStackInSlot(0).isEmpty()) {
            return false;
        }
        role = newRole;
        setChanged();
        return true;
    }

    public ItemStackHandler keySlot() {
        return keySlot;
    }

    public int energy() {
        return energy.getEnergyStored();
    }

    public IEnergyStorage energyStorage() {
        return energy;
    }

    public int drawEnergy(int amount) {
        int taken = energy.take(amount);
        if (taken > 0) {
            setChanged();
        }
        return taken;
    }

    /** Whether the rod has a role and RF, which is what the dimension link needs from it. */
    public boolean online() {
        return role != ROLE_OFF && energy.getEnergyStored() > 0;
    }

    /** The master this rod belongs to: its own key for a master, the key on its card for a satellite. */
    @Nullable
    public java.util.UUID networkId() {
        if (role == ROLE_MASTER) {
            return linkAccess.id();
        }
        RemoteLink.Link link = role == ROLE_SATELLITE ? RemoteLink.get(keySlot.getStackInSlot(0)) : null;
        return link == null ? null : link.id();
    }

    /** Swaps the master's key and re-stamps its card, so the satellites set up with the old one are cut off. */
    public void regenerateKey() {
        linkAccess.regenerate();
        ItemStack card = keySlot.getStackInSlot(0);
        if (role == ROLE_MASTER && level != null && !card.isEmpty()) {
            RemoteLink.stamp(card, linkAccess.id(), GlobalPos.of(level.dimension(), worldPosition));
        }
        setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) {
            DimensionLinks.register(this);
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        DimensionLinks.unregister(this);
    }

    private final class RodEnergy extends EnergyStorage {
        RodEnergy() {
            super(ENERGY_CAPACITY, 2_000, 0);
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int accepted = super.receiveEnergy(toReceive, simulate);
            if (accepted > 0 && !simulate) {
                setChanged();
            }
            return accepted;
        }

        int take(int amount) {
            int taken = Math.min(amount, energy);
            energy -= taken;
            return taken;
        }

        void set(int value) {
            energy = Math.max(0, Math.min(capacity, value));
        }
    }

    public boolean forced() {
        return forced;
    }

    public int slime() {
        return slime;
    }

    public int entities() {
        return entities;
    }

    public int tiles() {
        return tiles;
    }

    /** Average milliseconds per tick that everything in the chunk took over the last second. */
    public double loadMs() {
        return loadMs;
    }

    /** The recent load samples, oldest first. */
    public float[] history() {
        return java.util.Arrays.copyOfRange(history, HISTORY - historySize, HISTORY);
    }

    public List<ChunkProfiler.Entry> top() {
        return top;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        DimensionLinks.unregister(this);
        if (level != null && !level.isClientSide) {
            ChunkProfiler.unwatch(level, chunkPos());
        }
    }

    public ChunkPos chunkPos() {
        return new ChunkPos(worldPosition);
    }

    public float clientRevealStart() {
        return clientRevealStart;
    }

    public void setClientRevealStart(float start) {
        clientRevealStart = start;
    }

    public boolean loading() {
        return loading;
    }

    public float clientWakeStart() {
        return clientWakeStart;
    }

    public void setClientWakeStart(float start) {
        clientWakeStart = start;
    }

    public void cycleMode() {
        mode = (mode + 1) % MODES;
        setChanged();
        syncToClients();
    }

    /** Which border the info panel is written on: 0 north, 1 east, 2 south, 3 west. */
    public int panelSide() {
        return panelSide;
    }

    public void cyclePanelSide() {
        panelSide = (panelSide + 1) % 4;
        setChanged();
        syncToClients();
    }

    /** A redstone signal force-loads the rod's chunk; it is released again when the signal drops. */
    public void updateForceLoading() {
        if (level instanceof ServerLevel serverLevel) {
            boolean powered = serverLevel.hasNeighborSignal(worldPosition);
            ChunkRodLoading.set(serverLevel, worldPosition, powered);
            if (powered != loading) {
                loading = powered;
                syncToClients();
            }
        }
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel) || serverLevel.getGameTime() % REFRESH_TICKS != 0) {
            return;
        }
        updateForceLoading();
        if (role != ROLE_OFF && energy.take(IDLE_DRAIN) > 0) {
            setChanged();
        }
        ChunkPos chunk = chunkPos();
        if (mode == MODE_OFF) {
            ChunkProfiler.unwatch(serverLevel, chunk);
            return;
        }
        ChunkProfiler.watch(serverLevel, chunk);
        ChunkProfiler.Report report = ChunkProfiler.drain(serverLevel, chunk);
        loadMs = report.totalMs();
        top = report.top();
        boolean newForced = serverLevel.getForcedChunks().contains(chunk.toLong());
        int newSlime = serverLevel.dimension() == Level.OVERWORLD ? (isSlimeChunk(serverLevel.getSeed(), chunk) ? 1 : 0) : -1;
        AABB bounds = new AABB(chunk.getMinBlockX(), serverLevel.getMinBuildHeight(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, serverLevel.getMaxBuildHeight(), chunk.getMaxBlockZ() + 1);
        int newEntities = serverLevel.getEntities((net.minecraft.world.entity.Entity) null, bounds, entity -> !(entity instanceof Player)).size();
        int newTiles = serverLevel.getChunk(chunk.x, chunk.z).getBlockEntities().size();
        forced = newForced;
        slime = newSlime;
        entities = newEntities;
        tiles = newTiles;
        syncToClients();
    }

    public static boolean isSlimeChunk(long seed, ChunkPos chunk) {
        return WorldgenRandom.seedSlimeChunk(chunk.x, chunk.z, seed, 987234911L).nextInt(10) == 0;
    }

    private void syncToClients() {
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(MODE_KEY, mode);
        tag.putInt(SIDE_KEY, panelSide);
        tag.putInt("Role", role);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.put("Card", keySlot.serializeNBT(registries));
        linkAccess.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mode = Math.floorMod(tag.getInt(MODE_KEY), MODES);
        panelSide = Math.floorMod(tag.getInt(SIDE_KEY), 4);
        role = Math.floorMod(tag.getInt("Role"), ROLE_SATELLITE + 1);
        energy.set(tag.getInt("Energy"));
        if (tag.contains("Card")) {
            keySlot.deserializeNBT(registries, tag.getCompound("Card"));
        }
        linkAccess.load(tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(MODE_KEY, mode);
        tag.putInt(SIDE_KEY, panelSide);
        tag.putBoolean(LOADING_KEY, loading);
        tag.putBoolean(FORCED_KEY, forced);
        tag.putInt(SLIME_KEY, slime);
        tag.putInt(ENTITIES_KEY, entities);
        tag.putInt(TILES_KEY, tiles);
        tag.putDouble(LOAD_KEY, loadMs);
        ListTag list = new ListTag();
        for (ChunkProfiler.Entry entry : top) {
            CompoundTag item = new CompoundTag();
            item.putString("Id", entry.id());
            item.putBoolean("Block", entry.blockEntity());
            item.putDouble("Ms", entry.ms());
            item.putInt("Count", entry.count());
            list.add(item);
        }
        tag.put(TOP_KEY, list);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        int newMode = tag.getInt(MODE_KEY);
        if (newMode != mode) {
            clientRevealStart = Float.NaN;
        }
        mode = newMode;
        loading = tag.getBoolean(LOADING_KEY);
        if (!loading) {
            clientWakeStart = Float.NaN;
        }
        panelSide = Math.floorMod(tag.getInt(SIDE_KEY), 4);
        forced = tag.getBoolean(FORCED_KEY);
        slime = tag.getInt(SLIME_KEY);
        entities = tag.getInt(ENTITIES_KEY);
        tiles = tag.getInt(TILES_KEY);
        loadMs = tag.getDouble(LOAD_KEY);
        System.arraycopy(history, 1, history, 0, HISTORY - 1);
        history[HISTORY - 1] = (float) loadMs;
        historySize = Math.min(HISTORY, historySize + 1);
        List<ChunkProfiler.Entry> entries = new ArrayList<>();
        for (Tag raw : tag.getList(TOP_KEY, Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag) raw;
            entries.add(new ChunkProfiler.Entry(item.getString("Id"), item.getBoolean("Block"), item.getDouble("Ms"), item.getInt("Count")));
        }
        top = entries;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }
}
