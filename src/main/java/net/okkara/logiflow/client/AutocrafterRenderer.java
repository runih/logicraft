package net.okkara.logiflow.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.okkara.logiflow.blockentity.crafting.AutocrafterBlockEntity;

/**
 * Renders the Autocrafter's recipe inside its glass-walled shell, stacked top to bottom so it
 * reads as one composition looking in through any glass side: the 3x3 grid lying flat near the
 * top (a real item at full brightness where one's actually present, a dimmed "ghost" of the
 * remembered pattern where it's still missing — same empty/filled distinction the screen's 2D
 * ghosts use), a darker glass divider just beneath it to separate "the recipe" from "the result,"
 * and the result itself slowly spinning in place further down. Right after a craft actually
 * happens ({@link AutocrafterBlockEntity#lastCraftGameTime}), a brief bright pulse travels down
 * from the divider to the result, like a laser marking the moment a new item appears.
 *
 * <p>Everything sits at a fixed depth along whichever horizontal axis {@link
 * net.okkara.logiflow.block.crafting.AutocrafterBlock#FACING} <em>isn't</em> on, since that's the
 * only axis guaranteed to still be glass on at least one end regardless of orientation — the
 * input face and {@code AutocrafterBlock}'s always-solid bottom are the only opaque faces, so
 * every other face (including the one opposite the input) is always see-through.
 */
public class AutocrafterRenderer implements BlockEntityRenderer<AutocrafterBlockEntity> {

    private static final float ITEM_SCALE = 0.26F;
    private static final float RESULT_SCALE = 0.5F;
    private static final float GHOST_ALPHA = 0.38F;
    private static final double CELL_SPACING = 0.22;
    private static final double GRID_Y = 0.84;
    private static final double DIVIDER_Y = 0.70;
    private static final float DIVIDER_WIDTH = 0.86F;
    private static final float DIVIDER_THICKNESS = 0.05F;
    private static final double RESULT_Y = 0.30;
    private static final float RESULT_SPIN_DEGREES_PER_TICK = 1.5F;

    /** How long the creation pulse plays for, in ticks, after {@link AutocrafterBlockEntity#lastCraftGameTime}. */
    private static final int PULSE_DURATION_TICKS = 10;
    private static final double PULSE_TOP_Y = DIVIDER_Y - 0.06;
    private static final double PULSE_BOTTOM_Y = RESULT_Y + 0.12;
    private static final float PULSE_WIDTH = 0.18F;
    private static final float PULSE_HEIGHT = 0.07F;
    /** Full sky+block light, so the pulse reads as genuinely glowing rather than lit by its surroundings. */
    private static final int FULL_BRIGHT = 0xF000F0;

    private final ItemRenderer itemRenderer;
    private final BlockRenderDispatcher blockRenderDispatcher;

    public AutocrafterRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
        this.blockRenderDispatcher = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(AutocrafterBlockEntity autocrafter, float partialTick, PoseStack poseStack,
                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = autocrafter.getLevel();
        if (level == null) {
            return;
        }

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
            // "back" faces, so the column order is flipped here to read correctly from either side
            // of this axis.
            double x = 0.5 + (1 - col) * CELL_SPACING;
            double z = 0.5 + (1 - row) * CELL_SPACING;

            poseStack.pushPose();
            poseStack.translate(x, GRID_Y, z);
            // Lying flat, not standing upright — a block-entity renderer's own transform has no
            // rotation of its own to undo, so this simply tips a normally-vertical FIXED-context
            // item onto its back, face up.
            poseStack.mulPose(Axis.XP.rotationDegrees(90));
            poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
            if (isGhost) {
                RenderSystem.setShaderColor(1F, 1F, 1F, GHOST_ALPHA);
            }
            itemRenderer.renderStatic(display, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    poseStack, bufferSource, level, 0);
            if (isGhost) {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
            poseStack.popPose();
        }

        // A flattened, centered copy of tinted glass — darker than the block's own ordinary glass
        // faces — reads as a divider line separating "the recipe" (above) from "the result" (below)
        // even though nothing here is actually two separate compartments.
        poseStack.pushPose();
        poseStack.translate(0.5, DIVIDER_Y, 0.5);
        poseStack.scale(DIVIDER_WIDTH, DIVIDER_THICKNESS, DIVIDER_WIDTH);
        poseStack.translate(-0.5, -0.5, -0.5);
        blockRenderDispatcher.renderSingleBlock(Blocks.TINTED_GLASS.defaultBlockState(), poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();

        ItemStack result = autocrafter.displayedResult();
        if (result.isEmpty()) {
            return;
        }

        renderCreationPulse(autocrafter, level, partialTick, poseStack, bufferSource);

        float spin = (level.getGameTime() + partialTick) * RESULT_SPIN_DEGREES_PER_TICK % 360;
        poseStack.pushPose();
        poseStack.translate(0.5, RESULT_Y, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.scale(RESULT_SCALE, RESULT_SCALE, RESULT_SCALE);
        itemRenderer.renderStatic(result, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, bufferSource, level, 0);
        poseStack.popPose();
    }

    /**
     * A short, bright flattened-glowstone pulse that travels from just under the divider down to
     * the result over {@link #PULSE_DURATION_TICKS} ticks, starting the instant {@link
     * AutocrafterBlockEntity#lastCraftGameTime} changes — a visual "something was just made" cue,
     * nothing more; it never affects whether a craft can actually happen.
     */
    private void renderCreationPulse(AutocrafterBlockEntity autocrafter, Level level, float partialTick,
                                       PoseStack poseStack, MultiBufferSource bufferSource) {
        long lastCraft = autocrafter.lastCraftGameTime();
        if (lastCraft < 0) {
            return;
        }
        float elapsedTicks = (level.getGameTime() - lastCraft) + partialTick;
        if (elapsedTicks < 0 || elapsedTicks >= PULSE_DURATION_TICKS) {
            return;
        }
        float progress = elapsedTicks / PULSE_DURATION_TICKS;
        double centerY = PULSE_TOP_Y + (PULSE_BOTTOM_Y - PULSE_TOP_Y) * progress;

        poseStack.pushPose();
        poseStack.translate(0.5, centerY, 0.5);
        poseStack.scale(PULSE_WIDTH, PULSE_HEIGHT, PULSE_WIDTH);
        poseStack.translate(-0.5, -0.5, -0.5);
        blockRenderDispatcher.renderSingleBlock(Blocks.GLOWSTONE.defaultBlockState(), poseStack, bufferSource, FULL_BRIGHT, 0);
        poseStack.popPose();
    }
}
