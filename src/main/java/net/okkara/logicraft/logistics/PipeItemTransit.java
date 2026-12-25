package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeTransferLogic;
import net.okkara.logicraft.item.FluidCapsuleItem;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One item visibly travelling along a pipe network from a provider endpoint to a supply endpoint.
 * The stack already left the supply inventory for real when this was created ({@link
 * LogisticsNetwork#beginTransit}) — only the destination insert is deferred until the carrying
 * {@link ItemEntity} finishes the trip, so nothing is double-counted or lost in between.
 *
 * <p>The route isn't fixed up front: at every plain Connection pipe the transit decides its next
 * hop live. A straight run has no real choice to make, but an actual junction (3+
 * live links) is picked blind — Connection pipes have no idea which way is "correct". A {@link
 * RoutingPipeBlock} always looks up the real route instead, as long as it currently has power; out
 * of range of any relay, it refuses to forward at all. A broken link mid-route, or nowhere left to
 * go, drops the item on the spot; a Connection pipe with no functional link beyond it spills the
 * item out of its open end; a destination that can't take it sends it back the way it came;
 * a source that can't take it back either drops it into the world as a last resort.
 */
final class PipeItemTransit {

    /** 0.05 blocks/tick = one block per second. */
    private static final double BASE_SPEED_PER_TICK = 0.05;
    private static final int MAX_HOPS_PER_TICK = 8;
    private static final double DEAD_END_EJECT_SPEED = 0.1;
    private static final int DEAD_END_PICKUP_DELAY_TICKS = 20;
    private static final int NETWORK_GRACE_TICKS = 600;
    private static final int PARKED_RETRY_TICKS = 20;
    private static final AtomicLong NEXT_ID = new AtomicLong();

    /** Stable across ticks (unlike list position) — how the Power Controller's requests view lets a player cancel one specific transit. */
    private final long id = NEXT_ID.incrementAndGet();
    private final ItemEntity entity;
    private final BlockPos sourcePipePos;
    private BlockPos destinationPipePos;
    /** Set once a rejected delivery has been sent on to an overflow (Terminus) pipe, so it only ever happens once per trip. */
    private boolean overflowed;
    private final boolean terminal;
    private final int totalHops;
    private BlockPos previousPos;
    private BlockPos currentPos;
    private BlockPos nextPos;
    private boolean returning;
    /** Set by the last router the item passed: its Power Upgrade tier decides how fast the stretch to the next one is. */
    private double speed = BASE_SPEED_PER_TICK;
    private boolean speedFromSource;
    /** Only set on a transit restored from disk: ticks to wait for the pipes around it to re-register their network before moving on. */
    private int networkGraceTicks;
    /** Set once a Connection pipe turns out to be a dead end: the item rides on out of the open end and drops there. */
    @Nullable
    private Direction exitDirection;
    /** A Fluid Capsule that can neither be delivered nor go back into its source tank waits at the source pipe instead of being dropped. */
    private boolean parked;
    private int parkedRetryTicks;

    /**
     * @param terminal true for a Request pipe's order: arriving with nowhere to put the stack
     *                 just drops it right there, which is the intended outcome, not a failure to
     *                 route around. False sends a rejected stack back towards the source instead.
     */
    PipeItemTransit(ItemEntity entity, List<BlockPos> initialPath, BlockPos destinationPipePos, boolean terminal) {
        this.entity = entity;
        this.sourcePipePos = initialPath.get(0);
        this.destinationPipePos = destinationPipePos;
        this.terminal = terminal;
        this.totalHops = Math.max(1, initialPath.size() - 1);
        this.previousPos = null;
        this.currentPos = initialPath.get(0);
        this.nextPos = initialPath.get(1);
    }

    private PipeItemTransit(ItemEntity entity, CompoundTag tag) {
        this.entity = entity;
        this.sourcePipePos = BlockPos.of(tag.getLong("Source"));
        this.destinationPipePos = BlockPos.of(tag.getLong("Destination"));
        this.terminal = tag.getBoolean("Terminal");
        this.totalHops = Math.max(1, tag.getInt("TotalHops"));
        this.previousPos = tag.contains("Previous") ? BlockPos.of(tag.getLong("Previous")) : null;
        this.currentPos = BlockPos.of(tag.getLong("Current"));
        this.nextPos = BlockPos.of(tag.getLong("Next"));
        this.returning = tag.getBoolean("Returning");
        this.overflowed = tag.getBoolean("Overflowed");
        this.parked = tag.getBoolean("Parked");
        this.speed = tag.contains("Speed") ? tag.getDouble("Speed") : BASE_SPEED_PER_TICK;
        this.speedFromSource = true;
        this.exitDirection = tag.contains("Exit") ? Direction.byName(tag.getString("Exit")) : null;
        this.networkGraceTicks = NETWORK_GRACE_TICKS;
    }

    /** Rebuilds a transit from {@link #save()} output so a carrier loaded from disk carries on where it stopped. */
    static PipeItemTransit restore(ItemEntity entity, CompoundTag tag) {
        return new PipeItemTransit(entity, tag);
    }

    /** Everything needed to resume this trip after a chunk unload or restart; the carried stack itself is saved by the carrier entity. */
    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Source", sourcePipePos.asLong());
        tag.putLong("Destination", destinationPipePos.asLong());
        tag.putBoolean("Terminal", terminal);
        tag.putInt("TotalHops", totalHops);
        if (previousPos != null) {
            tag.putLong("Previous", previousPos.asLong());
        }
        tag.putLong("Current", currentPos.asLong());
        tag.putLong("Next", nextPos.asLong());
        tag.putBoolean("Returning", returning);
        tag.putDouble("Speed", speed);
        tag.putBoolean("Overflowed", overflowed);
        tag.putBoolean("Parked", parked);
        if (exitDirection != null) {
            tag.putString("Exit", exitDirection.getName());
        }
        return tag;
    }

    /** Where the carrier entity's position should be so it renders centered on {@code pipePos}'s core. */
    static Vec3 anchorPosition(BlockPos pipePos) {
        Vec3 center = Vec3.atCenterOf(pipePos);
        return new Vec3(center.x, center.y - PipeItemVisuals.VERTICAL_ANCHOR_OFFSET, center.z);
    }

    /** Where this transit is currently heading — the source once it's on its way back, so a
     *  failed delivery stops counting against the original destination's in-flight total. */
    BlockPos destinationPipePos() {
        return returning ? sourcePipePos : destinationPipePos;
    }

    /** @see #id */
    long id() {
        return id;
    }

    BlockPos sourcePipePos() {
        return sourcePipePos;
    }

    /** Turns this transit around so it carries its stack back to where it came from instead of on to its destination. */
    void recall() {
        returning = true;
    }

    /** True once a rejected delivery has turned this transit around to head back toward {@link #sourcePipePos}. */
    boolean isReturning() {
        return returning;
    }

    int totalHops() {
        return totalHops;
    }

    /**
     * How far along its current leg this transit is, 0..1: the distance still to go (the rest of
     * the way to the next pipe plus the live route from there to wherever it's heading) against
     * the length of the trip it started with. A reroute that makes the trip longer only ever
     * stretches the denominator, so the value never exceeds 1.
     */
    float progress(LogisticsNetwork network) {
        BlockPos target = returning ? sourcePipePos : destinationPipePos;
        double remaining = entity.position().distanceTo(anchorPosition(nextPos));
        if (exitDirection == null && !nextPos.equals(target)) {
            remaining += Math.max(0, network.pathBetween(nextPos, target).size() - 1);
        }
        double total = Math.max(totalHops, remaining);
        return (float) Math.max(0.0, Math.min(1.0, 1.0 - remaining / total));
    }

    ItemStack currentItem() {
        return entity.getItem();
    }

    /**
     * Drops whatever's currently being carried at this transit's exact in-world position (not
     * snapped to a pipe) and discards the carrier — the Power Controller's requests view uses this
     * to let a player cancel one specific transit, or every transit in a network, without losing
     * the item it was carrying.
     */
    void cancelAndDrop(ServerLevel level) {
        if (!entity.isAlive()) {
            return;
        }
        ItemStack stack = entity.getItem();
        if (!stack.isEmpty()) {
            Vec3 pos = entity.position();
            level.addFreshEntity(new ItemEntity(level, pos.x, pos.y, pos.z, stack));
        }
        entity.discard();
    }

    /** @return true once this transit is finished (arrived, dropped, or its carrier died). */
    boolean tick(ServerLevel level) {
        if (!entity.isAlive()) {
            return true;
        }
        if (networkGraceTicks > 0) {
            // Pipes re-register their network from their own tick after a reload; moving on before that would drop the item.
            if (LogisticsNetworkManager.get(level).networkAt(nextPos) == null) {
                networkGraceTicks--;
                return false;
            }
            networkGraceTicks = 0;
        }

        if (parked) {
            return tickParked(level);
        }

        if (!speedFromSource) {
            speedFromSource = true;
            applyRouterSpeed(level, currentPos);
        }
        double remaining = speed;
        // Leftover movement carries through pipe centres so the item never pauses at a node.
        for (int hops = 0; hops < MAX_HOPS_PER_TICK; hops++) {
            Vec3 target = exitDirection != null ? exitPoint(currentPos, exitDirection) : anchorPosition(nextPos);
            Vec3 position = entity.position();
            Vec3 toTarget = target.subtract(position);
            double distance = toTarget.length();
            if (distance > remaining) {
                Vec3 moved = position.add(toTarget.scale(remaining / distance));
                entity.setPos(moved.x, moved.y, moved.z);
                return false;
            }

            entity.setPos(target.x, target.y, target.z);
            remaining -= distance;

            if (exitDirection != null) {
                dropOutOfOpenEnd(level);
                return true;
            }

            previousPos = currentPos;
            currentPos = nextPos;
            if (level.getBlockEntity(currentPos) instanceof PipeBlockEntity pipeBE) {
                pipeBE.recordItemsRouted(entity.getItem().getCount());
            }
            applyRouterSpeed(level, currentPos);

            BlockPos deliveryTarget = returning ? sourcePipePos : destinationPipePos;
            if (currentPos.equals(deliveryTarget)) {
                if (returning ? arriveAtSource(level) : arriveAtDestination(level)) {
                    return true;
                }
                if (parked) {
                    return false;
                }
                continue;
            }

            BlockPos chosen = decideNextHop(level, currentPos, previousPos, deliveryTarget);
            if (chosen != null) {
                nextPos = chosen;
            } else if (exitDirection == null) {
                dropHere(level, currentPos, entity.getItem());
                entity.discard();
                return true;
            }
        }
        return false;
    }

    /** Routers and function pipes set the pace; bare Connection pipes keep whatever speed the item arrived with. */
    private void applyRouterSpeed(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof RoutingPipeBlockEntity router) {
            speed = router.transitSpeedPerTick();
        }
    }

    /** Where the carrier stops at the pipe's open end before it spills out; the pipe centre if something solid blocks that end. */
    private Vec3 exitPoint(BlockPos pipePos, Direction direction) {
        Vec3 anchor = anchorPosition(pipePos);
        return isOpenEnd(entity.level(), pipePos, direction) ? anchor.relative(direction, 0.5) : anchor;
    }

    private static boolean isOpenEnd(Level level, BlockPos pipePos, Direction direction) {
        BlockPos outside = pipePos.relative(direction);
        return level.getBlockState(outside).getCollisionShape(level, outside).isEmpty();
    }

    private void dropOutOfOpenEnd(ServerLevel level) {
        Vec3 pos = entity.position();
        Direction direction = exitDirection;
        Vec3 push = isOpenEnd(level, currentPos, direction)
                ? new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ()).scale(DEAD_END_EJECT_SPEED)
                : Vec3.ZERO;
        ItemEntity dropped = new ItemEntity(level, pos.x, pos.y, pos.z, entity.getItem(), push.x, push.y, push.z);
        dropped.setPickUpDelay(DEAD_END_PICKUP_DELAY_TICKS);
        level.addFreshEntity(dropped);
        entity.discard();
    }

    /**
     * Picks the next pipe to head towards from {@code at}. Returns null if there's nowhere left to
     * send the item at all (a dead network, or no surviving path to the destination) — logging
     * exactly why, since the caller's only remaining option at that point is to drop the item on
     * the spot. Every pipe type except a bare Connection pipe looks up the real route via {@link
     * LogisticsNetwork#pathBetween} — unconditionally, never gated on power at {@code at} itself,
     * since power is only ever spent once when the transfer first commits (see {@link
     * net.okkara.logicraft.blockentity.pipe.PipeTransferLogic}), not re-checked on every hop of a
     * trip already paid for.
     */
    @Nullable
    private BlockPos decideNextHop(ServerLevel level, BlockPos at, @Nullable BlockPos cameFrom, BlockPos deliveryTarget) {
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(at);
        if (network == null) {
            logRoutingFailure(at, deliveryTarget, "no logistics network registered at this pipe");
            return null;
        }

        if (level.getBlockState(at).getBlock() instanceof PipeBlock pipeBlock && pipeBlock.routesDeterministically()) {
            List<BlockPos> rerouted = network.pathBetween(at, deliveryTarget);
            if (rerouted.size() < 2) {
                logRoutingFailure(at, deliveryTarget, "no pipe path exists from here to the destination");
                return null;
            }
            return rerouted.get(1);
        }

        Set<Direction> live = network.connectionsOf(at);
        if (live.isEmpty()) {
            logRoutingFailure(at, deliveryTarget, "dead end — no live pipe links at all");
            return null;
        }
        Direction cameFromDir = cameFrom == null ? null : directionBetween(at, cameFrom);
        List<Direction> forward = live.stream().filter(d -> !d.equals(cameFromDir)).toList();
        if (forward.isEmpty()) {
            // Dead end: nothing functional beyond this pipe, so the item spills out of its open end.
            exitDirection = cameFromDir == null ? Direction.DOWN : cameFromDir.getOpposite();
            return null;
        }
        Direction chosen = forward.size() == 1 ? forward.get(0) : forward.get(level.getRandom().nextInt(forward.size()));
        return at.relative(chosen);
    }

    private void logRoutingFailure(BlockPos at, BlockPos deliveryTarget, String reason) {
        ItemStack stack = entity.getItem();
        LogiCraftMod.LOGGER.warn("LogiCraft: dropping {}x {} at {} while routing toward {} — {}",
                stack.getCount(), stack.getHoverName().getString(), at, deliveryTarget, reason);
    }

    @Nullable
    private static Direction directionBetween(BlockPos from, BlockPos to) {
        return Direction.fromDelta(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());
    }

    /**
     * Inserts into whatever the destination pipe is attached to right now (re-resolved fresh,
     * never cached — the trip may take a while, long enough for topology or the target inventory
     * to have changed). Whatever doesn't fit — or the whole destination being gone — turns the
     * transit around instead of dropping it there.
     */
    private boolean arriveAtDestination(ServerLevel level) {
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(destinationPipePos);
        if (network != null && level.getBlockEntity(destinationPipePos) instanceof PipeBlockEntity pipeBE
                && pipeBE.dropsDeliveriesIntoWorld()) {
            exitDirection = chooseExitDirection(level, network);
            return false;
        }
        IItemHandler destination = network == null ? null : network.inventoryAt(destinationPipePos);
        ItemStack stack = entity.getItem();
        ItemStack leftover = destination == null ? stack : ItemHandlerHelper.insertItemStacked(destination, stack, false);
        if (terminal) {
            notifyDelivered(level, stack, stack.getCount());
        } else {
            notifyDelivered(level, stack, stack.getCount() - leftover.getCount());
        }
        if (leftover.isEmpty()) {
            entity.discard();
            return true;
        }
        if (terminal) {
            dropHere(level, destinationPipePos, leftover);
            entity.discard();
            return true;
        }
        entity.setItem(leftover);
        if (!overflowed && network != null && FluidCapsuleItem.isCapsule(leftover)
                && redirectCapsule(network, leftover, destinationPipePos)) {
            return false;
        }
        if (!overflowed && network != null && redirectToOverflow(level, network, leftover)) {
            return false;
        }
        beginReturnTrip();
        return false;
    }

    /**
     * A specific Basic destination that turned out to be full (it filled up while this stack was on
     * its way) sends the rest on to a Terminus pipe that takes the item, instead of back to the source.
     */
    private boolean redirectToOverflow(ServerLevel level, LogisticsNetwork network, ItemStack leftover) {
        if (!(level.getBlockEntity(destinationPipePos) instanceof PipeBlockEntity failed) || !failed.isBasicDestinationFor(leftover)) {
            return false;
        }
        BlockPos overflow = PipeTransferLogic.findOverflowDestination(leftover, network, currentPos, destinationPipePos);
        if (overflow == null) {
            return false;
        }
        List<BlockPos> path = network.pathBetween(currentPos, overflow);
        if (path.size() < 2) {
            return false;
        }
        overflowed = true;
        destinationPipePos = overflow;
        nextPos = path.get(1);
        speed = BASE_SPEED_PER_TICK;
        return true;
    }

    private void notifyDelivered(ServerLevel level, ItemStack stack, int count) {
        if (count > 0 && level.getBlockEntity(destinationPipePos) instanceof PipeBlockEntity pipeBE) {
            pipeBE.onItemsDelivered(stack, count);
        }
    }

    /** Keeps going the way the item was travelling if that end is open; otherwise the first open end with no pipe link. */
    private Direction chooseExitDirection(ServerLevel level, LogisticsNetwork network) {
        Direction arrivedFrom = previousPos == null ? null : directionBetween(currentPos, previousPos);
        Direction straight = arrivedFrom == null ? Direction.DOWN : arrivedFrom.getOpposite();
        Set<Direction> linked = network.connectionsOf(currentPos);
        if (!linked.contains(straight) && isOpenEnd(level, currentPos, straight)) {
            return straight;
        }
        for (Direction candidate : Direction.values()) {
            if (!candidate.equals(arrivedFrom) && !linked.contains(candidate) && isOpenEnd(level, currentPos, candidate)) {
                return candidate;
            }
        }
        return straight;
    }

    /** Tries to hand the returned stack back to the source inventory; drops it for real if even that fails. */
    private boolean arriveAtSource(ServerLevel level) {
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(sourcePipePos);
        IItemHandler source = network == null ? null : network.inventoryAt(sourcePipePos);
        ItemStack stack = entity.getItem();
        ItemStack leftover = source == null ? stack : ItemHandlerHelper.insertItemStacked(source, stack, false);
        if (!leftover.isEmpty() && network != null && FluidCapsuleItem.isCapsule(leftover)) {
            // The tank may have refilled while the capsule travelled. Its fluid is never dropped: try another outlet, else wait.
            entity.setItem(leftover);
            if (!redirectCapsule(network, leftover, null)) {
                parked = true;
                parkedRetryTicks = PARKED_RETRY_TICKS;
                nextPos = currentPos;
                return false;
            }
            returning = false;
            return false;
        }
        if (!leftover.isEmpty()) {
            LogiCraftMod.LOGGER.warn("LogiCraft: dropping {}x {} at {} — rejected by the destination and the source has no room to take it back either",
                    leftover.getCount(), leftover.getHoverName().getString(), sourcePipePos);
        }
        dropHere(level, sourcePipePos, leftover);
        entity.discard();
        return true;
    }

    /** Sends a capsule that could not be delivered to another outlet that has room for it; false if there is none. */
    private boolean redirectCapsule(LogisticsNetwork network, ItemStack capsule, @Nullable BlockPos excluded) {
        BlockPos other = PipeTransferLogic.findCapsuleDestination(capsule, network, currentPos, excluded);
        if (other == null) {
            return false;
        }
        List<BlockPos> path = network.pathBetween(currentPos, other);
        if (path.size() < 2) {
            return false;
        }
        overflowed = true;
        destinationPipePos = other;
        nextPos = path.get(1);
        speed = START_SPEED_PER_TICK;
        return true;
    }

    /** Retries the source tank and the other outlets every second until the capsule finds a home; drops it only if its pipe is gone. */
    private boolean tickParked(ServerLevel level) {
        if (--parkedRetryTicks > 0) {
            return false;
        }
        parkedRetryTicks = PARKED_RETRY_TICKS;
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(sourcePipePos);
        if (network == null) {
            if (networkGraceTicks > 0) {
                return false;
            }
            dropHere(level, sourcePipePos, entity.getItem());
            entity.discard();
            return true;
        }
        IItemHandler source = network.inventoryAt(sourcePipePos);
        ItemStack leftover = source == null ? entity.getItem() : ItemHandlerHelper.insertItemStacked(source, entity.getItem(), false);
        if (leftover.isEmpty()) {
            entity.discard();
            return true;
        }
        entity.setItem(leftover);
        if (redirectCapsule(network, leftover, null)) {
            parked = false;
            returning = false;
        }
        return false;
    }

    private void beginReturnTrip() {
        BlockPos retraceTo = previousPos;
        this.previousPos = currentPos;
        this.nextPos = retraceTo;
        this.returning = true;
        this.speed = BASE_SPEED_PER_TICK;
    }

    private static void dropHere(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        Vec3 dropPos = Vec3.atCenterOf(pos);
        level.addFreshEntity(new ItemEntity(level, dropPos.x, dropPos.y, dropPos.z, stack));
    }
}
