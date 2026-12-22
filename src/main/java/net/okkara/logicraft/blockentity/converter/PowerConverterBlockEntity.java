package net.okkara.logicraft.blockentity.converter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.converter.PowerConverterBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.item.PowerUpgradeItem;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.item.module.PipeModuleItem;
import net.okkara.logicraft.item.module.PowerLink;
import net.okkara.logicraft.menu.PowerConverterMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Buffers RF pulled from adjacent energy sources and delivers it, over conductive pipes, to every
 * Modular Pipe holding a Power module stamped with this converter's {@link #linkId()}.
 *
 * <p>The converter is the only thing that knows the route: every refresh it flood-fills through
 * touching conductive pipes (see {@link PipeBlockEntity#isPowerConductor()}), finds the paired
 * Power modules in reach, and tells each pipe which way power arrives from so the pipes can draw
 * flowing pulses. Delivery itself is a plain per-tick split across the receiving machines.
 */
public class PowerConverterBlockEntity extends BlockEntity implements MenuProvider {

    public static final int BASE_CAPACITY = 100_000;
    public static final int BASE_RATE = 500;
    public static final int UPGRADE_SLOTS = 4;
    /** Each RF/t of rate an upgrade adds also adds this much buffer. */
    private static final int CAPACITY_PER_RATE = 50;

    private static final int REFRESH_INTERVAL_TICKS = 10;
    private static final int FLOW_HOLD_TICKS = 20;
    private static final int MAX_REACH = 1024;
    private static final String LINK_KEY = "ConverterLink";
    private static final String COLOR_KEY = "DyeColor";
    private static final int NO_DYE = -1;
    private static final int NEUTRAL_COLOR = 0xD0D4DC;

    /** A machine a paired module delivers to: the machine, the face it's fed from, and the Modular pipe doing the feeding. */
    private record Target(BlockPos pos, Direction face, BlockPos pipePos) {
    }

    private UUID linkId = UUID.randomUUID();
    private final ConverterEnergy energy = new ConverterEnergy();
    /** Power Upgrades that raise the transfer rate and buffer. */
    private final ItemStackHandler upgradeSlots = new ItemStackHandler(UPGRADE_SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof PowerUpgradeItem;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            applyUpgrades();
        }
    };
    private final IEnergyStorage inputOnly = new InputOnlyView(energy);
    /** Anything that takes RF as an item, such as a Logistics Tablet, charges from the buffer while it sits here. */
    private final ItemStackHandler chargeSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return storage != null && storage.canReceive();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    /**
     * The one slot: a Power module is stamped with this converter's link id and stays; a dye is
     * used up on the spot and sets the converter's colour (a dye only goes in while the slot is empty).
     */
    private final ItemStackHandler moduleSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (stack.getItem() instanceof DyeItem) {
                return getStackInSlot(slot).isEmpty();
            }
            return stack.getItem() instanceof PipeModuleItem module && module.type() == ModuleType.POWER;
        }

        @Override
        protected int getStackLimit(int slot, ItemStack stack) {
            return stack.getItem() instanceof DyeItem ? 1 : super.getStackLimit(slot, stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (getStackInSlot(slot).getItem() instanceof DyeItem dye) {
                stacks.set(slot, ItemStack.EMPTY);
                setDyeColor(dye.getDyeColor().getTextureDiffuseColor() & 0xFFFFFF);
                return;
            }
            setChanged();
            stampModules();
        }
    };

    /** Every conductive pipe reached last refresh, mapped to the side its power arrives from. */
    private final Map<BlockPos, Direction> reached = new HashMap<>();
    /** Per Modular pipe: which sides it delivers out of (bit per Direction data value), for drawing the conduit stubs. */
    private final Map<BlockPos, Integer> pipeArms = new HashMap<>();
    /** Pipes on a route from this converter to a paired Power module, mapped to the sides that route leaves through. */
    private final Map<BlockPos, Integer> lit = new HashMap<>();
    /** Pipes currently told they're in this converter's reach (only while a paired Power module exists). */
    private final Set<BlockPos> publishedReach = new HashSet<>();
    /** RGB set by a dye, or {@link #NO_DYE} — the converter has no colour of its own until it's dyed. */
    private int dyeColor = NO_DYE;
    /** Sides (bit per Direction data value) with a line leaving the converter towards a pipe, for the client renderer. */
    private int lineMask;
    /** The subset of {@link #lineMask} sides along which RF is actually flowing. */
    private int flowMask;
    private final List<Target> targets = new ArrayList<>();
    /** RF per tick each module pipe's paired Power modules can deliver, by their tier. */
    private final Map<BlockPos, Integer> pipeRates = new HashMap<>();
    /** Per module pipe: the pipes its power passes through on the way from this converter, the module pipe included. */
    private final Map<BlockPos, List<BlockPos>> routes = new HashMap<>();
    /** Game tick each target last actually accepted RF, so only routes to machines that are drawing power animate. */
    private final Map<Target, Long> lastReceived = new HashMap<>();
    private int refreshCooldown;
    private long lastDeliveryTick = Long.MIN_VALUE / 2;
    private int lastDelivered;

    public PowerConverterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POWER_CONVERTER.get(), pos, state);
    }

    public UUID linkId() {
        return linkId;
    }

    public ItemStackHandler moduleSlot() {
        return moduleSlot;
    }

    public ItemStackHandler chargeSlot() {
        return chargeSlot;
    }

    public ItemStackHandler upgradeSlots() {
        return upgradeSlots;
    }

    /** RF per tick the converter can take in and send out, with its upgrades. */
    public int maxRate() {
        int rate = BASE_RATE;
        for (int i = 0; i < upgradeSlots.getSlots(); i++) {
            if (upgradeSlots.getStackInSlot(i).getItem() instanceof PowerUpgradeItem upgrade) {
                rate += upgrade.tier().upgradeRateBonus();
            }
        }
        return rate;
    }

    public int capacity() {
        return BASE_CAPACITY + (maxRate() - BASE_RATE) * CAPACITY_PER_RATE;
    }

    private void applyUpgrades() {
        energy.configure(capacity(), maxRate());
    }

    public int lineMask() {
        return lineMask;
    }

    public int flowMask() {
        return flowMask;
    }

    private void setDyeColor(int rgb) {
        if (rgb != dyeColor) {
            dyeColor = rgb;
            setChanged();
            syncToClients();
        }
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** What other blocks see: they can push RF in, but never pull it back out. */
    public IEnergyStorage inputOnlyEnergy() {
        return inputOnly;
    }

    public int getEnergyStored() {
        return energy.getEnergyStored();
    }

    public int lastDelivered() {
        return lastDelivered;
    }

    public int receiverCount() {
        return targets.size();
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }
        pullFromNeighbors();
        deliver();
        charge();

        if (--refreshCooldown <= 0) {
            refreshCooldown = REFRESH_INTERVAL_TICKS;
            stampModules();
            refreshReach();
            boolean flowing = level.getGameTime() - lastDeliveryTick <= FLOW_HOLD_TICKS;
            applyFlow();
            BlockState state = getBlockState();
            if (state.getValue(PowerConverterBlock.ACTIVE) != flowing) {
                level.setBlockAndUpdate(worldPosition, state.setValue(PowerConverterBlock.ACTIVE, flowing));
            }
            if (!flowing) {
                lastDelivered = 0;
            }
        }
    }

    private void charge() {
        ItemStack stack = chargeSlot.getStackInSlot(0);
        int available = Math.min(maxRate(), energy.getEnergyStored());
        if (stack.isEmpty() || available <= 0) {
            return;
        }
        IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage != null) {
            int accepted = storage.receiveEnergy(available, false);
            if (accepted > 0) {
                energy.drain(accepted);
                setChanged();
            }
        }
    }

    private void stampModules() {
        ItemStack stack = moduleSlot.getStackInSlot(0);
        if (!stack.isEmpty()) {
            PowerLink.stamp(stack, linkId);
        }
    }

    private void pullFromNeighbors() {
        for (Direction dir : Direction.values()) {
            int room = energy.receiveEnergy(maxRate(), true);
            if (room <= 0) {
                return;
            }
            BlockPos neighborPos = worldPosition.relative(dir);
            if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock
                    || level.getBlockEntity(neighborPos) instanceof PowerControllerBlockEntity) {
                continue;
            }
            IEnergyStorage source = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, dir.getOpposite());
            if (source == null || !source.canExtract()) {
                continue;
            }
            int offered = source.extractEnergy(room, true);
            if (offered > 0) {
                energy.receiveEnergy(source.extractEnergy(offered, false), false);
            }
        }
    }

    private void deliver() {
        if (targets.isEmpty() || energy.getEnergyStored() <= 0) {
            return;
        }
        int budget = Math.min(maxRate(), energy.getEnergyStored());
        int remaining = budget;
        long now = level.getGameTime();
        Map<BlockPos, Integer> pipeAllowance = new HashMap<>(pipeRates);
        // Two passes so a machine that was full on the first offer doesn't strand RF the others could take.
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (int i = 0; i < targets.size() && remaining > 0; i++) {
                Target target = targets.get(i);
                IEnergyStorage sink = level.getCapability(Capabilities.EnergyStorage.BLOCK, target.pos(), target.face());
                if (sink == null || !sink.canReceive()) {
                    continue;
                }
                List<BlockPos> route = routes.getOrDefault(target.pipePos(), List.of());
                int allowance = Math.min(pipeAllowance.getOrDefault(target.pipePos(), 0), routeRoom(route, now));
                if (allowance <= 0) {
                    continue;
                }
                int share = Math.max(1, remaining / (targets.size() - i));
                int accepted = sink.receiveEnergy(Math.min(Math.min(share, remaining), allowance), false);
                if (accepted > 0) {
                    useRoute(route, accepted, now);
                    remaining -= accepted;
                    pipeAllowance.merge(target.pipePos(), -accepted, Integer::sum);
                    lastReceived.put(target, level.getGameTime());
                }
            }
        }
        int moved = budget - remaining;
        if (moved > 0) {
            energy.drain(moved);
            lastDeliveryTick = level.getGameTime();
            lastDelivered = moved;
            setChanged();
        }
    }

    /** The least RF any pipe along {@code route} can still pass on this tick. */
    private int routeRoom(List<BlockPos> route, long now) {
        int room = Integer.MAX_VALUE;
        for (BlockPos pos : route) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                room = Math.min(room, pipe.powerRoom(now));
            }
        }
        return room;
    }

    private void useRoute(List<BlockPos> route, int amount, long now) {
        for (BlockPos pos : route) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.usePower(amount, now);
            }
        }
    }

    @Nullable
    private PipeBlockEntity conductorAt(BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof PipeBlockEntity pipe && pipe.isPowerConductor() ? pipe : null;
    }

    private void refreshReach() {
        // Pipes placed before the converter (or before this feature) only pick up their arm towards
        // it on a neighbour update, so nudge any that are still missing it.
        for (Direction dir : Direction.values()) {
            BlockPos adjacent = worldPosition.relative(dir);
            BlockState adjacentState = level.getBlockState(adjacent);
            if (adjacentState.getBlock() instanceof PipeBlock && !adjacentState.getValue(PipeBlock.propertyFor(dir.getOpposite()))) {
                PipeBlock.refreshLinks(level, adjacent);
            }
        }
        Map<BlockPos, Direction> newReach = new HashMap<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        for (Direction dir : Direction.values()) {
            BlockPos next = worldPosition.relative(dir);
            if (conductorAt(next) instanceof PipeBlockEntity first && !first.blocksLink(dir.getOpposite())) {
                newReach.put(next, dir.getOpposite());
                queue.add(next);
            }
        }
        while (!queue.isEmpty() && newReach.size() < MAX_REACH) {
            BlockPos current = queue.poll();
            BlockState currentState = level.getBlockState(current);
            if (!(currentState.getBlock() instanceof PipeBlock)) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                if (!currentState.getValue(PipeBlock.propertyFor(dir))) {
                    continue;
                }
                BlockPos next = current.relative(dir);
                if (newReach.containsKey(next) || conductorAt(next) == null) {
                    continue;
                }
                BlockState nextState = level.getBlockState(next);
                if (nextState.getBlock() instanceof PipeBlock && nextState.getValue(PipeBlock.propertyFor(dir.getOpposite()))) {
                    newReach.put(next, dir.getOpposite());
                    queue.add(next);
                }
            }
        }

        reached.clear();
        reached.putAll(newReach);

        targets.clear();
        pipeArms.clear();
        pipeRates.clear();
        routes.clear();
        for (BlockPos pipePos : reached.keySet()) {
            if (!(level.getBlockEntity(pipePos) instanceof ModularPipeBlockEntity modular) || !modular.hasPowerModuleLinkedTo(linkId)) {
                continue;
            }
            pipeRates.put(pipePos, modular.powerRateFor(linkId));
            List<BlockPos> route = new ArrayList<>();
            for (BlockPos step = pipePos; !step.equals(worldPosition); step = step.relative(reached.get(step))) {
                route.add(step);
            }
            routes.put(pipePos, route);
            int arms = 0;
            for (Direction dir : Direction.values()) {
                BlockPos neighborPos = pipePos.relative(dir);
                if (neighborPos.equals(worldPosition) || level.getBlockState(neighborPos).getBlock() instanceof PipeBlock
                        || modular.blocksLink(dir)) {
                    continue;
                }
                IEnergyStorage sink = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, dir.getOpposite());
                if (sink != null && sink.canReceive()) {
                    targets.add(new Target(neighborPos, dir.getOpposite(), pipePos));
                    arms |= 1 << dir.get3DDataValue();
                }
            }
            pipeArms.put(pipePos, arms);
        }

        Map<BlockPos, Integer> newLit = new HashMap<>();
        for (BlockPos modulePipe : pipeArms.keySet()) {
            newLit.merge(modulePipe, pipeArms.get(modulePipe), (a, b) -> a | b);
            BlockPos current = modulePipe;
            while (true) {
                Direction towardsParent = reached.get(current);
                BlockPos parent = current.relative(towardsParent);
                if (parent.equals(worldPosition)) {
                    break;
                }
                boolean seen = newLit.containsKey(parent);
                newLit.merge(parent, 1 << towardsParent.getOpposite().get3DDataValue(), (a, b) -> a | b);
                if (seen) {
                    break;
                }
                current = parent;
            }
        }
        for (BlockPos stale : lit.keySet()) {
            if (!newLit.containsKey(stale) && level.getBlockEntity(stale) instanceof PipeBlockEntity pipe) {
                pipe.removePowerLine(linkId);
            }
        }
        lit.clear();
        lit.putAll(newLit);

        Set<BlockPos> reachNow = pipeArms.isEmpty() ? Set.of() : reached.keySet();
        publishedReach.removeIf(pos -> {
            if (reachNow.contains(pos)) {
                return false;
            }
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.setPowerReached(linkId, false);
            }
            return true;
        });
        for (BlockPos pos : reachNow) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.setPowerReached(linkId, true);
                publishedReach.add(pos);
            }
        }
    }

    private void applyFlow() {
        int color = colorRgb();
        int mask = 0;
        for (Direction dir : Direction.values()) {
            if (lit.containsKey(worldPosition.relative(dir))) {
                mask |= 1 << dir.get3DDataValue();
            }
        }

        // Only routes leading to a machine that took RF recently animate; the rest of the network stays idle.
        long now = level.getGameTime();
        lastReceived.keySet().retainAll(targets);
        Map<BlockPos, Integer> flowArms = new HashMap<>();
        int newFlowMask = 0;
        for (Target target : targets) {
            Long last = lastReceived.get(target);
            if (last == null || now - last > FLOW_HOLD_TICKS) {
                continue;
            }
            flowArms.merge(target.pipePos(), 1 << target.face().getOpposite().get3DDataValue(), (a, b) -> a | b);
            BlockPos current = target.pipePos();
            while (true) {
                Direction towardsParent = reached.get(current);
                BlockPos parent = current.relative(towardsParent);
                int bit = 1 << towardsParent.getOpposite().get3DDataValue();
                if (parent.equals(worldPosition)) {
                    newFlowMask |= bit;
                    break;
                }
                if ((flowArms.getOrDefault(parent, 0) & bit) != 0) {
                    break;
                }
                flowArms.merge(parent, bit, (a, b) -> a | b);
                current = parent;
            }
        }
        if (mask != lineMask || newFlowMask != flowMask) {
            lineMask = mask;
            flowMask = newFlowMask;
            syncToClients();
        }
        for (Map.Entry<BlockPos, Integer> entry : lit.entrySet()) {
            if (level.getBlockEntity(entry.getKey()) instanceof PipeBlockEntity pipe) {
                Direction from = reached.get(entry.getKey());
                pipe.setPowerLine(linkId, new PipeBlockEntity.PowerLine(color, from.get3DDataValue(), entry.getValue(), flowArms.getOrDefault(entry.getKey(), 0)));
            }
        }
    }

    /** This converter's RGB colour: the last dye it was given, or a neutral white until it's dyed. */
    public int colorRgb() {
        return dyeColor == NO_DYE ? NEUTRAL_COLOR : dyeColor;
    }

    /** Stops every pipe this converter was driving from showing its line — called when it's broken. */
    public void releasePipes() {
        if (level == null || level.isClientSide) {
            return;
        }
        for (BlockPos pos : lit.keySet()) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.removePowerLine(linkId);
            }
        }
        for (BlockPos pos : publishedReach) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.setPowerReached(linkId, false);
            }
        }
        publishedReach.clear();
        lit.clear();
        reached.clear();
        targets.clear();
        lastReceived.clear();
        lineMask = 0;
        flowMask = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID("LinkId", linkId);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.put("ModuleSlot", moduleSlot.serializeNBT(registries));
        tag.put("UpgradeSlots", upgradeSlots.serializeNBT(registries));
        tag.put("ChargeSlot", chargeSlot.serializeNBT(registries));
        tag.putInt(COLOR_KEY, dyeColor);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt(COLOR_KEY, dyeColor);
        tag.putInt("LineMask", lineMask);
        tag.putInt("FlowMask", flowMask);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("LinkId")) {
            linkId = tag.getUUID("LinkId");
        }
        if (tag.contains("UpgradeSlots")) {
            upgradeSlots.deserializeNBT(registries, tag.getCompound("UpgradeSlots"));
        }
        if (tag.contains("ChargeSlot")) {
            chargeSlot.deserializeNBT(registries, tag.getCompound("ChargeSlot"));
        }
        applyUpgrades();
        energy.set(tag.getInt("Energy"));
        dyeColor = tag.contains(COLOR_KEY) ? tag.getInt(COLOR_KEY) : NO_DYE;
        lineMask = tag.getInt("LineMask");
        flowMask = tag.getInt("FlowMask");
        if (tag.contains("ModuleSlot")) {
            moduleSlot.deserializeNBT(registries, tag.getCompound("ModuleSlot"));
        }
    }

    /** Carries the pairing id onto the dropped item, so picking the block up and replacing it keeps its modules working. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        CompoundTag tag = new CompoundTag();
        tag.putUUID(LINK_KEY, linkId);
        tag.putInt(COLOR_KEY, dyeColor);
        builder.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        CustomData data = input.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            if (tag.hasUUID(LINK_KEY)) {
                linkId = tag.getUUID(LINK_KEY);
            }
            if (tag.contains(COLOR_KEY)) {
                dyeColor = tag.getInt(COLOR_KEY);
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.power_converter");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PowerConverterMenu(containerId, playerInventory, this);
    }

    private static final class ConverterEnergy extends EnergyStorage {
        ConverterEnergy() {
            super(BASE_CAPACITY, BASE_RATE, BASE_RATE);
        }

        void configure(int newCapacity, int rate) {
            capacity = newCapacity;
            maxReceive = rate;
            maxExtract = rate;
            energy = Math.min(energy, capacity);
        }

        void set(int amount) {
            energy = Math.max(0, Math.min(capacity, amount));
        }

        void drain(int amount) {
            energy = Math.max(0, energy - amount);
        }
    }

    private record InputOnlyView(ConverterEnergy delegate) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return delegate.receiveEnergy(toReceive, simulate);
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return delegate.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return delegate.getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
