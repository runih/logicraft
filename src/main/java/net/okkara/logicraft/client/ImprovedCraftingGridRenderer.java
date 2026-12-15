package net.okkara.logicraft.client;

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
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.block.crafting.ImprovedCraftingGridBlock;
import org.joml.Matrix4f;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;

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

    private static final int FX_DURATION_TICKS = 24;
    private static final int FLASH_DURATION_TICKS = 8;
    private static final int CORE_DURATION_TICKS = 16;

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
        NonNullList<ItemStack> grid = terminal.effectiveGrid();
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
        AutocrafterRenderer.renderDividerGrid(cellStates(terminal), poseStack, bufferSource);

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

        renderLinkFx(terminal, level, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
        AutocrafterRenderer.renderScanSweep(terminal.linkGameTime(), level, partialTick, poseStack, bufferSource);
    }

    /** Green where the buffer still holds the ingredient for a pattern cell, red where it doesn't. */
    private static int[] cellStates(ImprovedCraftingGridBlockEntity terminal) {
        NonNullList<ItemStack> grid = terminal.effectiveGrid();
        ItemStackHandler buffer = terminal.buffer();
        int[] left = new int[buffer.getSlots()];
        for (int slot = 0; slot < left.length; slot++) {
            left[slot] = buffer.getStackInSlot(slot).getCount();
        }
        int[] cells = new int[grid.size()];
        for (int i = 0; i < cells.length; i++) {
            ItemStack wanted = grid.get(i);
            if (wanted.isEmpty()) {
                continue;
            }
            if (terminal.isRealCell(i)) {
                cells[i] = AutocrafterRenderer.CELL_STOCKED;
                continue;
            }
            cells[i] = AutocrafterRenderer.CELL_MISSING;
            for (int slot = 0; slot < left.length; slot++) {
                if (left[slot] > 0 && ItemStack.isSameItemSameComponents(buffer.getStackInSlot(slot), wanted)) {
                    left[slot]--;
                    cells[i] = AutocrafterRenderer.CELL_STOCKED;
                    break;
                }
            }
        }
        return cells;
    }

    /**
     * The attach animation: the old wooden core spins and shrinks away inside the new glass shell,
     * a flash lights the block, two runic rings rise around it, and sparkles spiral upward.
     */
    private void renderLinkFx(ImprovedCraftingGridBlockEntity terminal, Level level, float partialTick,
                               PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        long linkTime = terminal.linkGameTime();
        if (linkTime < 0) {
            return;
        }
        float elapsed = (level.getGameTime() - linkTime) + partialTick;
        if (elapsed < 0 || elapsed >= FX_DURATION_TICKS) {
            return;
        }
        spawnParticles(terminal, level, (int) (level.getGameTime() - linkTime));

        if (elapsed < CORE_DURATION_TICKS) {
            float t = elapsed / CORE_DURATION_TICKS;
            float scale = 0.97F * (1F - t * t);
            poseStack.pushPose();
            poseStack.translate(0.5, 0.5, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(t * 300F));
            poseStack.mulPose(Axis.XP.rotationDegrees(t * 90F));
            poseStack.scale(scale, scale, scale);
            poseStack.translate(-0.5, -0.5, -0.5);
            blockRenderDispatcher.renderSingleBlock(ModBlocks.IMPROVED_CRAFTING_GRID.get().defaultBlockState(),
                    poseStack, bufferSource, packedLight, packedOverlay);
            poseStack.popPose();
        }

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
        Matrix4f pose = poseStack.last().pose();

        if (elapsed < FLASH_DURATION_TICKS) {
            float fade = 1F - elapsed / FLASH_DURATION_TICKS;
            float alpha = 0.7F * fade * fade;
            float lo = -0.004F;
            float hi = 1.004F;
            AutocrafterRenderer.horizontalQuad(consumer, pose, lo, lo, hi, lo, hi, 0.6F, 0.95F, 1F, alpha);
            AutocrafterRenderer.horizontalQuad(consumer, pose, hi, lo, hi, lo, hi, 0.6F, 0.95F, 1F, alpha);
            sideQuad(consumer, pose, lo, lo, hi, lo, alpha);
            sideQuad(consumer, pose, lo, hi, hi, hi, alpha);
            sideQuad(consumer, pose, lo, lo, lo, hi, alpha);
            sideQuad(consumer, pose, hi, lo, hi, hi, alpha);
        }

        float progress = elapsed / FX_DURATION_TICKS;
        float fade = progress > 0.7F ? (1F - progress) / 0.3F : 1F;
        ring(consumer, pose, progress * 1.15F, 0.72F, elapsed * 0.35F, 0.45F, 0.9F, 1F, 0.8F * fade);
        ring(consumer, pose, (1F - progress) * 1.15F, 0.62F, -elapsed * 0.45F, 0.8F, 0.5F, 1F, 0.8F * fade);
        ring(consumer, pose, Math.min(1F, progress * 1.6F) * 1.05F, 0.55F, elapsed * 0.6F, 1F, 0.85F, 1F, 0.55F * fade);
    }

    /** One burst on the first tick, then a spiral of sparkles climbing the block and runes drifting in from above. */
    private static void spawnParticles(ImprovedCraftingGridBlockEntity terminal, Level level, int tick) {
        if (tick == terminal.lastFxTick) {
            return;
        }
        terminal.lastFxTick = tick;
        double cx = terminal.getBlockPos().getX() + 0.5;
        double cy = terminal.getBlockPos().getY();
        double cz = terminal.getBlockPos().getZ() + 0.5;
        RandomSource random = level.random;
        if (tick == 0) {
            for (int i = 0; i < 24; i++) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, cx, cy + 0.5, cz,
                        (random.nextDouble() - 0.5) * 0.5, (random.nextDouble() - 0.5) * 0.5, (random.nextDouble() - 0.5) * 0.5);
            }
        }
        for (int k = 0; k < 4; k++) {
            double angle = tick * 0.55 + k * Math.PI / 2;
            level.addParticle(ParticleTypes.END_ROD, cx + Math.cos(angle) * 0.7, cy + tick / 20.0 + 0.05, cz + Math.sin(angle) * 0.7,
                    0, 0.02, 0);
        }
        for (int k = 0; k < 3; k++) {
            level.addParticle(ParticleTypes.ENCHANT, cx, cy + 1.8, cz,
                    (random.nextDouble() - 0.5) * 1.6, -1.3, (random.nextDouble() - 0.5) * 1.6);
        }
    }

    /**
     * The detach animation, the attach in reverse: the high-tech glass shell cracks outward, spins and
     * collapses into the wooden block (which is already there), while amber rings drain downward and
     * sparks fall back into the block.
     */
    private void renderUnlinkFx(ImprovedCraftingGridBlockEntity terminal, Level level, float partialTick,
                                 PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        long unlinkTime = terminal.unlinkGameTime();
        if (unlinkTime < 0) {
            return;
        }
        float elapsed = (level.getGameTime() - unlinkTime) + partialTick;
        if (elapsed < 0 || elapsed >= FX_DURATION_TICKS) {
            return;
        }
        spawnUnlinkParticles(terminal, level, (int) (level.getGameTime() - unlinkTime));

        float progress = elapsed / FX_DURATION_TICKS;
        if (progress < 1F) {
            // Swells past the block, then shrinks until the wooden block hides it.
            float peak = 0.3F;
            float scale = progress < peak
                    ? 1.02F + 0.38F * (float) Math.sin(progress / peak * Math.PI / 2)
                    : 1.4F - 0.55F * (progress - peak) / (1F - peak);
            if (scale > 0.97F) {
                poseStack.pushPose();
                poseStack.translate(0.5, 0.5, 0.5);
                poseStack.mulPose(Axis.YP.rotationDegrees(-progress * 300F));
                poseStack.mulPose(Axis.XP.rotationDegrees(-progress * 90F));
                poseStack.scale(scale, scale, scale);
                poseStack.translate(-0.5, -0.5, -0.5);
                blockRenderDispatcher.renderSingleBlock(
                        ModBlocks.IMPROVED_CRAFTING_GRID.get().defaultBlockState().setValue(ImprovedCraftingGridBlock.LINKED, true),
                        poseStack, bufferSource, packedLight, packedOverlay);
                poseStack.popPose();
            }
        }

        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
        Matrix4f pose = poseStack.last().pose();

        if (elapsed < FLASH_DURATION_TICKS) {
            float fade = 1F - elapsed / FLASH_DURATION_TICKS;
            float alpha = 0.55F * fade * fade;
            float lo = -0.004F;
            float hi = 1.004F;
            AutocrafterRenderer.horizontalQuad(consumer, pose, lo, lo, hi, lo, hi, 1F, 0.75F, 0.4F, alpha);
            AutocrafterRenderer.horizontalQuad(consumer, pose, hi, lo, hi, lo, hi, 1F, 0.75F, 0.4F, alpha);
        }

        float fade = progress > 0.7F ? (1F - progress) / 0.3F : 1F;
        float shrink = 1F - progress;
        ring(consumer, pose, shrink * 1.15F, 0.55F + 0.5F * shrink, elapsed * 0.45F, 1F, 0.65F, 0.3F, 0.8F * fade);
        ring(consumer, pose, progress * 1.15F, 0.55F + 0.35F * shrink, -elapsed * 0.35F, 0.45F, 0.9F, 1F, 0.7F * fade);
    }

    /** One burst on the first tick, then sparkles spiraling down and inward into the block. */
    private static void spawnUnlinkParticles(ImprovedCraftingGridBlockEntity terminal, Level level, int tick) {
        if (tick == terminal.lastUnlinkFxTick) {
            return;
        }
        terminal.lastUnlinkFxTick = tick;
        double cx = terminal.getBlockPos().getX() + 0.5;
        double cy = terminal.getBlockPos().getY();
        double cz = terminal.getBlockPos().getZ() + 0.5;
        RandomSource random = level.random;
        if (tick == 0) {
            for (int i = 0; i < 20; i++) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, cx, cy + 0.5, cz,
                        (random.nextDouble() - 0.5) * 0.6, (random.nextDouble() - 0.5) * 0.6, (random.nextDouble() - 0.5) * 0.6);
            }
        }
        double radius = 0.75 - tick * 0.02;
        for (int k = 0; k < 4; k++) {
            double angle = -tick * 0.55 + k * Math.PI / 2;
            level.addParticle(ParticleTypes.END_ROD, cx + Math.cos(angle) * radius, cy + 1.0 - tick / 24.0, cz + Math.sin(angle) * radius,
                    -Math.cos(angle) * 0.02, -0.02, -Math.sin(angle) * 0.02);
        }
    }

    /** A flat dashed ring around the block at height {@code y}, both windings; {@code phase} spins the dashes. */
    private static void ring(VertexConsumer consumer, Matrix4f pose, float y, float radius, float phase,
                              float r, float g, float b, float a) {
        int segments = 28;
        float inner = radius - 0.035F;
        float outer = radius + 0.035F;
        for (int i = 0; i < segments; i += 2) {
            double a0 = (i + phase) * Math.PI * 2 / segments;
            double a1 = (i + 1.6 + phase) * Math.PI * 2 / segments;
            float x0i = 0.5F + (float) Math.cos(a0) * inner;
            float z0i = 0.5F + (float) Math.sin(a0) * inner;
            float x0o = 0.5F + (float) Math.cos(a0) * outer;
            float z0o = 0.5F + (float) Math.sin(a0) * outer;
            float x1i = 0.5F + (float) Math.cos(a1) * inner;
            float z1i = 0.5F + (float) Math.sin(a1) * inner;
            float x1o = 0.5F + (float) Math.cos(a1) * outer;
            float z1o = 0.5F + (float) Math.sin(a1) * outer;
            AutocrafterRenderer.vertex(consumer, pose, x0i, y, z0i, r, g, b, a);
            AutocrafterRenderer.vertex(consumer, pose, x0o, y, z0o, r, g, b, a);
            AutocrafterRenderer.vertex(consumer, pose, x1o, y, z1o, r, g, b, a);
            AutocrafterRenderer.vertex(consumer, pose, x1i, y, z1i, r, g, b, a);
            AutocrafterRenderer.vertex(consumer, pose, x1i, y, z1i, r, g, b, a);
            AutocrafterRenderer.vertex(consumer, pose, x1o, y, z1o, r, g, b, a);
            AutocrafterRenderer.vertex(consumer, pose, x0o, y, z0o, r, g, b, a);
            AutocrafterRenderer.vertex(consumer, pose, x0i, y, z0i, r, g, b, a);
        }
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
        PipePortRenderer.render(terminal, partialTick, poseStack, bufferSource, packedLight, false, PipePortRenderer.DEFAULT_COLOR);

        // The block's own packed light is sampled inside the block, so it's near-black unless linked; use the air above too.
        int above = LevelRenderer.getLightColor(level, terminal.getBlockPos().above());
        int own = LevelRenderer.getLightColor(level, terminal.getBlockPos());
        packedLight = LightTexture.pack(
                Math.max(LightTexture.block(above), LightTexture.block(own)),
                Math.max(LightTexture.sky(above), LightTexture.sky(own)));

        NonNullList<ItemStack> grid = terminal.effectiveGrid();
        float age = level.getGameTime() + partialTick;

        if (terminal.getBlockState().getValue(ImprovedCraftingGridBlock.LINKED)) {
            renderLinked(terminal, level, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
            return;
        }
        renderUnlinkFx(terminal, level, partialTick, poseStack, bufferSource, packedLight, packedOverlay);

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
