package net.okkara.logiflow.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.block.crafting.AutocrafterBlock;
import net.okkara.logiflow.blockentity.crafting.AutocrafterBlockEntity;

/**
 * Renders the Autocrafter's recipe inside its glass-walled shell: each grid cell as a small item
 * floating in a fixed 3x3 arrangement (a real item at full brightness where one's actually
 * present, a dimmed "ghost" of the remembered pattern where it's still missing — same empty/filled
 * distinction the screen's 2D ghosts use), plus the pattern's result floating larger in front of
 * it, and a second, flat copy of the result near the top so it also reads looking straight down.
 * Deliberately static — no spin or bob like {@code ImprovedCraftingGridRenderer} — since the whole
 * point of this block is to read clearly at a glance, including in a screenshot, for showing a
 * recipe off.
 *
 * <p>The grid/result pair sits on the plane perpendicular to whichever horizontal axis still has
 * glass on <em>both</em> ends — the only axis a viewer can actually look straight along into the
 * block. The input face and its always-solid opposite (the "backplate", see {@code
 * AutocrafterBlock}) take up one horizontal axis, so for a north/south-facing block that's the
 * east/west axis, and for an east/west-facing (or up-facing) block it's the north/south axis.
 * Getting this wrong doesn't just look worse — put the grid on the wrong plane and it renders
 * edge-on, nearly invisible, since items are flat.
 */
public class AutocrafterRenderer implements BlockEntityRenderer<AutocrafterBlockEntity> {

    private static final float ITEM_SCALE = 0.28F;
    private static final float RESULT_SCALE = 0.42F;
    private static final float RESULT_TOP_SCALE = 0.36F;
    private static final float GHOST_ALPHA = 0.38F;
    private static final double CELL_SPACING = 0.22;
    private static final double GRID_DEPTH = 0.32;
    private static final double RESULT_DEPTH = 0.72;
    private static final double RESULT_TOP_Y = 0.8;

    private final ItemRenderer itemRenderer;

    public AutocrafterRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(AutocrafterBlockEntity autocrafter, float partialTick, PoseStack poseStack,
                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (autocrafter.getLevel() == null) {
            return;
        }

        // North/south-facing reserves the north/south faces for input+backplate, so the grid has
        // to spread across east/west (and height) instead to stay visible through the remaining
        // glass; every other facing keeps the original north/south-viewable layout.
        boolean columnsAlongZ = autocrafter.getBlockState().getValue(AutocrafterBlock.FACING).getAxis() == Direction.Axis.Z;

        NonNullList<ItemStack> grid = autocrafter.grid();
        NonNullList<ItemStack> template = autocrafter.slotTemplate();

        for (int i = 0; i < grid.size(); i++) {
            ItemStack real = grid.get(i);
            ItemStack ghost = template.get(i);
            boolean isGhost = real.isEmpty();
            ItemStack display = isGhost ? ghost : real;
            if (display.isEmpty()) {
                continue;
            }

            int col = i % 3;
            int row = i / 3;
            // (1 - col), not (col - 1): a flat item icon reads mirrored from the side its texture's
            // "back" faces, so the column order is flipped here to read left-to-right correctly
            // from the block's intended viewing side.
            double colOffset = (1 - col) * CELL_SPACING;
            double rowOffset = -(row - 1) * CELL_SPACING;

            double x = columnsAlongZ ? GRID_DEPTH : 0.5 + colOffset;
            double y = 0.5 + rowOffset;
            double z = columnsAlongZ ? 0.5 + colOffset : GRID_DEPTH;

            poseStack.pushPose();
            poseStack.translate(x, y, z);
            poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
            if (isGhost) {
                RenderSystem.setShaderColor(1F, 1F, 1F, GHOST_ALPHA);
            }
            itemRenderer.renderStatic(display, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    poseStack, bufferSource, autocrafter.getLevel(), 0);
            if (isGhost) {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
            poseStack.popPose();
        }

        ItemStack result = autocrafter.displayedResult();
        if (result.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        if (columnsAlongZ) {
            poseStack.translate(RESULT_DEPTH, 0.5, 0.5);
        } else {
            poseStack.translate(0.5, 0.5, RESULT_DEPTH);
        }
        poseStack.scale(RESULT_SCALE, RESULT_SCALE, RESULT_SCALE);
        itemRenderer.renderStatic(result, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, bufferSource, autocrafter.getLevel(), 0);
        poseStack.popPose();

        // A second, flat-lying copy near the top so the result also reads looking straight down —
        // invisible from outside whenever the top happens to be the solid input face, same as
        // everything else here is simply hidden by whichever faces aren't glass.
        poseStack.pushPose();
        poseStack.translate(0.5, RESULT_TOP_Y, 0.5);
        poseStack.mulPose(Axis.XP.rotationDegrees(90));
        poseStack.scale(RESULT_TOP_SCALE, RESULT_TOP_SCALE, RESULT_TOP_SCALE);
        itemRenderer.renderStatic(result, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, bufferSource, autocrafter.getLevel(), 0);
        poseStack.popPose();
    }
}
