package net.okkara.logicraft.blockentity.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.block.redstone.RedstoneLinkBlock;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.RedstoneLinkMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One end of a redstone channel. As an <b>Input</b> it reads the strongest signal around it and, every
 * few ticks, hands that level to every Output link in reach that holds a Signal Key stamped with this
 * Input's {@link #linkId()}. "In reach" means connected through conductive pipes (see {@link
 * PipeBlockEntity#isSignalConductor()}), found by the same kind of flood fill the Power Converter
 * uses; the pipes along the way draw the same kind of conduit line, in red. As an <b>Output</b> it
 * emits whatever level it was last handed, and falls back to 0 when nothing refreshes it.
 */
public class RedstoneLinkBlockEntity extends BlockEntity implements MenuProvider {

    private static final String LINK_KEY = "LinkId";
    private static final int REFRESH_INTERVAL_TICKS = 10;
    /** How often an Input re-sends an unchanged level, so Outputs know it is still there. */
    private static final int HEARTBEAT_TICKS = 5;
    /** An Output drops back to 0 once nothing has refreshed it for this long. */
    private static final int TIMEOUT_TICKS = 25;
    /** How long the conduit keeps animating after the signal last was above 0, so a fast clock doesn't make it flicker. */
    private static final int FLOW_HOLD_TICKS = 10;
    private static final int MAX_REACH = 1024;
    private static final int LINE_COLOR = 0xE53935;

    private UUID linkId = UUID.randomUUID();

    /**
     * The one key slot. An Input stamps a blank key with its own channel (and takes only blank keys or its own);
     * an Output takes a stamped key and follows that channel.
     */
    private final ItemStackHandler keySlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!(stack.getItem() instanceof SignalKeyItem)) {
                return false;
            }
            UUID channel = SignalLink.get(stack);
            return isOutputMode() ? channel != null : channel == null || channel.equals(linkId);
        }

        @Override
        protected int getStackLimit(int slot, ItemStack stack) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            stampKey();
        }
    };

    /** An Output link in reach of this Input: the link, the pipe it touches, and the side of that pipe it is on. */
    private record Target(BlockPos linkPos, BlockPos pipePos, Direction face) {
    }

    /** Every conductive pipe reached last refresh, mapped to the side the signal arrives from. */
    private final Map<BlockPos, Direction> reached = new HashMap<>();
    private final List<Target> targets = new ArrayList<>();
    /** Pipes on a route from this Input to an Output, mapped to the sides that route leaves through. */
    private final Map<BlockPos, Integer> lit = new HashMap<>();
    private final Set<BlockPos> publishedReach = new HashSet<>();
    private int refreshCooldown;
    private int heartbeat;
    private long lastActiveTick = Long.MIN_VALUE / 2;
    private boolean flowShown;

    private long lastReceived = Long.MIN_VALUE;

    public RedstoneLinkBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REDSTONE_LINK.get(), pos, state);
    }

    public UUID linkId() {
        return linkId;
    }

    public ItemStackHandler keySlot() {
        return keySlot;
    }

    public boolean isOutputMode() {
        return getBlockState().getValue(RedstoneLinkBlock.OUTPUT);
    }

    public int power() {
        return getBlockState().getValue(RedstoneLinkBlock.POWER);
    }

    /** The channel this link is on: its own as an Input, its key's as an Output (null without a stamped key). */
    @Nullable
    public UUID channel() {
        return isOutputMode() ? SignalLink.get(keySlot.getStackInSlot(0)) : linkId;
    }

    /** Input: how many Outputs it is driving. Output: 1 while an Input is feeding it, else 0. */
    public int linkedCount() {
        if (isOutputMode()) {
            return level != null && lastReceived != Long.MIN_VALUE && level.getGameTime() - lastReceived <= TIMEOUT_TICKS ? 1 : 0;
        }
        return targets.size();
    }

    /** Switches between Input and Output; refused while a key is in the slot, since its channel would no longer fit. */
    public boolean toggleMode() {
        if (level == null || level.isClientSide || !keySlot.getStackInSlot(0).isEmpty()) {
            return false;
        }
        release();
        BlockState state = getBlockState();
        level.setBlock(worldPosition, state.setValue(RedstoneLinkBlock.OUTPUT, !state.getValue(RedstoneLinkBlock.OUTPUT))
                .setValue(RedstoneLinkBlock.POWER, 0), Block.UPDATE_ALL);
        lastReceived = Long.MIN_VALUE;
        refreshCooldown = 0;
        return true;
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }
        if (isOutputMode()) {
            tickOutput();
        } else {
            tickInput();
        }
    }

    private void tickOutput() {
        long now = level.getGameTime();
        if (power() > 0) {
            if (lastReceived == Long.MIN_VALUE) {
                lastReceived = now;
            } else if (now - lastReceived > TIMEOUT_TICKS) {
                setPower(0);
            }
        }
    }

    /** Called by the Input driving this Output; ignored unless the key in the slot is for that channel. */
    public void receive(UUID channel, int signal, long now) {
        if (level == null || !isOutputMode() || !SignalLink.isLinkedTo(keySlot.getStackInSlot(0), channel)) {
            return;
        }
        lastReceived = now;
        setPower(signal);
    }

    private void tickInput() {
        long now = level.getGameTime();
        int signal = level.getBestNeighborSignal(worldPosition);
        boolean changed = signal != power();
        if (changed) {
            setPower(signal);
        }
        if (signal > 0) {
            lastActiveTick = now;
        }
        if (--refreshCooldown <= 0) {
            refreshCooldown = REFRESH_INTERVAL_TICKS;
            stampKey();
            refreshReach();
            applyLines(now);
        } else if ((now - lastActiveTick <= FLOW_HOLD_TICKS) != flowShown) {
            applyLines(now);
        }
        if (changed || --heartbeat <= 0) {
            heartbeat = HEARTBEAT_TICKS;
            pushToTargets(signal, now);
        }
    }

    private void pushToTargets(int signal, long now) {
        for (Target target : targets) {
            if (level.isLoaded(target.linkPos()) && level.getBlockEntity(target.linkPos()) instanceof RedstoneLinkBlockEntity output) {
                output.receive(linkId, signal, now);
            }
        }
    }

    private void setPower(int signal) {
        BlockState state = getBlockState();
        if (state.getValue(RedstoneLinkBlock.POWER) != signal) {
            // An Output must notify its neighbours; an Input only needs its own look updated.
            level.setBlock(worldPosition, state.setValue(RedstoneLinkBlock.POWER, signal),
                    state.getValue(RedstoneLinkBlock.OUTPUT) ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS);
        }
    }

    private void stampKey() {
        ItemStack stack = keySlot.getStackInSlot(0);
        if (!stack.isEmpty() && level != null && !isOutputMode()) {
            SignalLink.stamp(stack, linkId);
        }
    }

    @Nullable
    private PipeBlockEntity conductorAt(BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof PipeBlockEntity pipe && pipe.isSignalConductor() ? pipe : null;
    }

    private void refreshReach() {
        // Pipes placed before this link only pick up their arm towards it on a neighbour update, so nudge any still missing it.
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
            if (conductorAt(next) instanceof PipeBlockEntity first && !first.isPlugged(dir.getOpposite())) {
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
        for (BlockPos pipePos : reached.keySet()) {
            PipeBlockEntity pipe = level.getBlockEntity(pipePos) instanceof PipeBlockEntity found ? found : null;
            for (Direction dir : Direction.values()) {
                BlockPos neighborPos = pipePos.relative(dir);
                if (pipe == null || neighborPos.equals(worldPosition) || pipe.isPlugged(dir)) {
                    continue;
                }
                if (level.getBlockEntity(neighborPos) instanceof RedstoneLinkBlockEntity other && other.isOutputMode()
                        && SignalLink.isLinkedTo(other.keySlot.getStackInSlot(0), linkId)) {
                    targets.add(new Target(neighborPos, pipePos, dir));
                }
            }
        }

        Map<BlockPos, Integer> newLit = new HashMap<>();
        for (Target target : targets) {
            newLit.merge(target.pipePos(), 1 << target.face().get3DDataValue(), (a, b) -> a | b);
            BlockPos current = target.pipePos();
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

        Set<BlockPos> reachNow = targets.isEmpty() ? Set.of() : reached.keySet();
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

    /** Draws the conduit through every pipe on a route to an Output; its pulses move while the signal is up. */
    private void applyLines(long now) {
        flowShown = now - lastActiveTick <= FLOW_HOLD_TICKS;
        Map<BlockPos, Integer> flowArms = new HashMap<>();
        if (flowShown) {
            for (Target target : targets) {
                flowArms.merge(target.pipePos(), 1 << target.face().get3DDataValue(), (a, b) -> a | b);
                BlockPos current = target.pipePos();
                while (true) {
                    Direction towardsParent = reached.get(current);
                    BlockPos parent = current.relative(towardsParent);
                    if (parent.equals(worldPosition)) {
                        break;
                    }
                    int bit = 1 << towardsParent.getOpposite().get3DDataValue();
                    if ((flowArms.getOrDefault(parent, 0) & bit) != 0) {
                        break;
                    }
                    flowArms.merge(parent, bit, (a, b) -> a | b);
                    current = parent;
                }
            }
        }
        for (Map.Entry<BlockPos, Integer> entry : lit.entrySet()) {
            if (level.getBlockEntity(entry.getKey()) instanceof PipeBlockEntity pipe) {
                Direction from = reached.get(entry.getKey());
                pipe.setPowerLine(linkId, new PipeBlockEntity.PowerLine(LINE_COLOR, from.get3DDataValue(), entry.getValue(),
                        flowArms.getOrDefault(entry.getKey(), 0)));
            }
        }
    }

    /** Stops every pipe this link was driving from showing its line, and lets its Outputs go quiet — called when it is broken or switched. */
    public void release() {
        if (level == null || level.isClientSide) {
            return;
        }
        for (Target target : targets) {
            if (level.isLoaded(target.linkPos()) && level.getBlockEntity(target.linkPos()) instanceof RedstoneLinkBlockEntity output) {
                output.receive(linkId, 0, level.getGameTime());
            }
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
        flowShown = false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID(LINK_KEY, linkId);
        tag.put("KeySlot", keySlot.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID(LINK_KEY)) {
            linkId = tag.getUUID(LINK_KEY);
        }
        if (tag.contains("KeySlot")) {
            keySlot.deserializeNBT(registries, tag.getCompound("KeySlot"));
        }
    }

    /** Carries the channel onto the dropped item, so picking an Input up and replacing it keeps its keys working. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        CompoundTag tag = new CompoundTag();
        tag.putUUID(LINK_KEY, linkId);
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
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.redstone_link");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new RedstoneLinkMenu(containerId, playerInventory, this);
    }
}
