package net.okkara.logiflow.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.okkara.logiflow.block.crafting.ImprovedCraftingGridBlock;
import org.joml.Matrix4f;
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
    private static final double HOVER_HEIGHT = 1.05;
    private static final double RESULT_HOVER_HEIGHT = 1.55;
    private static final double CELL_SPACING = 0.25;
    private static final double BOB_AMPLITUDE = 0.04;

    private static final int FLASH_DURATION_TICKS = 12;

    private final ItemRenderer itemRenderer;
    private final BlockRenderDispatcher blockRenderDispatcher;

    public ImprovedCraftingGridRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
        this.blockRenderDispatcher = context.getBlockRenderDispatcher();
    }

    /**
     * With a Withdraw pipe attached the block is glass-walled, so the recipe is drawn inside it with
     * the same layout as the Autocrafter (flat grid, glowing divider, spinning result). For a few
     * ticks after the pipe attaches, a flash and a scan sweep play over the block.
     */
    private void renderLinked(ImprovedCraftingGridBlockEntity terminal, Level level, float partialTick,
                               PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        NonNullList<ItemStack> grid = terminal.craftingGrid();
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(AutocrafterRenderer.cellX(i), AutocrafterRenderer.GRID_Y, AutocrafterRenderer.cellZ(i));
            poseStack.mulPose(Axis.YP.rotationDegrees(AutocrafterRenderer.GRID_TURN_DEGREES));
            poseStack.mulPose(Axis.XP.rotationDegrees(90));
            poseStack.scale(AutocrafterRenderer.ITEM_SCALE, AutocrafterRenderer.ITEM_SCALE, AutocrafterRenderer.ITEM_SCALE);
            itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }

        poseStack.pushPose();
        poseStack.translate(0.5, AutocrafterRenderer.DIVIDER_Y, 0.5);
        poseStack.scale(AutocrafterRenderer.DIVIDER_WIDTH, AutocrafterRenderer.DIVIDER_THICKNESS, AutocrafterRenderer.DIVIDER_WIDTH);
        poseStack.translate(-0.5, -0.5, -0.5);
        blockRenderDispatcher.renderSingleBlock(Blocks.TINTED_GLASS.defaultBlockState(), poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
        AutocrafterRenderer.renderDividerGrid(grid, poseStack, bufferSource);

        ItemStack result = terminal.cachedCraftingResult();
        if (!result.isEmpty()) {
            float spin = (level.getGameTime() + partialTick) * AutocrafterRenderer.RESULT_SPIN_DEGREES_PER_TICK % 360;
            poseStack.pushPose();
            poseStack.translate(0.5, AutocrafterRenderer.RESULT_Y, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            poseStack.scale(AutocrafterRenderer.RESULT_SCALE, AutocrafterRenderer.RESULT_SCALE, AutocrafterRenderer.RESULT_SCALE);
            itemRenderer.renderStatic(result, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }

        renderLinkFlash(terminal.linkGameTime(), level, partialTick, poseStack, bufferSource);
        AutocrafterRenderer.renderScanSweep(terminal.linkGameTime(), level, partialTick, poseStack, bufferSource);
    }

    /** A bright shell just outside the block that fades out fast, like the circuitry powering on. */
    private static void renderLinkFlash(long linkTime, Level level, float partialTick,
                                         PoseStack poseStack, MultiBufferSource bufferSource) {
        if (linkTime < 0) {
            return;
        }
        float elapsed = (level.getGameTime() - linkTime) + partialTick;
        if (elapsed < 0 || elapsed >= FLASH_DURATION_TICKS) {
            return;
        }
        float fade = 1F - elapsed / FLASH_DURATION_TICKS;
        float alpha = 0.75F * fade * fade;
        float lo = -0.004F;
        float hi = 1.004F;
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
        Matrix4f pose = poseStack.last().pose();
        AutocrafterRenderer.horizontalQuad(consumer, pose, lo, lo, hi, lo, hi, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.horizontalQuad(consumer, pose, hi, lo, hi, lo, hi, 0.6F, 0.95F, 1F, alpha);
        sideQuad(consumer, pose, lo, lo, hi, lo, alpha);
        sideQuad(consumer, pose, lo, hi, hi, hi, alpha);
        sideQuad(consumer, pose, lo, lo, lo, hi, alpha);
        sideQuad(consumer, pose, hi, lo, hi, hi, alpha);
    }

    /** A full-height vertical quad between two floor points, both windings. */
    private static void sideQuad(VertexConsumer consumer, Matrix4f pose, float x1, float z1, float x2, float z2, float alpha) {
        float lo = -0.004F;
        float hi = 1.004F;
        AutocrafterRenderer.vertex(consumer, pose, x1, lo, z1, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.vertex(consumer, pose, x2, lo, z2, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.vertex(consumer, pose, x2, hi, z2, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.vertex(consumer, pose, x1, hi, z1, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.vertex(consumer, pose, x1, hi, z1, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.vertex(consumer, pose, x2, hi, z2, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.vertex(consumer, pose, x2, lo, z2, 0.6F, 0.95F, 1F, alpha);
        AutocrafterRenderer.vertex(consumer, pose, x1, lo, z1, 0.6F, 0.95F, 1F, alpha);
    }

    @Override
    public void render(ImprovedCraftingGridBlockEntity terminal, float partialTick, PoseStack poseStack,
                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = terminal.getLevel();
        if (level == null) {
            return;
        }

        // The block's own packed light is sampled inside the block, so it's near-black unless linked; use the air above too.
        int above = LevelRenderer.getLightColor(level, terminal.getBlockPos().above());
        int own = LevelRenderer.getLightColor(level, terminal.getBlockPos());
        packedLight = LightTexture.pack(
                Math.max(LightTexture.block(above), LightTexture.block(own)),
                Math.max(LightTexture.sky(above), LightTexture.sky(own)));

        NonNullList<ItemStack> grid = terminal.craftingGrid();
        float age = level.getGameTime() + partialTick;

        if (terminal.getBlockState().getValue(ImprovedCraftingGridBlock.LINKED)) {
            renderLinked(terminal, level, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
            return;
        }

        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.get(i);
            if (stack.isEmpty()) {
                continue;
            }

            int col = i % 3;
            int row = i / 3;
            double x = 0.5 + (col - 1) * CELL_SPACING;
            double z = 0.5 + (row - 1) * CELL_SPACING;

            poseStack.pushPose();
            poseStack.translate(x, HOVER_HEIGHT, z);
            // Lying flat, face up, so the recipe reads like the grid itself when seen from above.
            poseStack.mulPose(Axis.XP.rotationDegrees(-90));
            poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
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
