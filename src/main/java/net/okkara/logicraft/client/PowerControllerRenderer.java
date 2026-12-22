package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;

/** Draws the shared docking port on every side where a Provider pipe plugs into the Power Controller. */
public class PowerControllerRenderer implements BlockEntityRenderer<PowerControllerBlockEntity> {

    public PowerControllerRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(PowerControllerBlockEntity controller, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        PipePortRenderer.render(controller, partialTick, poseStack, bufferSource, packedLight, false, PipePortRenderer.DEFAULT_COLOR);
    }
}
