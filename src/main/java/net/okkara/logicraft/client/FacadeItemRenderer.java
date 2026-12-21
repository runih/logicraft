package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.item.FacadeItem;

/** Draws a facade item as a thin panel of the block it imitates. */
public class FacadeItemRenderer extends BlockEntityWithoutLevelRenderer {

    public FacadeItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState block = FacadeItem.blockOf(stack);
        poseStack.pushPose();
        poseStack.translate(0, 0, 0.5 - FacadePanelRenderer.THICKNESS / 2);
        FacadePanelRenderer.renderNorthPanel(block == null ? Blocks.STONE.defaultBlockState() : block, FacadeItem.modeOf(stack), FacadeItem.socketOf(stack),
                Direction.NORTH, poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
    }
}
