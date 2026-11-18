package net.okkara.logiflow.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import net.okkara.logiflow.logistics.PipeItemVisuals;

/**
 * Renders {@link net.okkara.logiflow.registry.ModEntityTypes#PIPE_ITEM} at {@link
 * PipeItemVisuals#VISUAL_SCALE} instead of a normal dropped item's full size — pivoting the scale
 * around the same local-space point the server-side transit uses to anchor the entity's position,
 * so the shrunk item stays centered on the pipe's core instead of sinking toward its feet.
 */
public final class PipeItemRenderer extends ItemEntityRenderer {

    public PipeItemRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ItemEntity entity, float entityYaw, float partialTicks, PoseStack poseStack,
                        MultiBufferSource buffer, int packedLight) {
        float pivotY = (float) PipeItemVisuals.VERTICAL_ANCHOR_OFFSET;
        poseStack.pushPose();
        poseStack.translate(0, pivotY, 0);
        poseStack.scale(PipeItemVisuals.VISUAL_SCALE, PipeItemVisuals.VISUAL_SCALE, PipeItemVisuals.VISUAL_SCALE);
        poseStack.translate(0, -pivotY, 0);
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        poseStack.popPose();
    }
}
