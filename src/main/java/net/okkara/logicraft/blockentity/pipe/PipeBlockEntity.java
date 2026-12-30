package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.item.FacadeMode;
import net.okkara.logicraft.item.FacadeSocket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.block.pipe.ConnectionPipeBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.logistics.RouteEntry;
import net.okkara.logicraft.menu.PipeInfoCapableMenu;
import net.okkara.logicraft.registry.ModItems;
import net.okkara.logicraft.network.PipeInfoPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shared base for every pipe block entity: tracks which single side (if any) has an attached inventory. */
public abstract class PipeBlockEntity extends BlockEntity {

    /** Priority wraps within [0, PRIORITY_RANGE) — higher is preferred wherever multiple same-type pipes compete. */
    public static final int PRIORITY_RANGE = 10;

    private static final int INFO_SNAPSHOT_INTERVAL_TICKS = 10;

    @Nullable
    protected Direction inventorySide;
    /**
     * Whether {@link #inventorySide}'s neighbor is inset (a chest, a hopper, ...), so the client
     * knows to draw the gap-bridging socket connector instead of the flush one. Synced as a plain
     * field rather than a blockstate property — see {@link net.okkara.logicraft.block.pipe.PipeBlock#SOCKET}.
     * {@code protected} so {@link ProviderPipeBlockEntity}'s own multi-side override can set it too
     * (purely for facade rendering — its real attachment side set is {@code inventorySides}).
     */
    protected boolean socketExtended;
    /**
     * 0 = not attached to an inventory, 1 = attached but the network has no power, 2 = attached and
     * powered — see {@link #updateConnectionStatus()}. Synced as a plain field rather than a
     * blockstate property, for the same reason as {@link #socketExtended}.
     */
    protected int connectionStatus;
    private int priority;
    private int itemsRouted;
    private int infoSnapshotCooldown;
    protected boolean powerUpgraded;
    private long powerUsedAt = Long.MIN_VALUE;
    private int powerUsed;
    @Nullable
    private final Map<UUID, PowerLine> powerLines = new LinkedHashMap<>();
    /** Converters (with a paired Power module in reach) whose conductive pipes this one belongs to, route or not. */
    private final Set<UUID> powerReach = new HashSet<>();
    /** Sides with a Pipe Plug on them (bit per Direction data value): no link is made across a plugged side. */
    private int plugMask;
    /** The block each side's facade imitates (index = Direction data value), or null for no facade. */
    private final BlockState[] facades = new BlockState[6];
    private final FacadeSocket[] facadeSockets = {FacadeSocket.DEFAULT, FacadeSocket.DEFAULT, FacadeSocket.DEFAULT, FacadeSocket.DEFAULT, FacadeSocket.DEFAULT, FacadeSocket.DEFAULT};
    private final FacadeMode[] facadeModes = {FacadeMode.COVER, FacadeMode.COVER, FacadeMode.COVER, FacadeMode.COVER, FacadeMode.COVER, FacadeMode.COVER};

    /** Hopper-sized stock of ingredients for a crafter this pipe feeds, so several crafts' worth can be requested up front. */
    private final ItemStackHandler craftBuffer = new ItemStackHandler(5) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    protected PipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Higher values are preferred wherever multiple pipes of the same type compete for the same job — see {@link #adjustPriority}. */
    public int priority() {
        return priority;
    }

    /** Advances priority by one, wrapping back to 0 past {@link #PRIORITY_RANGE} — 1, and returns the new value. */
    public int cyclePriority() {
        return adjustPriority(1);
    }

    /**
     * Shifts priority by {@code delta} (positive or negative), wrapping within [0, {@link
     * #PRIORITY_RANGE}) rather than clamping — so a GUI's "-" button past 0 lands on {@code
     * PRIORITY_RANGE - 1} instead of sticking, same as "+" wrapping past the top back to 0.
     */
    public int adjustPriority(int delta) {
        priority = Math.floorMod(priority + delta, PRIORITY_RANGE);
        setChanged();
        return priority;
    }

    /** How many items have visibly travelled through this pipe in total — a learning/debugging stat, shown in its GUI. */
    public int itemsRouted() {
        return itemsRouted;
    }

    /** Called by {@link net.okkara.logicraft.logistics.PipeItemTransit} whenever a transit passes through this pipe. */
    public void recordItemsRouted(int count) {
        itemsRouted += count;
        setChanged();
    }

    /** Whether this pipe currently relays RF from a Power Converter — Modular and Connection always do, Routing only once upgraded. */
    public boolean isPowerConductor() {
        return powerUpgraded;
    }

    /**
     * Whether this pipe carries redstone signals between Redstone Links. Unlike RF this needs no upgrade:
     * Connection pipes, Routing pipes and everything built on them always do.
     */
    public boolean isSignalConductor() {
        return false;
    }

    /** Most RF per tick this pipe can pass on for converters; only Routing pipes limit it, by their Power Upgrade's tier. */
    public int powerThroughputCap() {
        return Integer.MAX_VALUE;
    }

    /**
     * RF this pipe can still pass on during {@code gameTime}. The budget is shared by every
     * converter routing through the pipe, first come first served within a tick.
     */
    public int powerRoom(long gameTime) {
        int used = powerUsedAt == gameTime ? powerUsed : 0;
        return Math.max(0, powerThroughputCap() - used);
    }

    public void usePower(int amount, long gameTime) {
        powerUsed = (powerUsedAt == gameTime ? powerUsed : 0) + amount;
        powerUsedAt = gameTime;
    }

    public boolean isPowerUpgraded() {
        return powerUpgraded;
    }

    public void setPowerUpgraded(boolean upgraded) {
        if (powerUpgraded == upgraded) {
            return;
        }
        powerUpgraded = upgraded;
        setChanged();
        syncToClients();
    }

    /**
     * One converter's conduit through this pipe: its colour index, the side its power arrives from
     * (-1 if none), the sides it leaves through and the subset of those that RF is actually moving
     * out of right now (bit per Direction data value). A pipe only carries a line for a converter that actually has a paired
     * Power module somewhere downstream.
     */
    public record PowerLine(int color, int from, int outArms, int flowArms) {
        /** Whether RF is moving through this pipe right now (on any of the arms this line leaves through). */
        public boolean flowing() {
            return flowArms != 0;
        }
    }

    /** The conduits to draw in this pipe, one per converter, in a stable order so each keeps its lane. */
    public List<PowerLine> powerLines() {
        List<PowerLine> lines = new ArrayList<>(powerLines.values());
        lines.sort(Comparator.comparingInt(PowerLine::color));
        return lines;
    }

    public boolean isPlugged(Direction dir) {
        return (plugMask & (1 << dir.get3DDataValue())) != 0;
    }

    /** Whether a Pipe Plug or a sealing facade closes {@code dir}: nothing links, flows or attaches across it. */
    public boolean blocksLink(Direction dir) {
        return isPlugged(dir) || facades[dir.get3DDataValue()] != null && facadeModes[dir.get3DDataValue()].seals();
    }

    public int plugMask() {
        return plugMask;
    }

    /** Only flips the flag and syncs it — the caller re-links the pipe afterwards (see {@code PipeBlock#refreshLinks}). */
    public void setPlugged(Direction dir, boolean plugged) {
        int bit = 1 << dir.get3DDataValue();
        int updated = plugged ? plugMask | bit : plugMask & ~bit;
        if (updated != plugMask) {
            plugMask = updated;
            setChanged();
            syncToClients();
        }
    }

    /** Drops one Pipe Plug item per plugged side when the pipe is broken. */
    public void dropPlugs(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (isPlugged(dir)) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(ModItems.PIPE_PLUG.get()));
            }
        }
    }

    @Nullable
    public BlockState facade(Direction dir) {
        return facades[dir.get3DDataValue()];
    }

    public boolean hasFacades() {
        for (BlockState facade : facades) {
            if (facade != null) {
                return true;
            }
        }
        return false;
    }

    /** True when every side carries a closed (cover) facade, so nothing of the pipe can be seen from outside. */
    public boolean isFullyCovered() {
        for (int i = 0; i < 6; i++) {
            if (facades[i] == null || facadeModes[i].hasHole()) {
                return false;
            }
        }
        return true;
    }

    public FacadeMode facadeMode(Direction dir) {
        return facadeModes[dir.get3DDataValue()];
    }

    public FacadeSocket facadeSocket(Direction dir) {
        return facadeSockets[dir.get3DDataValue()];
    }

    /** Only stores and syncs the facade — the caller re-links the pipe afterwards, since a sealing one closes the side (see {@code PipeBlock#refreshLinks}). */
    public void setFacade(Direction dir, @Nullable BlockState state, FacadeMode mode, FacadeSocket socket) {
        int i = dir.get3DDataValue();
        if (facades[i] != state || facadeModes[i] != mode || !facadeSockets[i].equals(socket)) {
            facades[i] = state;
            facadeModes[i] = mode;
            facadeSockets[i] = socket;
            setChanged();
            syncToClients();
        }
    }

    /** Drops one facade item per covered side when the pipe is broken. */
    public void dropFacades(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockState facade = facades[dir.get3DDataValue()];
            if (facade != null) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        FacadeItem.of(facade.getBlock(), 1, facadeModes[dir.get3DDataValue()], facadeSockets[dir.get3DDataValue()]));
            }
        }
    }

    /** Consecutive crafting passes with nothing to build; transient. */
    private int idleCraftPasses;

    /** Counts one more idle pass and returns how many in a row there have been; {@code false} resets it. */
    public int noteCraftIdle(boolean idle) {
        idleCraftPasses = idle ? idleCraftPasses + 1 : 0;
        return idleCraftPasses;
    }

    public ItemStackHandler craftBuffer() {
        return craftBuffer;
    }

    /** {@code crafter}'s own handler followed by {@link #craftBuffer}; hidden from supply scans unless {@code visible}. */
    protected IItemHandler withCraftBuffer(@Nullable IItemHandler crafter, boolean visible) {
        return crafter == null ? null : new CraftingIngredientView(crafter, craftBuffer, visible);
    }

    /** What this pipe pulls ingredients into for {@code craftable}: its input handler plus the buffer when it uses one. */
    public IItemHandler ingredientSink(NetworkCraftable craftable) {
        return craftable.usesPipeBuffer() ? withCraftBuffer(craftable.ingredientInputHandler(), true) : craftable.ingredientInputHandler();
    }

    public void dropCraftBuffer(Level level, BlockPos pos) {
        for (int i = 0; i < craftBuffer.getSlots(); i++) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, craftBuffer.getStackInSlot(i));
        }
    }

    /** Called by the owning Power Converter; only syncs when something actually changed. */
    public void setPowerLine(UUID link, PowerLine line) {
        if (!line.equals(powerLines.put(link, line))) {
            syncToClients();
        }
    }

    public boolean isPowerReached() {
        return !powerReach.isEmpty();
    }

    public void setPowerReached(UUID link, boolean reached) {
        if (reached ? powerReach.add(link) : powerReach.remove(link)) {
            syncToClients();
        }
    }

    public void removePowerLine(UUID link) {
        if (powerLines.remove(link) != null) {
            syncToClients();
        }
    }

    protected void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Drops whatever this pipe physically holds (modules, upgrades) when its block is broken. */
    public void dropContents(Level level, BlockPos pos) {
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Priority", priority);
        tag.putInt("ItemsRouted", itemsRouted);
        tag.putBoolean("PowerUpgraded", powerUpgraded);
        tag.putInt("Plugs", plugMask);
        CompoundTag facadeTag = new CompoundTag();
        for (Direction dir : Direction.values()) {
            BlockState facade = facades[dir.get3DDataValue()];
            if (facade != null) {
                facadeTag.putString(dir.getSerializedName(), BuiltInRegistries.BLOCK.getKey(facade.getBlock()).toString());
            }
        }
        tag.put("Facades", facadeTag);
        CompoundTag modeTag = new CompoundTag();
        for (Direction dir : Direction.values()) {
            if (facades[dir.get3DDataValue()] != null) {
                modeTag.putString(dir.getSerializedName(), facadeModes[dir.get3DDataValue()].getSerializedName());
            }
        }
        tag.put("FacadeModes", modeTag);
        CompoundTag socketTag = new CompoundTag();
        for (Direction dir : Direction.values()) {
            if (facades[dir.get3DDataValue()] != null) {
                CompoundTag entry = new CompoundTag();
                facadeSockets[dir.get3DDataValue()].save(entry);
                socketTag.put(dir.getSerializedName(), entry);
            }
        }
        tag.put("FacadeSockets", socketTag);
        if (inventorySide != null) {
            tag.putString("InventorySide", inventorySide.getSerializedName());
        }
        tag.putBoolean("SocketExtended", socketExtended);
        tag.putInt("ConnectionStatus", connectionStatus);
        tag.put("CraftBuffer", craftBuffer.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        priority = tag.getInt("Priority");
        itemsRouted = tag.getInt("ItemsRouted");
        powerUpgraded = tag.getBoolean("PowerUpgraded");
        plugMask = tag.getInt("Plugs");
        CompoundTag facadeTag = tag.getCompound("Facades");
        for (Direction dir : Direction.values()) {
            BlockState facade = null;
            ResourceLocation id = ResourceLocation.tryParse(facadeTag.getString(dir.getSerializedName()));
            if (id != null && facadeTag.contains(dir.getSerializedName())) {
                facade = BuiltInRegistries.BLOCK.getOptional(id).map(Block::defaultBlockState).filter(FacadeItem::isAllowed).orElse(null);
            }
            facades[dir.get3DDataValue()] = facade;
            facadeModes[dir.get3DDataValue()] = FacadeMode.byName(tag.getCompound("FacadeModes").getString(dir.getSerializedName()));
            facadeSockets[dir.get3DDataValue()] = FacadeSocket.load(tag.getCompound("FacadeSockets").getCompound(dir.getSerializedName()));
        }
        inventorySide = tag.contains("InventorySide") ? Direction.byName(tag.getString("InventorySide")) : null;
        socketExtended = tag.getBoolean("SocketExtended");
        connectionStatus = tag.getInt("ConnectionStatus");
        if (tag.contains("CraftBuffer")) {
            craftBuffer.deserializeNBT(registries, tag.getCompound("CraftBuffer"));
        }
        if (tag.contains("PowerReach")) {
            powerReach.clear();
            for (Tag entry : tag.getList("PowerReach", Tag.TAG_INT_ARRAY)) {
                powerReach.add(NbtUtils.loadUUID(entry));
            }
        }
        if (tag.contains("PowerLines")) {
            powerLines.clear();
            ListTag list = tag.getList("PowerLines", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                powerLines.put(entry.getUUID("Link"),
                        new PowerLine(entry.getInt("Color"), entry.getInt("From"), entry.getInt("Out"), entry.getInt("Flow")));
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        ListTag lines = new ListTag();
        powerLines.forEach((link, line) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Link", link);
            entry.putInt("Color", line.color());
            entry.putInt("From", line.from());
            entry.putInt("Out", line.outArms());
            entry.putInt("Flow", line.flowArms());
            lines.add(entry);
        });
        tag.put("PowerLines", lines);
        ListTag reach = new ListTag();
        powerReach.forEach(link -> reach.add(NbtUtils.createUUID(link)));
        tag.put("PowerReach", reach);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * Pushes a fresh {priority, pass-through count, routing table} snapshot to any player whose
     * open menu is a {@link PipeInfoCapableMenu} pointed at this pipe — called once per tick from
     * every "smart" pipe type's own {@code tick()} (not from a bare Connection pipe, which has no
     * GUI to feed). Throttled the same way {@code RequestPipeBlockEntity} throttles its own
     * network-inventory snapshot, for the same reason: nobody needs this more than a few times a
     * second, and computing the routing table isn't free.
     */
    protected void tickInfoSnapshot(ServerLevel serverLevel) {
        if (--infoSnapshotCooldown > 0) {
            return;
        }
        infoSnapshotCooldown = INFO_SNAPSHOT_INTERVAL_TICKS;
        boolean anyViewing = false;
        for (ServerPlayer player : serverLevel.players()) {
            if (player.containerMenu instanceof PipeInfoCapableMenu menu && worldPosition.equals(menu.pipePos())) {
                anyViewing = true;
                break;
            }
        }
        if (!anyViewing) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        List<RouteEntry> table = network == null ? List.of() : network.routingTableFrom(worldPosition);
        for (ServerPlayer player : serverLevel.players()) {
            if (player.containerMenu instanceof PipeInfoCapableMenu menu && worldPosition.equals(menu.pipePos())) {
                PacketDistributor.sendToPlayer(player, new PipeInfoPacket(worldPosition, priority, itemsRouted, table));
            }
        }
    }

    @Nullable
    public Direction inventorySide() {
        return inventorySide;
    }

    /** @see #socketExtended */
    public boolean socketExtended() {
        return socketExtended;
    }

    /** @see #connectionStatus */
    public int connectionStatus() {
        return connectionStatus;
    }

    /** The inventory this pipe is attached to, if any. */
    @Nullable
    public IItemHandler currentInventory() {
        if (level == null || inventorySide == null) {
            return null;
        }
        return level.getCapability(Capabilities.ItemHandler.BLOCK, worldPosition.relative(inventorySide), inventorySide.getOpposite());
    }

    /** The tank this pipe is attached to, if any — only fluid pipes and Modular Pipes with a fluid module use it. */
    @Nullable
    public IFluidHandler currentFluidHandler() {
        return currentFluidHandler(null);
    }

    /** Like {@link #currentFluidHandler()}, on a chosen face of the attached block; null means Auto. */
    @Nullable
    public IFluidHandler currentFluidHandler(@Nullable Direction face) {
        if (level == null || inventorySide == null) {
            return null;
        }
        BlockPos neighbor = worldPosition.relative(inventorySide);
        return findOnFace(inventorySide.getOpposite(), face, side -> level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, side));
    }

    /** The RF storage this pipe is attached to — only Modular Pipes with an Energy Charger or Discharger use it. */
    @Nullable
    public IEnergyStorage currentEnergyStorage() {
        if (level == null || inventorySide == null) {
            return null;
        }
        BlockPos neighbor = worldPosition.relative(inventorySide);
        return findOnFace(inventorySide.getOpposite(), null, side -> level.getCapability(Capabilities.EnergyStorage.BLOCK, neighbor, side));
    }

    /** Whether the block at {@code neighbor} (touching this pipe on its {@code touching} side) stores RF on any side. */
    protected boolean hasEnergyStorage(BlockPos neighbor, Direction touching) {
        return level != null && findOnFace(touching, null, side -> level.getCapability(Capabilities.EnergyStorage.BLOCK, neighbor, side)) != null;
    }

    /**
     * Looks a capability up on {@code face} of the attached block, or for Auto (null) on the side touching
     * this pipe first and then on every other side, so a machine that only exposes its tank elsewhere still works.
     */
    @Nullable
    protected static <T> T findOnFace(Direction touching, @Nullable Direction face, java.util.function.Function<Direction, T> lookup) {
        if (face != null) {
            return lookup.apply(face);
        }
        T found = lookup.apply(touching);
        for (Direction side : Direction.values()) {
            if (found != null) {
                break;
            }
            found = side == touching ? null : lookup.apply(side);
        }
        return found;
    }

    /** Whether the block at {@code neighbor} (touching this pipe on its {@code touching} side) has a tank or chemical tank on {@code face} (null = Auto). */
    protected boolean hasTank(BlockPos neighbor, Direction touching, @Nullable Direction face) {
        return level != null && findOnFace(touching, face, side -> level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, side)) != null
                || level != null && findOnFace(touching, face, side -> ChemicalPorts.at(level, neighbor, side)) != null;
    }

    /** The sorted ids of every fluid and gas the Fluid Providers on this pipe's network hold right now. */
    public List<String> providedFluidIds() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return List.of();
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        java.util.Set<String> ids = new java.util.TreeSet<>();
        if (network != null) {
            for (BlockPos providerPos : network.fluidProviderEndpointsNear(worldPosition)) {
                if (!(network.blockEntityAt(providerPos) instanceof PipeBlockEntity provider)) {
                    continue;
                }
                for (IFluidHandler handler : provider.fluidHandlersOnAllFaces()) {
                    for (int i = 0; i < handler.getTanks(); i++) {
                        FluidStack inTank = handler.getFluidInTank(i);
                        if (!inTank.isEmpty()) {
                            ids.add(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(inTank.getFluid()).toString());
                        }
                    }
                }
                for (ChemicalPort port : provider.chemicalPortsOnAllFaces()) {
                    port.contents().forEach(content -> ids.add(content.id().toString()));
                }
            }
        }
        return List.copyOf(ids);
    }

    /** Every distinct fluid handler on the attached block, the side touching this pipe first: a machine may only allow extraction on another side. */
    public List<IFluidHandler> fluidHandlersOnAllFaces() {
        List<IFluidHandler> result = new ArrayList<>();
        if (level != null && inventorySide != null) {
            BlockPos neighbor = worldPosition.relative(inventorySide);
            for (Direction side : sidesTouchingFirst(inventorySide.getOpposite())) {
                IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, side);
                if (handler != null && !result.contains(handler)) {
                    result.add(handler);
                }
            }
        }
        return result;
    }

    /** Chemical twin of {@link #fluidHandlersOnAllFaces}. */
    public List<ChemicalPort> chemicalPortsOnAllFaces() {
        List<ChemicalPort> result = new ArrayList<>();
        if (level != null && inventorySide != null) {
            BlockPos neighbor = worldPosition.relative(inventorySide);
            for (Direction side : sidesTouchingFirst(inventorySide.getOpposite())) {
                ChemicalPort port = ChemicalPorts.at(level, neighbor, side);
                if (port != null) {
                    result.add(port);
                }
            }
        }
        return result;
    }

    private static List<Direction> sidesTouchingFirst(Direction touching) {
        List<Direction> sides = new ArrayList<>();
        sides.add(touching);
        for (Direction side : Direction.values()) {
            if (side != touching) {
                sides.add(side);
            }
        }
        return sides;
    }

    /** The Mekanism chemical handler this pipe is attached to, if any (always null without Mekanism). */
    @Nullable
    public ChemicalPort currentChemicalPort() {
        return currentChemicalPort(null);
    }

    @Nullable
    public ChemicalPort currentChemicalPort(@Nullable Direction face) {
        if (level == null || inventorySide == null) {
            return null;
        }
        BlockPos neighbor = worldPosition.relative(inventorySide);
        return findOnFace(inventorySide.getOpposite(), face, side -> ChemicalPorts.at(level, neighbor, side));
    }

    /**
     * What an outside block sees when it tries to insert into this pipe from {@code side}, or
     * {@code null} for a pipe type that never takes items from outside. Anything from the side the
     * pipe's own inventory is attached on is never routed back into that inventory.
     */
    @Nullable
    public IItemHandler intakeHandler(@Nullable Direction side) {
        if (!(getBlockState().getBlock() instanceof PipeBlock pipeBlock) || !pipeBlock.supportsInventoryAttachment()
                || (side != null && blocksLink(side))) {
            return null;
        }
        return new PipeIntakeHandler(this, side != null && side == inventorySide);
    }

    /**
     * Every direction this pipe currently has an inventory attached on — one at most for every
     * pipe type except {@code ProviderPipeBlockEntity} (overridden there), which can attach on all
     * six at once. Lets a caller that needs the real neighbor position, not just {@link
     * #currentInventory()}'s already-merged handler, enumerate them generically — e.g. {@link
     * LogisticsNetwork#storageStats} scanning every attached inventory in the network without
     * double-counting one a Provider pipe touches on several sides.
     */
    public List<Direction> attachedInventorySides() {
        return inventorySide == null ? List.of() : List.of(inventorySide);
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
        updateLinkPowered();
    }

    /** Keeps {@link ConnectionPipeBlock#LINK_POWERED} in sync with the network's power, checked twice a second. */
    private void updateLinkPowered() {
        if (!(level instanceof ServerLevel serverLevel) || (level.getGameTime() + worldPosition.hashCode()) % 10 != 0) {
            return;
        }
        BlockState state = getBlockState();
        if (!state.hasProperty(ConnectionPipeBlock.LINK_POWERED)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        boolean powered = network != null && network.hasPowerAt(worldPosition);
        if (state.getValue(ConnectionPipeBlock.LINK_POWERED) != powered) {
            level.setBlockAndUpdate(worldPosition, state.setValue(ConnectionPipeBlock.LINK_POWERED, powered));
        }
    }

    /** Re-picks the attachment side if the current one is no longer valid, preferring to keep a still-valid one. */
    public void recomputeInventoryAttachment() {
        if (level == null || !(getBlockState().getBlock() instanceof PipeBlock pipeBlock) || !pipeBlock.supportsInventoryAttachment()) {
            return;
        }
        boolean inventoryChanged = false;
        if (inventorySide == null || !hasInventory(inventorySide)) {
            Direction found = null;
            for (Direction dir : Direction.values()) {
                if (hasInventory(dir)) {
                    found = dir;
                    break;
                }
            }
            inventoryChanged = found != inventorySide;
            inventorySide = found;
        }

        boolean extended = inventorySide != null && PipeBlock.neighborIsInset(level, worldPosition.relative(inventorySide), inventorySide.getOpposite());
        if (inventoryChanged || extended != socketExtended) {
            socketExtended = extended;
            setChanged();
            syncToClients();
        }
        if (inventoryChanged && level instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
        }
    }

    /**
     * Updates {@link #connectionStatus} (0 = not attached to an inventory, 1 = attached but the
     * network has no power, 2 = attached and powered) from current network state. Used by
     * Request/Supply/Request/Crafting/Extractor/Basic/Modular pipes — not Connection/Routing
     * pipes, which have no inventory attachment to be "disconnected" from.
     */
    protected void updateConnectionStatus() {
        if (level == null) {
            return;
        }
        int status;
        if (deliveryInventory() == null) {
            status = 0;
        } else {
            LogisticsNetwork network = level instanceof ServerLevel serverLevel
                    ? LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition)
                    : null;
            status = (network != null && network.hasPowerAt(worldPosition)) ? 2 : 1;
        }

        if (status != connectionStatus) {
            connectionStatus = status;
            setChanged();
            syncToClients();
        }
    }

    /**
     * Pushes {@code value} onto one leaf-specific "lit" blockstate boolean, only touching the
     * block if it actually changed. Light emission ({@code BlockBehaviour.Properties#lightLevel})
     * can only ever read blockstate, never a block entity field directly, so a single cheap boolean
     * is kept in blockstate for that purpose alone — everything else about {@link #connectionStatus}
     * (the socket facade, the per-arm link-diode on/off model) is block-entity-driven only, via
     * {@link net.okkara.logicraft.client.PowerConduitRenderer}.
     */
    protected void syncLitProperty(BooleanProperty property, boolean value) {
        if (level == null) {
            return;
        }
        BlockState state = getBlockState();
        if (state.hasProperty(property) && state.getValue(property) != value) {
            level.setBlockAndUpdate(worldPosition, state.setValue(property, value));
        }
    }

    /**
     * Whether this pipe currently offers itself as a network request destination — true
     * unconditionally for a dedicated {@code SupplyPipeBlockEntity}, and for a Modular Pipe only
     * while it holds a Request or Polymorph module. Drives {@link
     * net.okkara.logicraft.logistics.LogisticsNetworkManager#onPipeAdded} registration generically,
     * so the network doesn't need an {@code instanceof} check per concrete pipe type.
     */
    public boolean actsAsSupplyEndpoint() {
        return false;
    }

    /** @see #actsAsSupplyEndpoint() */
    public boolean actsAsProviderEndpoint() {
        return false;
    }

    /** Whether this pipe's fluid outlet is set to take {@code fluid}; an outlet with no filter takes everything. */
    public boolean acceptsFluid(FluidStack fluid) {
        return true;
    }

    /** Chemical counterpart of {@link #acceptsFluid}. */
    public boolean acceptsChemical(ResourceLocation chemical) {
        return true;
    }

    /** A tank Fluid Outlets may pull capsules from; kept apart from item providers so item scans never see it. */
    public boolean actsAsFluidProviderEndpoint() {
        return false;
    }

    /** @see #actsAsSupplyEndpoint() */
    public boolean actsAsBasicEndpoint() {
        return false;
    }

    /**
     * Whether this Basic endpoint is the specific, configured destination for {@code stack} —
     * checked before any catch-all. False for every pipe type with no per-item configuration.
     */
    public boolean isBasicDestinationFor(ItemStack stack) {
        return false;
    }

    /**
     * Whether this Basic endpoint takes {@code stack} because it belongs to a mod the pipe is set
     * to receive (a passive Supply Mod module). Checked after {@link #isBasicDestinationFor}, so a
     * Basic pipe that names the exact item wins over a mod match.
     */
    public boolean isModDestinationFor(ItemStack stack) {
        return false;
    }

    /**
     * Whether this endpoint is the overflow destination for {@code stack}: where it goes when a
     * specific Basic destination for it exists but is full (a Terminus pipe).
     */
    public boolean isOverflowDestinationFor(ItemStack stack) {
        return false;
    }

    /** Whether this Basic endpoint takes anything no Supply pipe and no specific Basic destination claims. */
    public boolean isBasicCatchAll() {
        return actsAsBasicEndpoint();
    }

    /**
     * True only for a Fluid Outlet pipe or a Modular Pipe with a Fluid Outlet module: the sole
     * destinations Fluid Capsules are routed to. Item destinations never take a capsule, and a
     * tank's capsule sink never takes plain items, so the two kinds of traffic stay apart.
     */
    public boolean handlesFluidCapsules() {
        return false;
    }

    /** The RF of cells an Energy Supply module wants in its chest, or 0 for no limit. */
    public int cellTargetRf() {
        return 0;
    }

    /** The inventory an Energy Supply module fills with Energy Cells, or null when this pipe has none. */
    @Nullable
    public IItemHandler cellChest() {
        return null;
    }

    /** The inventory a Fluid Supply module stocks with capsules, or null when this pipe has none (or fills a tank). */
    @Nullable
    public IItemHandler capsuleChest() {
        return null;
    }

    /**
     * Where items routed to this pipe get inserted. Same as {@link #currentInventory()} except for
     * a pipe that has somewhere else for them to go when nothing is attached (the Basic pipe drops
     * them into the world instead).
     */
    @Nullable
    public IItemHandler deliveryInventory() {
        return currentInventory();
    }

    /**
     * True when items delivered here should keep flowing out of an open end of the pipe and drop
     * there, rather than being inserted into an inventory.
     */
    public boolean dropsDeliveriesIntoWorld() {
        return false;
    }

    /**
     * How many more of {@code template}'s item this pipe currently wants, or 0/negative if it
     * isn't acting as a request destination for it at all. Default is 0 for every pipe type that
     * never requests anything; {@code SupplyPipeBlockEntity} and a Modular Pipe holding a Request
     * or Polymorph module override this so {@link
     * net.okkara.logicraft.blockentity.pipe.PipeTransferLogic#findDestination} can check any
     * request-capable pipe generically instead of needing to know its concrete class.
     */
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        return 0;
    }

    /**
     * What {@code craftable} still lacks of {@code template}'s item, net of what is already on its
     * way here or waiting in this pipe's craft buffer. Without that, an ingredient another crafter
     * makes would look wanted again the moment it left that crafter's output, and be made twice.
     */
    protected final int missingIngredientNet(NetworkCraftable craftable, ItemStack template, LogisticsNetwork network) {
        int need = craftable.pendingIngredientNeed().getOrDefault(template.getItem(), 0);
        if (need <= 0) {
            return 0;
        }
        need -= network.countInFlightTo(worldPosition, template);
        if (craftable.usesPipeBuffer()) {
            need -= PipeTransferLogic.countMatching(craftBuffer, template);
        }
        return Math.max(0, need);
    }

    /** Called once a transit has handed {@code count} of {@code stack}'s item over to this pipe, so a pipe tracking an order can count it. */
    public void onItemsDelivered(ItemStack stack, int count) {
        if (level instanceof ServerLevel serverLevel && !net.okkara.logicraft.item.FluidCapsuleItem.isCapsule(stack)) {
            LogisticsNetwork progressed = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
            if (progressed != null) {
                progressed.noteProgress(stack.getItem());
            }
        }
        if (ingredientOrders.computeIfPresent(stack.getItem(), (item, left) -> left > count ? left - count : null) == null) {
            syncOrderTarget();
        }
        if (!pendingWant.isEmpty() && ItemStack.isSameItemSameComponents(pendingWant, stack)) {
            int left = pendingWant.getCount() - count;
            setPendingWant(left > 0 ? pendingWant.copyWithCount(left) : ItemStack.EMPTY);
        }
    }

    /**
     * What a player ordered to this pipe through a Request pipe or a Logistics Tablet and that
     * hasn't arrived yet. {@code count} only goes down as items actually arrive ({@link
     * #onItemsDelivered}), never by looking at what the attached inventory holds, so using the items
     * afterwards doesn't make them be ordered again. While it is set the pipe also counts as a
     * request destination (see {@link LogisticsNetwork#setOrderTarget}), which is what lets a
     * Crafting pipe's finished product be routed here. Transient.
     */
    private ItemStack pendingWant = ItemStack.EMPTY;

    public ItemStack pendingWant() {
        return pendingWant;
    }

    /** Game time the standing order was placed; a partial delivery of the same item doesn't restart it. */
    private long pendingWantSince;

    /** Ticks the standing order has been open. */
    public int pendingWantAge() {
        return level == null || pendingWant.isEmpty() ? 0 : (int) Math.min(Integer.MAX_VALUE, Math.max(0, level.getGameTime() - pendingWantSince));
    }

    public void setPendingWant(ItemStack wanted) {
        if (level != null && (pendingWant.isEmpty() || !ItemStack.isSameItemSameComponents(pendingWant, wanted))) {
            pendingWantSince = level.getGameTime();
        }
        this.pendingWant = wanted;
        setChanged();
        syncOrderTarget();
    }

    /** A pipe with a standing order or an open ingredient order is a request destination, so finished product is routed straight to it. */
    private void syncOrderTarget() {
        if (level instanceof ServerLevel serverLevel) {
            LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
            if (network != null) {
                network.setOrderTarget(worldPosition, !pendingWant.isEmpty() || !ingredientOrders.isEmpty());
            }
        }
    }

    /** How many of {@code template} the standing order still lacks, net of what's already on its way here. */
    public int orderDeficit(ItemStack template, LogisticsNetwork network) {
        if (deliveryInventory() == null) {
            return 0;
        }
        int deficit = 0;
        if (!pendingWant.isEmpty() && ItemStack.isSameItemSameComponents(pendingWant, template)) {
            deficit += Math.max(0, pendingWant.getCount() - network.countInFlightTo(worldPosition, template));
        }
        int ordered = ingredientOrder(template.getItem());
        if (ordered > 0) {
            deficit += Math.max(0, ordered - network.countInFlightTo(worldPosition, template));
        }
        return deficit;
    }

    /** {@link #deficitFor} plus the standing order: everything this pipe currently wants of {@code template}. */
    public final int totalDeficitFor(ItemStack template, LogisticsNetwork network) {
        int missing = Math.max(0, deficitFor(template, network));
        int ordered = orderDeficit(template, network);
        // A crafter's ingredient order was placed for the very ingredients it's missing, so adding the two would count them twice and overbuild.
        return networkCraftable() != null ? Math.max(missing, ordered) : missing + ordered;
    }

    /** {@link #pushDeficitFor} plus the standing order. */
    public final int totalPushDeficitFor(ItemStack template, LogisticsNetwork network) {
        return Math.max(0, pushDeficitFor(template, network)) + orderDeficit(template, network);
    }

    /** Keeps pulling the rest of the standing order out of the network's stock, called a few times a second while one is open. */
    public void tickPendingWant(LogisticsNetwork network) {
        IItemHandler inventory = deliveryInventory();
        if (inventory != null && !pendingWant.isEmpty()) {
            PipeTransferLogic.tryPullAmount(pendingWant,
                    pendingWant.getCount() - network.countInFlightTo(worldPosition, pendingWant), inventory, worldPosition, network);
        }
    }

    /**
     * What this pipe's crafter still has to receive of each ingredient it ordered: it goes down
     * only as items pass through the pipe ({@link #onItemsDelivered}), never by looking at what the
     * grid or buffer holds, so consuming a delivery doesn't make it be ordered again. Transient.
     */
    private final Map<Item, Integer> ingredientOrders = new HashMap<>();

    public int ingredientOrder(Item item) {
        return ingredientOrders.getOrDefault(item, 0);
    }

    public void setIngredientOrder(Item item, int remaining) {
        boolean wasEmpty = ingredientOrders.isEmpty();
        if (remaining > 0) {
            ingredientOrders.put(item, remaining);
        } else {
            ingredientOrders.remove(item);
        }
        if (wasEmpty != ingredientOrders.isEmpty()) {
            syncOrderTarget();
        }
    }

    /** Drops every outstanding ingredient order, once nothing wants the crafter's product any more. */
    public void clearIngredientOrders() {
        ingredientOrders.clear();
        syncOrderTarget();
    }

    /**
     * How much of {@code template} this pipe wants pushed to it by an Extractor (or any other push
     * source). Defaults to {@link #deficitFor}; Supply pipes and modules override it to 0, since
     * they only fetch from suppliers themselves and never accept pushed items.
     */
    public int pushDeficitFor(ItemStack template, LogisticsNetwork network) {
        return deficitFor(template, network);
    }

    /**
     * The {@link net.okkara.logicraft.blockentity.NetworkCraftable} this pipe is driving, if any —
     * {@code null} for every pipe type that doesn't attach to one. Lets {@link
     * LogisticsNetwork#aggregatedInventory()} list what every crafting-capable pipe in the network
     * is set up to produce generically, the same way {@link #deficitFor} already lets {@link
     * PipeTransferLogic#findDestination} check any request-capable pipe without an {@code
     * instanceof} per concrete type.
     */
    @Nullable
    public NetworkCraftable networkCraftable() {
        return null;
    }

    /** Everything the attached crafter can be asked to make — see {@link NetworkCraftable#variants()}; empty when nothing is driven. */
    public List<NetworkCraftable> networkCraftables() {
        NetworkCraftable craftable = networkCraftable();
        return craftable == null ? List.of() : craftable.variants();
    }

    /** Whether the neighbor on {@code dir} exposes an item handler capability — never another pipe. */
    protected boolean hasInventory(Direction dir) {
        if (level == null) {
            return false;
        }
        BlockPos neighborPos = worldPosition.relative(dir);
        if (blocksLink(dir) || level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
            return false;
        }
        return level.getCapability(Capabilities.ItemHandler.BLOCK, neighborPos, dir.getOpposite()) != null;
    }
}
