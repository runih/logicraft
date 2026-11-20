package net.okkara.logiflow.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.block.pipe.PipeBlock;
import net.okkara.logiflow.blockentity.pipe.PipeBlockEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One item visibly travelling along a pipe network from a supply endpoint to a request endpoint.
 * The stack already left the supply inventory for real when this was created ({@link
 * LogisticsNetwork#beginTransit}) — only the destination insert is deferred until the carrying
 * {@link ItemEntity} finishes the trip, so nothing is double-counted or lost in between.
 *
 * <p>The route isn't fixed up front: at every plain Connection pipe the transit decides its next
 * hop live. A straight run or a dead end has no real choice to make, but an actual junction (3+
 * live links) is picked blind — Connection pipes have no idea which way is "correct". A {@link
 * RoutingPipeBlock} always looks up the real route instead, as long as it currently has power; out
 * of range of any relay, it refuses to forward at all. A broken link mid-route, or nowhere left to
 * go, drops the item on the spot; a destination that can't take it sends it back the way it came;
 * a source that can't take it back either drops it into the world as a last resort.
 */
final class PipeItemTransit {

    private static final double SPEED_PER_TICK = 0.12;
    private static final AtomicLong NEXT_ID = new AtomicLong();

    /** Stable across ticks (unlike list position) — how the Power Controller's requests view lets a player cancel one specific transit. */
    private final long id = NEXT_ID.incrementAndGet();
    private final ItemEntity entity;
    private final BlockPos sourcePipePos;
    private final BlockPos destinationPipePos;
    private final boolean terminal;
    private BlockPos previousPos;
    private BlockPos currentPos;
    private BlockPos nextPos;
    private boolean returning;

    /**
     * @param terminal true for a Withdraw pipe's order: arriving with nowhere to put the stack
     *                 just drops it right there, which is the intended outcome, not a failure to
     *                 route around. False sends a rejected stack back towards the source instead.
     */
    PipeItemTransit(ItemEntity entity, List<BlockPos> initialPath, BlockPos destinationPipePos, boolean terminal) {
        this.entity = entity;
        this.sourcePipePos = initialPath.get(0);
        this.destinationPipePos = destinationPipePos;
        this.terminal = terminal;
        this.previousPos = null;
        this.currentPos = initialPath.get(0);
        this.nextPos = initialPath.get(1);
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

    /** True once a rejected delivery has turned this transit around to head back toward {@link #sourcePipePos}. */
    boolean isReturning() {
        return returning;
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

        Vec3 target = anchorPosition(nextPos);
        Vec3 toTarget = target.subtract(entity.position());
        double distance = toTarget.length();
        if (distance > SPEED_PER_TICK) {
            entity.setDeltaMovement(toTarget.scale(SPEED_PER_TICK / distance));
            return false;
        }

        entity.setPos(target.x, target.y, target.z);
        entity.setDeltaMovement(Vec3.ZERO);
        previousPos = currentPos;
        currentPos = nextPos;
        if (level.getBlockEntity(currentPos) instanceof PipeBlockEntity pipeBE) {
            pipeBE.recordItemsRouted(entity.getItem().getCount());
        }

        BlockPos deliveryTarget = returning ? sourcePipePos : destinationPipePos;
        if (currentPos.equals(deliveryTarget)) {
            return returning ? arriveAtSource(level) : arriveAtDestination(level);
        }

        BlockPos chosen = decideNextHop(level, currentPos, previousPos, deliveryTarget);
        if (chosen == null) {
            dropHere(level, currentPos, entity.getItem());
            entity.discard();
            return true;
        }
        nextPos = chosen;
        return false;
    }

    /**
     * Picks the next pipe to head towards from {@code at}. Returns null if there's nowhere left to
     * send the item at all (a dead network, or no surviving path to the destination) — logging
     * exactly why, since the caller's only remaining option at that point is to drop the item on
     * the spot. Every pipe type except a bare Connection pipe looks up the real route via {@link
     * LogisticsNetwork#pathBetween} — unconditionally, never gated on power at {@code at} itself,
     * since power is only ever spent once when the transfer first commits (see {@link
     * net.okkara.logiflow.blockentity.pipe.PipeTransferLogic}), not re-checked on every hop of a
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
            // Dead end: the only way out is back the way we came.
            forward = List.copyOf(live);
        }
        Direction chosen = forward.size() == 1 ? forward.get(0) : forward.get(level.getRandom().nextInt(forward.size()));
        return at.relative(chosen);
    }

    private void logRoutingFailure(BlockPos at, BlockPos deliveryTarget, String reason) {
        ItemStack stack = entity.getItem();
        LogiFlowMod.LOGGER.warn("LogiFlow: dropping {}x {} at {} while routing toward {} — {}",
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
        IItemHandler destination = network == null ? null : network.inventoryAt(destinationPipePos);
        ItemStack stack = entity.getItem();
        ItemStack leftover = destination == null ? stack : ItemHandlerHelper.insertItemStacked(destination, stack, false);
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
        beginReturnTrip();
        return false;
    }

    /** Tries to hand the returned stack back to the source inventory; drops it for real if even that fails. */
    private boolean arriveAtSource(ServerLevel level) {
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(sourcePipePos);
        IItemHandler source = network == null ? null : network.inventoryAt(sourcePipePos);
        ItemStack stack = entity.getItem();
        ItemStack leftover = source == null ? stack : ItemHandlerHelper.insertItemStacked(source, stack, false);
        if (!leftover.isEmpty()) {
            LogiFlowMod.LOGGER.warn("LogiFlow: dropping {}x {} at {} — rejected by the destination and the source has no room to take it back either",
                    leftover.getCount(), leftover.getHoverName().getString(), sourcePipePos);
        }
        dropHere(level, sourcePipePos, leftover);
        entity.discard();
        return true;
    }

    private void beginReturnTrip() {
        BlockPos retraceTo = previousPos;
        this.previousPos = currentPos;
        this.nextPos = retraceTo;
        this.returning = true;
    }

    private static void dropHere(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        Vec3 dropPos = Vec3.atCenterOf(pos);
        level.addFreshEntity(new ItemEntity(level, dropPos.x, dropPos.y, dropPos.z, stack));
    }
}
