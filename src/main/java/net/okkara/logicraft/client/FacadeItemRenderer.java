package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.item.FacadeItem;

/** Draws a facade item as a thin panel of the block it imitates. */
public class FacadeItemRenderer extends BlockEntityWithoutLevelRenderer {

    public static final float THICKNESS = 2F / 16F;

    public FacadeItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState block = FacadeItem.blockOf(stack);
        poseStack.pushPose();
        poseStack.translate(0, 0, 0.5);
        poseStack.scale(1, 1, THICKNESS);
        poseStack.translate(0, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                block == null ? Blocks.STONE.defaultBlockState() : block, poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
    }
}
