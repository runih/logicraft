package net.okkara.logicraft.logistics;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;

/**
 * Sizing constants shared between the server-side transit logic ({@link PipeItemTransit}, which
 * anchors the carrier's position) and the client-only {@code PipeItemRenderer} (which scales how
 * it draws) — kept in one public place so the two stay in sync without the renderer needing
 * package-private access into {@link PipeItemTransit} itself.
 */
public final class PipeItemVisuals {

    /**
     * How much smaller than a normal dropped item the carrier renders — the pipes are a thin 4px
     * tube, far narrower than a full-size item icon.
     */
    public static final float VISUAL_SCALE = 0.28F;

    /**
     * An entity's position is the BOTTOM of its bounding box, not its center — so anchoring an
     * {@link ItemEntity} straight at a block's center Y would leave it occupying the upper half of
     * the block, entirely above the pipe's thin core (which only spans the middle quarter of the
     * block). Subtracting half the item's height re-centers it on the actual pipe tube instead,
     * and the renderer pivots its scale transform around this same local-space point so the
     * shrunk item stays centered rather than drifting toward the entity's feet.
     */
    public static final double VERTICAL_ANCHOR_OFFSET = EntityType.ITEM.getHeight() / 2.0;

    private PipeItemVisuals() {
    }
}
