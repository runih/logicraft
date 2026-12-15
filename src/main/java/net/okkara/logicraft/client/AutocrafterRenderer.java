package net.okkara.logicraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.okkara.logicraft.blockentity.crafting.AutocrafterBlockEntity;
import org.joml.Matrix4f;

/**
 * Renders the Autocrafter's recipe inside its glass-walled shell, stacked top to bottom so it
 * reads as one composition looking in through any glass side: the 3x3 grid lying flat near the
 * top (a real item at full brightness where one's actually present, a dimmed "ghost" of the
 * remembered pattern where it's still missing — same empty/filled distinction the screen's 2D
 * ghosts use), a darker glass divider just beneath it — drawn with a 3x3 grid of glowing lines so it
 * reads as a crafting grid — to separate "the recipe" from "the result," and the result itself
 * slowly spinning in place further down. Right after a craft actually happens ({@link
 * AutocrafterBlockEntity#lastCraftGameTime}), a bright scan plane sweeps from the top of the block
 * to the bottom, like the recipe being scanned and the item created.
 *
 * <p>Every face is glass, so the whole composition is visible from any side. The layout is turned
 * about the vertical axis by the block's own {@link AutocrafterBlockEntity#layoutTurns} (set from the
 * GUI), easing round when it changes.
 *
 * <p>Wherever a pipe reaches the block, a docking port is drawn on that face by {@link
 * PipePortRenderer}, shared with every other machine; its light packets flow out again whenever a
 * craft completes.
 */
public class AutocrafterRenderer implements BlockEntityRenderer<AutocrafterBlockEntity> {

    static final float ITEM_SCALE = 0.26F;
    static final float RESULT_SCALE = 0.5F;
    private static final float GHOST_ALPHA = 0.38F;
    static final double CELL_SPACING = 0.22;
    static final double GRID_Y = 0.84;
    static final double DIVIDER_Y = 0.70;
    static final float DIVIDER_WIDTH = 0.86F;
    static final float DIVIDER_THICKNESS = 0.05F;
    static final double RESULT_Y = 0.30;
    static final float RESULT_SPIN_DEGREES_PER_TICK = 1.5F;

    /** How long the scan sweep plays for, in ticks, after {@link AutocrafterBlockEntity#lastCraftGameTime}. */
    private static final int PULSE_DURATION_TICKS = 16;
    /** The sweep covers the whole interior: from just under the top of the block to just above its floor. */
    private static final float SCAN_TOP_Y = 0.97F;
    private static final float SCAN_BOTTOM_Y = 0.05F;
    private static final float SCAN_MIN = 0.03F;
    private static final float SCAN_MAX = 0.97F;
    /** How far the fading "already scanned" glow trails behind the leading plane. */
    private static final float SCAN_TRAIL = 0.16F;
    private static final float DIVIDER_GRID_LINE = 0.012F;
    private static final float DIVIDER_GRID_INSET = 0.003F;

    private static final int BUFFER_MAX_MINIS = 16;
    private static final float BUFFER_MINI_SCALE = 0.15F;
    private static final double BUFFER_MINI_SPACING = 0.17;
    private static final double BUFFER_FLOOR_Y = 0.12;
    private static final double BUFFER_LABEL_Y = 0.52;

    static final int CELL_NONE = 0;
    static final int CELL_STOCKED = 1;
    static final int CELL_MISSING = 2;

    static final float GRID_TURN_DEGREES = 90F;
    /** Counter-clockwise seen from above; the Autocrafter's own layout is the shared one turned once more, then by its own turn count. */
    private static final float AUTOCRAFTER_BASE_TURN_DEGREES = 90F;

    private final ItemRenderer itemRenderer;
    private final BlockRenderDispatcher blockRenderDispatcher;
    private final Font font;

    public AutocrafterRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
        this.blockRenderDispatcher = context.getBlockRenderDispatcher();
        this.font = context.getFont();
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

        float time = level.getGameTime() + partialTick;
        boolean crafting = autocrafter.lastCraftGameTime() >= 0
                && time - autocrafter.lastCraftGameTime() >= 0 && time - autocrafter.lastCraftGameTime() < PULSE_DURATION_TICKS;
        PipePortRenderer.render(autocrafter, partialTick, poseStack, bufferSource, packedLight, crafting, PipePortRenderer.DEFAULT_COLOR);

        // The Autocrafter's recipe layout is turned one more quarter turn counter-clockwise than the
        // shared layout the Improved Crafting Grid uses, plus the turns chosen in its GUI, so the
        // whole grid is rotated about the block's centre.
        poseStack.pushPose();
        poseStack.translate(0.5, 0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(AUTOCRAFTER_BASE_TURN_DEGREES + 90F * autocrafter.animatedLayoutTurns(time)));
        poseStack.translate(-0.5, 0, -0.5);

        for (int i = 0; i < grid.size(); i++) {
            ItemStack real = grid.get(i);
            ItemStack ghost = template.get(i);
            boolean isGhost = real.isEmpty();
            ItemStack display = isGhost ? ghost : real;
            if (display.isEmpty()) {
                continue;
            }

            poseStack.pushPose();
            poseStack.translate(cellX(i), GRID_Y, cellZ(i));
            poseStack.mulPose(Axis.YP.rotationDegrees(GRID_TURN_DEGREES));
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

        renderDividerGrid(grid, poseStack, bufferSource);
        poseStack.popPose();

        renderBufferIndicator(autocrafter.outputStack(), level, poseStack, bufferSource, packedLight, packedOverlay);

        ItemStack result = autocrafter.displayedResult();
        if (result.isEmpty()) {
            return;
        }

        renderScanSweep(autocrafter.lastCraftGameTime(), level, partialTick, poseStack, bufferSource);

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
     * (1 - col), not (col - 1): a flat item icon reads mirrored from the side its texture's "back"
     * faces. The result is then turned 90 degrees counter-clockwise: (dx, dz) becomes (dz, -dx).
     */
    static double cellX(int slot) {
        return 0.5 + (1 - slot / 3) * CELL_SPACING;
    }

    static double cellZ(int slot) {
        return 0.5 - (1 - slot % 3) * CELL_SPACING;
    }

    /**
     * Shows what's still waiting in the output buffer: one small flat copy of the item on the
     * floor per remaining item (up to {@link #BUFFER_MAX_MINIS}), plus an "xN" label floating above
     * the result with the exact count — so a craft that made 9 nuggets visibly drains as they're taken out.
     */
    private void renderBufferIndicator(ItemStack buffered, Level level, PoseStack poseStack,
                                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (buffered.isEmpty()) {
            return;
        }
        int count = buffered.getCount();
        int minis = Math.min(count, BUFFER_MAX_MINIS);
        for (int i = 0; i < minis; i++) {
            int col = i % 4;
            int row = i / 4;
            poseStack.pushPose();
            poseStack.translate(0.5 + (1.5 - col) * BUFFER_MINI_SPACING, BUFFER_FLOOR_Y, 0.5 + (1.5 - row) * BUFFER_MINI_SPACING);
            poseStack.mulPose(Axis.XP.rotationDegrees(90));
            poseStack.scale(BUFFER_MINI_SCALE, BUFFER_MINI_SCALE, BUFFER_MINI_SCALE);
            itemRenderer.renderStatic(buffered, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }

        if (count > 1) {
            Component label = Component.literal("x" + count);
            poseStack.pushPose();
            poseStack.translate(0.5, BUFFER_LABEL_Y, 0.5);
            poseStack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
            poseStack.scale(-0.02F, -0.02F, 0.02F);
            font.drawInBatch(label, -font.width(label) / 2F, 0, 0xFFFFFFFF, false, poseStack.last().pose(),
                    bufferSource, Font.DisplayMode.SEE_THROUGH, 0x66000000, 0xF000F0);
            poseStack.popPose();
        }
    }

    /**
     * A 3x3 grid of thin glowing lines laid on both faces of the divider, lined up with the item
     * cells above it, so the divider reads as a crafting grid rather than a plain glass slab. Each
     * cell whose slot actually holds an item is also filled in green, so you can see at a glance
     * how close the recipe is to being fully stocked.
     */
    static void renderDividerGrid(NonNullList<ItemStack> grid, PoseStack poseStack, MultiBufferSource bufferSource) {
        int[] cells = new int[grid.size()];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = grid.get(i).isEmpty() ? CELL_NONE : CELL_STOCKED;
        }
        renderDividerGrid(cells, poseStack, bufferSource);
    }

    /** {@code cells} holds one {@code CELL_*} value per slot: nothing, filled green, or filled red. */
    static void renderDividerGrid(int[] cells, PoseStack poseStack, MultiBufferSource bufferSource) {
        Matrix4f pose = poseStack.last().pose();
        float half = (float) (CELL_SPACING * 1.5);
        float topY = (float) DIVIDER_Y + DIVIDER_THICKNESS / 2 + DIVIDER_GRID_INSET;
        float bottomY = (float) DIVIDER_Y - DIVIDER_THICKNESS / 2 - DIVIDER_GRID_INSET;
        float halfLine = DIVIDER_GRID_LINE / 2;

        float cellHalf = (float) (CELL_SPACING / 2) - halfLine;
        VertexConsumer fill = bufferSource.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == CELL_NONE) {
                continue;
            }
            float cx = (float) cellX(i);
            float cz = (float) cellZ(i);
            boolean missing = cells[i] == CELL_MISSING;
            float r = missing ? 0.85F : 0.12F;
            float g = missing ? 0.12F : 0.62F;
            float b = missing ? 0.12F : 0.25F;
            float a = missing ? 0.32F : 0.22F;
            // Normal alpha blending (not the additive glow of the lines), so it reads as a solid tint rather than a bright flare.
            flatQuad(fill, pose, topY + 0.001F, cx - cellHalf, cx + cellHalf, cz - cellHalf, cz + cellHalf, r, g, b, a);
            flatQuad(fill, pose, bottomY - 0.001F, cx - cellHalf, cx + cellHalf, cz - cellHalf, cz + cellHalf, r, g, b, a);
        }
        // Fetching the glow buffer after the blended fill flushes the fill first, so the lines draw on top of it.
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());

        for (int i = 0; i <= 3; i++) {
            float offset = (float) (-half + i * CELL_SPACING);
            for (float y : new float[] {topY, bottomY}) {
                // line running along X, then along Z
                horizontalQuad(consumer, pose, y, 0.5F - half, 0.5F + half, 0.5F + offset - halfLine, 0.5F + offset + halfLine, 0.55F, 0.95F, 0.9F, 0.55F);
                horizontalQuad(consumer, pose, y, 0.5F + offset - halfLine, 0.5F + offset + halfLine, 0.5F - half, 0.5F + half, 0.55F, 0.95F, 0.9F, 0.55F);
            }
        }
    }

    /**
     * A bright scan plane covering the whole interior that sweeps from the top of the block to the
     * bottom over {@link #PULSE_DURATION_TICKS} ticks, trailing a fading glow up the four inner
     * walls behind it — like the recipe being scanned and the item being built — starting the
     * instant the given craft time changes. A visual cue only; it never
     * affects whether a craft can actually happen.
     */
    static void renderScanSweep(long lastCraft, Level level, float partialTick,
                                 PoseStack poseStack, MultiBufferSource bufferSource) {
        if (lastCraft < 0) {
            return;
        }
        float elapsedTicks = (level.getGameTime() - lastCraft) + partialTick;
        if (elapsedTicks < 0 || elapsedTicks >= PULSE_DURATION_TICKS) {
            return;
        }
        float progress = elapsedTicks / PULSE_DURATION_TICKS;
        float y = SCAN_TOP_Y + (SCAN_BOTTOM_Y - SCAN_TOP_Y) * progress;
        float trailTop = Math.min(SCAN_TOP_Y, y + SCAN_TRAIL);
        // Fades out over the last stretch so it doesn't just pop off at the floor.
        float fade = progress > 0.85F ? (1F - progress) / 0.15F : 1F;

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
        Matrix4f pose = poseStack.last().pose();

        // The leading plane itself: a thin hot core with a wider, softer halo around it.
        horizontalQuad(consumer, pose, y, SCAN_MIN, SCAN_MAX, SCAN_MIN, SCAN_MAX, 0.75F, 1F, 1F, 0.8F * fade);
        horizontalQuad(consumer, pose, y + 0.012F, SCAN_MIN, SCAN_MAX, SCAN_MIN, SCAN_MAX, 0.3F, 0.9F, 1F, 0.35F * fade);
        horizontalQuad(consumer, pose, y - 0.012F, SCAN_MIN, SCAN_MAX, SCAN_MIN, SCAN_MAX, 0.3F, 0.9F, 1F, 0.35F * fade);

        // The trail: a gradient on each inner wall, brightest at the plane and fading upward.
        float a = 0.45F * fade;
        wallQuad(consumer, pose, SCAN_MIN, SCAN_MIN, SCAN_MAX, SCAN_MIN, y, trailTop, a);
        wallQuad(consumer, pose, SCAN_MIN, SCAN_MAX, SCAN_MAX, SCAN_MAX, y, trailTop, a);
        wallQuad(consumer, pose, SCAN_MIN, SCAN_MIN, SCAN_MIN, SCAN_MAX, y, trailTop, a);
        wallQuad(consumer, pose, SCAN_MAX, SCAN_MIN, SCAN_MAX, SCAN_MAX, y, trailTop, a);
    }

    /** A flat quad at height {@code y}, single winding — for render types that don't cull. */
    private static void flatQuad(VertexConsumer consumer, Matrix4f pose, float y,
                                  float x1, float x2, float z1, float z2,
                                  float r, float g, float b, float a) {
        vertex(consumer, pose, x1, y, z1, r, g, b, a);
        vertex(consumer, pose, x1, y, z2, r, g, b, a);
        vertex(consumer, pose, x2, y, z2, r, g, b, a);
        vertex(consumer, pose, x2, y, z1, r, g, b, a);
    }

    /** A flat quad at height {@code y}, emitted with both windings so culling never hides it. */
    static void horizontalQuad(VertexConsumer consumer, Matrix4f pose, float y,
                                        float x1, float x2, float z1, float z2,
                                        float r, float g, float b, float a) {
        vertex(consumer, pose, x1, y, z1, r, g, b, a);
        vertex(consumer, pose, x1, y, z2, r, g, b, a);
        vertex(consumer, pose, x2, y, z2, r, g, b, a);
        vertex(consumer, pose, x2, y, z1, r, g, b, a);
        vertex(consumer, pose, x2, y, z1, r, g, b, a);
        vertex(consumer, pose, x2, y, z2, r, g, b, a);
        vertex(consumer, pose, x1, y, z2, r, g, b, a);
        vertex(consumer, pose, x1, y, z1, r, g, b, a);
    }

    /** A vertical quad between two floor points, bright at {@code yBottom} and transparent at {@code yTop}; both windings. */
    private static void wallQuad(VertexConsumer consumer, Matrix4f pose, float x1, float z1, float x2, float z2,
                                  float yBottom, float yTop, float alpha) {
        vertex(consumer, pose, x1, yBottom, z1, 0.4F, 0.9F, 1F, alpha);
        vertex(consumer, pose, x2, yBottom, z2, 0.4F, 0.9F, 1F, alpha);
        vertex(consumer, pose, x2, yTop, z2, 0.4F, 0.9F, 1F, 0F);
        vertex(consumer, pose, x1, yTop, z1, 0.4F, 0.9F, 1F, 0F);
        vertex(consumer, pose, x1, yTop, z1, 0.4F, 0.9F, 1F, 0F);
        vertex(consumer, pose, x2, yTop, z2, 0.4F, 0.9F, 1F, 0F);
        vertex(consumer, pose, x2, yBottom, z2, 0.4F, 0.9F, 1F, alpha);
        vertex(consumer, pose, x1, yBottom, z1, 0.4F, 0.9F, 1F, alpha);
    }

    static void vertex(VertexConsumer consumer, Matrix4f pose, float x, float y, float z,
                                float r, float g, float b, float a) {
        consumer.addVertex(pose, x, y, z).setColor(r, g, b, a);
    }
}
