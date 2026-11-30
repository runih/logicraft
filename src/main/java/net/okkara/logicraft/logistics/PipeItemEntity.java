package net.okkara.logicraft.logistics;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * Plain {@link ItemEntity} except it never performs vanilla's anti-suffocation escape
 * ({@code moveTowardsClosestSpace}). The pipe tube is solid collision geometry, so vanilla's own
 * {@code ItemEntity.tick()} sees this entity as "stuck in a block" on every single tick and
 * forcibly shoves it toward the nearest open air pocket before {@link PipeItemTransit}'s own
 * velocity gets applied — which is why items never travelled past wherever they first spawned:
 * they were being rescued back out of the pipe every tick instead of moving through it.
 *
 * <p>The server moves it by teleporting it a little every tick (see {@link PipeItemTransit}), so on
 * the client it replaces vanilla's physics tick: it takes each synced position as the new tick
 * position and keeps the previous one, which gives the renderer a clean per-tick path to
 * interpolate. It also tracks a smoothed travel heading so the item turns gently at corners.
 */
public class PipeItemEntity extends ItemEntity {

    private static final float MAX_TURN_DEGREES_PER_TICK = 18.0F;
    private static final double MIN_HEADING_SPEED_SQR = 1.0E-6;

    private double syncedX;
    private double syncedY;
    private double syncedZ;
    private boolean hasSyncedPosition;
    private static final String TRANSIT_KEY = "LogiCraftTransit";

    private boolean transitManaged;
    /** The transit driving this entity; its state is saved with the entity so the trip survives unloads and restarts. */
    @Nullable
    private PipeItemTransit transit;
    @Nullable
    private CompoundTag savedTransit;
    private float heading;
    private float previousHeading;
    private boolean hasHeading;

    public PipeItemEntity(EntityType<? extends ItemEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected void moveTowardsClosestSpace(double x, double y, double z) {
        // Intentionally does nothing — see class javadoc.
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!level().isClientSide) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
            return;
        }
        syncedX = x;
        syncedY = y;
        syncedZ = z;
        hasSyncedPosition = true;
    }

    /** Called once a {@link PipeItemTransit} is driving this entity. A freshly loaded carrier is unmanaged until its saved transit is resumed. */
    void attach(PipeItemTransit transit) {
        this.transit = transit;
        this.transitManaged = true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (transit != null) {
            tag.put(TRANSIT_KEY, transit.save());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        savedTransit = tag.contains(TRANSIT_KEY) ? tag.getCompound(TRANSIT_KEY) : null;
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            if (!transitManaged) {
                if (savedTransit != null && level() instanceof ServerLevel serverLevel && resumeSavedTransit(serverLevel)) {
                    return;
                }
                releaseOrphan();
                return;
            }
            super.tick();
            return;
        }
        xo = getX();
        yo = getY();
        zo = getZ();
        xOld = xo;
        yOld = yo;
        zOld = zo;
        if (hasSyncedPosition) {
            setPos(syncedX, syncedY, syncedZ);
        }
        previousHeading = heading;
        double dx = getX() - xo;
        double dz = getZ() - zo;
        if (dx * dx + dz * dz > MIN_HEADING_SPEED_SQR) {
            float target = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI));
            if (hasHeading) {
                heading += Mth.clamp(Mth.wrapDegrees(target - heading), -MAX_TURN_DEGREES_PER_TICK, MAX_TURN_DEGREES_PER_TICK);
            } else {
                heading = target;
                previousHeading = target;
                hasHeading = true;
            }
        }
        tickCount++;
    }

    /** Hands the trip saved with this carrier back to the transit system, so it carries on from where it stopped. */
    private boolean resumeSavedTransit(ServerLevel serverLevel) {
        CompoundTag tag = savedTransit;
        savedTransit = null;
        if (tag == null || !tag.contains("Next") || !tag.contains("Current")) {
            return false;
        }
        setNoGravity(true);
        noPhysics = true;
        setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        return LogisticsNetworkManager.get(serverLevel).resumeTransit(this, tag);
    }

    /**
     * A carrier with no saved trip to resume (e.g. from before trips were saved) has nothing driving
     * it and would hang frozen in the pipe. Hand its stack back to the world as a normal dropped
     * item at the pipe instead of losing it.
     */
    private void releaseOrphan() {
        ItemStack stack = getItem();
        if (!stack.isEmpty()) {
            double y = getY() + PipeItemVisuals.VERTICAL_ANCHOR_OFFSET;
            level().addFreshEntity(new ItemEntity(level(), getX(), y, getZ(), stack.copy()));
        }
        discard();
    }

    /** Client-only: the direction of travel in degrees (atan2 of z over x), interpolated between ticks. */
    public float headingDegrees(float partialTicks) {
        return previousHeading + Mth.wrapDegrees(heading - previousHeading) * partialTicks;
    }
}
