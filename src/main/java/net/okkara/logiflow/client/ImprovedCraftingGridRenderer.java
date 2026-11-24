package net.okkara.logiflow.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;

/**
 * Renders whatever is currently in the persistent 3x3 crafting grid as small items hovering above
 * the block in-world, arranged in the same 3x3 layout as the grid itself, plus the item that grid
 * would currently craft, floating higher and centered above them — all above the block's top
 * face only, nothing from the buffer — so the contents are visible at a glance without opening
 * the screen.
 */
public class ImprovedCraftingGridRenderer implements BlockEntityRenderer<ImprovedCraftingGridBlockEntity> {

    private static final float ITEM_SCALE = 0.4F;
    private static final float RESULT_SCALE = 0.5F;
    private static final double HOVER_HEIGHT = 1.15;
    private static final double RESULT_HOVER_HEIGHT = 1.55;
    private static final double CELL_SPACING = 0.25;
    private static final double BOB_AMPLITUDE = 0.04;

    private final ItemRenderer itemRenderer;

    public ImprovedCraftingGridRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(ImprovedCraftingGridBlockEntity terminal, float partialTick, PoseStack poseStack,
                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = terminal.getLevel();
        if (level == null) {
            return;
        }

        // The block's own packed light is sampled inside an opaque block, so it's near-black; use the air above instead.
        packedLight = LevelRenderer.getLightColor(level, terminal.getBlockPos().above());

        NonNullList<ItemStack> grid = terminal.craftingGrid();
        float age = level.getGameTime() + partialTick;

        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.get(i);
            if (stack.isEmpty()) {
                continue;
            }

            int col = i % 3;
            int row = i / 3;
            double x = 0.5 + (col - 1) * CELL_SPACING;
            double z = 0.5 + (row - 1) * CELL_SPACING;
            double bob = Math.sin((age + i * 11) / 20.0) * BOB_AMPLITUDE;
            float spin = (age * 2 + i * 40) % 360;

            poseStack.pushPose();
            poseStack.translate(x, HOVER_HEIGHT + bob, z);
            poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }

        ItemStack result = terminal.cachedCraftingResult();
        if (!result.isEmpty()) {
            double bob = Math.sin(age / 15.0) * BOB_AMPLITUDE;
            float spin = (age * 1.5F) % 360;

            poseStack.pushPose();
            poseStack.translate(0.5, RESULT_HOVER_HEIGHT + bob, 0.5);
            poseStack.scale(RESULT_SCALE, RESULT_SCALE, RESULT_SCALE);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            itemRenderer.renderStatic(result, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }
    }
}
