package net.okkara.logiflow.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.List;

/**
 * One item visibly travelling along a pipe path from a supply endpoint to a request endpoint.
 * The stack already left the supply inventory for real when this was created ({@link
 * LogisticsNetwork#beginTransit}) — only the destination insert is deferred until the carrying
 * {@link ItemEntity} finishes the trip, so nothing is double-counted or lost in between.
 */
final class PipeItemTransit {

    private static final double SPEED_PER_TICK = 0.12;

    /**
     * An entity's position is the BOTTOM of its bounding box, not its center — so anchoring an
     * {@link ItemEntity} straight at a block's center Y would leave it occupying the upper half of
     * the block, entirely above the pipe's thin core (which only spans the middle quarter of the
     * block). Subtracting half the item's height re-centers it on the actual pipe tube instead.
     */
    private static final double VERTICAL_ANCHOR_OFFSET = EntityType.ITEM.getHeight() / 2.0;

    private final ItemEntity entity;
    private final List<BlockPos> path;
    private final BlockPos destinationPipePos;
    private int nextWaypoint = 1;

    PipeItemTransit(ItemEntity entity, List<BlockPos> path, BlockPos destinationPipePos) {
        this.entity = entity;
        this.path = path;
        this.destinationPipePos = destinationPipePos;
    }

    /** Where the carrier entity's position should be so it renders centered on {@code pipePos}'s core. */
    static Vec3 anchorPosition(BlockPos pipePos) {
        Vec3 center = Vec3.atCenterOf(pipePos);
        return new Vec3(center.x, center.y - VERTICAL_ANCHOR_OFFSET, center.z);
    }

    /** @return true once this transit is finished (arrived or its carrier died) and should be dropped. */
    boolean tick(ServerLevel level) {
        if (!entity.isAlive()) {
            return true;
        }

        Vec3 target = anchorPosition(path.get(nextWaypoint));
        Vec3 toTarget = target.subtract(entity.position());
        double distance = toTarget.length();

        if (distance <= SPEED_PER_TICK) {
            entity.setPos(target.x, target.y, target.z);
            entity.setDeltaMovement(Vec3.ZERO);
            nextWaypoint++;
            if (nextWaypoint >= path.size()) {
                complete(level);
                entity.discard();
                return true;
            }
            return false;
        }

        entity.setDeltaMovement(toTarget.scale(SPEED_PER_TICK / distance));
        return false;
    }

    /**
     * Inserts into whatever the destination pipe is attached to right now (re-resolved fresh,
     * never cached — the trip may take a couple of seconds, long enough for topology or the
     * target inventory to have changed). Anything that doesn't fit is dropped as a real item
     * rather than silently deleted.
     */
    private void complete(ServerLevel level) {
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(destinationPipePos);
        IItemHandler destination = network == null ? null : network.inventoryAt(destinationPipePos);
        ItemStack stack = entity.getItem();
        ItemStack leftover = destination == null ? stack : ItemHandlerHelper.insertItemStacked(destination, stack, false);
        if (!leftover.isEmpty()) {
            Vec3 pos = Vec3.atCenterOf(destinationPipePos);
            level.addFreshEntity(new ItemEntity(level, pos.x, pos.y, pos.z, leftover));
        }
    }
}
