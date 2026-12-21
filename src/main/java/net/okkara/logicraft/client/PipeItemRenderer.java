package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.RandomSource;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.logistics.PipeItemEntity;
import net.okkara.logicraft.logistics.PipeItemVisuals;

/**
 * Renders {@link net.okkara.logicraft.registry.ModEntityTypes#PIPE_ITEM} as a small item gliding
 * along the pipe: no vanilla bobbing or spinning, scaled to {@link PipeItemVisuals#VISUAL_SCALE},
 * and turned to face its direction of travel (smoothed by the entity so corners aren't abrupt).
 * The scale pivots around the same local-space point the server-side transit uses to anchor the
 * entity's position, so the shrunk item stays centered on the pipe's core.
 */
public final class PipeItemRenderer extends ItemEntityRenderer {

    private final ItemRenderer itemRenderer;
    private final RandomSource random = RandomSource.create();

    public PipeItemRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
        this.shadowRadius = 0.0F;
    }

    /** An item travelling inside a pipe that is fully covered by facades can't be seen, so it isn't drawn at all. */
    @Override
    public boolean shouldRender(ItemEntity entity, net.minecraft.client.renderer.culling.Frustum frustum, double camX, double camY, double camZ) {
        if (entity instanceof PipeItemEntity && entity.level().getBlockEntity(entity.blockPosition()) instanceof PipeBlockEntity pipe
                && pipe.isFullyCovered()) {
            return false;
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public void render(ItemEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ItemStack stack = entity.getItem();
        random.setSeed(getSeedForItemStack(stack));
        BakedModel model = itemRenderer.getModel(stack, entity.level(), null, entity.getId());
        float pivotY = (float) PipeItemVisuals.VERTICAL_ANCHOR_OFFSET;
        float heading = entity instanceof PipeItemEntity pipeItem ? pipeItem.headingDegrees(partialTicks) : 0.0F;

        poseStack.pushPose();
        poseStack.translate(0, pivotY, 0);
        poseStack.scale(PipeItemVisuals.VISUAL_SCALE, PipeItemVisuals.VISUAL_SCALE, PipeItemVisuals.VISUAL_SCALE);
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0F - heading));
        renderMultipleFromCount(itemRenderer, poseStack, buffer, packedLight, stack, model, model.isGui3d(), random);
        poseStack.popPose();
    }
}
