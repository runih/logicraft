package net.okkara.logiflow.logistics;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;

/**
 * Plain {@link ItemEntity} except it never performs vanilla's anti-suffocation escape
 * ({@code moveTowardsClosestSpace}). The pipe tube is solid collision geometry, so vanilla's own
 * {@code ItemEntity.tick()} sees this entity as "stuck in a block" on every single tick and
 * forcibly shoves it toward the nearest open air pocket before {@link PipeItemTransit}'s own
 * velocity gets applied — which is why items never travelled past wherever they first spawned:
 * they were being rescued back out of the pipe every tick instead of moving through it.
 * Overriding just this one hook (rather than all of {@code tick()}) leaves every other vanilla
 * behavior — bobbing animation, network sync, merge/despawn guards — untouched.
 */
public class PipeItemEntity extends ItemEntity {

    public PipeItemEntity(EntityType<? extends ItemEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected void moveTowardsClosestSpace(double x, double y, double z) {
        // Intentionally does nothing — see class javadoc.
    }
}
