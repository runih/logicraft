package net.okkara.logicraft.blockentity.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.item.SignalKeyItem;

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
import java.util.function.Supplier;

/**
 * The sending half of a redstone channel, shared by every block that can originate one (the Input
 * Redstone Link and the Redstone Logic block). Every few ticks it finds, by flood fill through
 * conductive pipes (see {@link PipeBlockEntity#isSignalConductor()}), the {@link SignalReceiver}s
 * listening to the channel, draws a red conduit line along the pipes leading to them, and hands them
 * the current level.
 */
public final class SignalBroadcaster {

    private static final int REFRESH_INTERVAL_TICKS = 10;
    /** How often an unchanged level is re-sent, so receivers know the sender is still there. */
    private static final int HEARTBEAT_TICKS = 5;
    /** How long the conduit keeps animating after the signal last was above 0, so a fast clock doesn't make it flicker. */
    private static final int FLOW_HOLD_TICKS = 10;
    private static final int MAX_REACH = 1024;

    /** A receiver in reach: its position, the pipe it touches, and the side of that pipe it is on (none when the receiver is that pipe). */
    private record Target(BlockPos linkPos, BlockPos pipePos, @Nullable Direction face) {

        /** The arm bit towards the receiver, 0 when the receiver is the pipe itself. */
        int faceBit() {
            return face == null ? 0 : 1 << face.get3DDataValue();
        }
    }

    private final BlockEntity owner;
    private final Supplier<UUID> channelSource;
    private final Runnable beforeRefresh;
    /** True when the owner is itself a conductive pipe, so the flood fill starts at it instead of at the pipes around it. */
    private final boolean ownerIsPipe;

    private Level level;
    private BlockPos worldPosition;

    /** Every conductive pipe reached last refresh, mapped to the side the signal arrives from. */
    private final Map<BlockPos, Direction> reached = new HashMap<>();
    private final List<Target> targets = new ArrayList<>();
    /** Pipes on a route from the sender to a receiver, mapped to the sides that route leaves through. */
    private final Map<BlockPos, Integer> lit = new HashMap<>();
    private final Set<BlockPos> publishedReach = new HashSet<>();
    private int refreshCooldown;
    private int heartbeat;
    private int lastSignal = -1;
    private long lastActiveTick = Long.MIN_VALUE / 2;
    private boolean flowShown;
    private int lineColor = SignalKeyItem.DEFAULT_COLOR;
    /** The channel last sent on, so {@link #release} can still clean up after the owner has lost it. */
    @Nullable
    private UUID activeChannel;

    public SignalBroadcaster(BlockEntity owner, Supplier<UUID> channelSource, Runnable beforeRefresh) {
        this(owner, channelSource, beforeRefresh, false);
    }

    public SignalBroadcaster(BlockEntity owner, Supplier<UUID> channelSource, Runnable beforeRefresh, boolean ownerIsPipe) {
        this.owner = owner;
        this.channelSource = channelSource;
        this.beforeRefresh = beforeRefresh;
        this.ownerIsPipe = ownerIsPipe;
    }

    /** Sets the colour of the conduit this sender draws; pipes pick up a change within a refresh. */
    public void setColor(int rgb) {
        if (rgb != lineColor) {
            lineColor = rgb;
            refreshCooldown = 0;
        }
    }

    public int receiverCount() {
        return targets.size();
    }

    /** Server tick: sends {@code signal} (0-15) along the channel. */
    public void update(int signal) {
        level = owner.getLevel();
        worldPosition = owner.getBlockPos();
        if (level == null || level.isClientSide) {
            return;
        }
        UUID channel = channelSource.get();
        activeChannel = channel;
        long now = level.getGameTime();
        boolean changed = signal != lastSignal;
        lastSignal = signal;
        if (signal > 0) {
            lastActiveTick = now;
        }
        if (--refreshCooldown <= 0) {
            refreshCooldown = REFRESH_INTERVAL_TICKS;
            beforeRefresh.run();
            refreshReach(channel);
            applyLines(channel, now);
        } else if ((now - lastActiveTick <= FLOW_HOLD_TICKS) != flowShown) {
            applyLines(channel, now);
        }
        if (changed || --heartbeat <= 0) {
            heartbeat = HEARTBEAT_TICKS;
            push(channel, signal, now);
        }
    }

    private void push(UUID channel, int signal, long now) {
        for (Target target : targets) {
            if (level.isLoaded(target.linkPos()) && level.getBlockEntity(target.linkPos()) instanceof SignalReceiver receiver) {
                receiver.receive(channel, signal, now);
            }
        }
    }

    @Nullable
    private PipeBlockEntity conductorAt(BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof PipeBlockEntity pipe && pipe.isSignalConductor() ? pipe : null;
    }

    private void refreshReach(UUID channel) {
        Map<BlockPos, Direction> newReach = new HashMap<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        if (ownerIsPipe) {
            if (conductorAt(worldPosition) != null) {
                newReach.put(worldPosition, null);
                queue.add(worldPosition);
            }
        } else {
            // Pipes placed before this link only pick up their arm towards it on a neighbour update, so nudge any still missing it.
            for (Direction dir : Direction.values()) {
                BlockPos adjacent = worldPosition.relative(dir);
                BlockState adjacentState = level.getBlockState(adjacent);
                if (adjacentState.getBlock() instanceof PipeBlock && !adjacentState.getValue(PipeBlock.propertyFor(dir.getOpposite()))) {
                    PipeBlock.refreshLinks(level, adjacent);
                }
            }
            for (Direction dir : Direction.values()) {
                BlockPos next = worldPosition.relative(dir);
                if (conductorAt(next) instanceof PipeBlockEntity first && !first.blocksLink(dir.getOpposite())) {
                    newReach.put(next, dir.getOpposite());
                    queue.add(next);
                }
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
            if (pipe instanceof SignalReceiver receiver && receiver.listensTo(channel)) {
                targets.add(new Target(pipePos, pipePos, null));
            }
            for (Direction dir : Direction.values()) {
                BlockPos neighborPos = pipePos.relative(dir);
                if (pipe == null || neighborPos.equals(worldPosition) || pipe.blocksLink(dir)) {
                    continue;
                }
                if (level.getBlockEntity(neighborPos) instanceof SignalReceiver receiver && !(receiver instanceof PipeBlockEntity)
                        && receiver.listensTo(channel)) {
                    targets.add(new Target(neighborPos, pipePos, dir));
                }
            }
        }

        Map<BlockPos, Integer> newLit = new HashMap<>();
        for (Target target : targets) {
            newLit.merge(target.pipePos(), target.faceBit(), (a, b) -> a | b);
            BlockPos current = target.pipePos();
            while (true) {
                Direction towardsParent = reached.get(current);
                if (towardsParent == null) {
                    break;
                }
                BlockPos parent = current.relative(towardsParent);
                if (!ownerIsPipe && parent.equals(worldPosition)) {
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
                pipe.removePowerLine(channel);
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
                pipe.setPowerReached(channel, false);
            }
            return true;
        });
        for (BlockPos pos : reachNow) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.setPowerReached(channel, true);
                publishedReach.add(pos);
            }
        }
    }

    /** Draws the conduit through every pipe on a route to an Output; its pulses move while the signal is up. */
    private void applyLines(UUID channel, long now) {
        flowShown = now - lastActiveTick <= FLOW_HOLD_TICKS;
        Map<BlockPos, Integer> flowArms = new HashMap<>();
        if (flowShown) {
            for (Target target : targets) {
                flowArms.merge(target.pipePos(), target.faceBit(), (a, b) -> a | b);
                BlockPos current = target.pipePos();
                while (true) {
                    Direction towardsParent = reached.get(current);
                    if (towardsParent == null) {
                        break;
                    }
                    BlockPos parent = current.relative(towardsParent);
                    if (!ownerIsPipe && parent.equals(worldPosition)) {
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
                pipe.setPowerLine(channel, new PipeBlockEntity.PowerLine(lineColor, from == null ? -1 : from.get3DDataValue(), entry.getValue(),
                        flowArms.getOrDefault(entry.getKey(), 0)));
            }
        }
    }

    /** Stops every pipe this sender was driving from showing its line, and lets its receivers go quiet. */
    public void release() {
        level = owner.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }
        UUID channel = activeChannel;
        if (channel == null) {
            return;
        }
        for (Target target : targets) {
            if (level.isLoaded(target.linkPos()) && level.getBlockEntity(target.linkPos()) instanceof SignalReceiver receiver) {
                receiver.receive(channel, 0, level.getGameTime());
            }
        }
        for (BlockPos pos : lit.keySet()) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.removePowerLine(channel);
            }
        }
        for (BlockPos pos : publishedReach) {
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
                pipe.setPowerReached(channel, false);
            }
        }
        publishedReach.clear();
        lit.clear();
        reached.clear();
        targets.clear();
        flowShown = false;
        activeChannel = null;
        lastSignal = -1;
        refreshCooldown = 0;
    }
}
