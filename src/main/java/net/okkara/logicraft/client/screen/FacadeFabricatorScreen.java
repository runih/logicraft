package net.okkara.logicraft.client.screen;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorBlockEntity;
import net.okkara.logicraft.client.FacadePanelRenderer;
import net.okkara.logicraft.item.FacadeMode;
import net.okkara.logicraft.item.FacadeSocket;
import net.okkara.logicraft.menu.FacadeFabricatorMenu;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.registry.ModBlocks;

import java.util.List;

/**
 * Pick how the facades attach (Cover / Seal / Open), see them on a pipe in the preview, and press Create.
 * The preview shows the block in the input slot, or stone when it is empty.
 */
public class FacadeFabricatorScreen extends AbstractContainerScreen<FacadeFabricatorMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int BAR_BG = 0xFF2A2A2A;
    private static final int BAR_BORDER = 0xFF8B8B8B;
    private static final int ENERGY_FILL = 0xFFD9822B;
    private static final int PROGRESS_FILL = 0xFFE0902A;
    private static final int SELECTED_BORDER = 0xFFE0902A;

    private static final int BAR_X = 8;
    private static final int ENERGY_Y = 120;
    private static final int BAR_WIDTH = 160;
    private static final int BAR_HEIGHT = 8;
    private static final int PROGRESS_Y = 94;
    private static final int STYLE_Y = 104;
    private static final int PROGRESS_WIDTH = 96;
    private static final int MODE_Y = 20;
    private static final int MODE_WIDTH = 79;
    private static final int MODE_GAP = 2;
    private static final int DESCRIPTION_Y = 43;
    private static final int PREVIEW_X = 122;
    private static final int PREVIEW_Y = 64;
    private static final int PREVIEW_W = 46;
    private static final int PREVIEW_H = 52;

    private Button createButton;
    private Button styleButton;
    private float previewYaw = 25F;
    private float previewPitch = 22F;
    private float previewZoom = 1F;
    private boolean draggingPreview;
    /** Turns on its own until the player grabs the preview. */
    private boolean autoSpin = true;

    public FacadeFabricatorScreen(FacadeFabricatorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 224;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = FacadeFabricatorMenu.INVENTORY_Y - 10;
        for (FacadeMode mode : FacadeMode.values()) {
            int x = leftPos + BAR_X + mode.ordinal() * (MODE_WIDTH + MODE_GAP);
            addRenderableWidget(Button.builder(mode.displayName(), button -> pressButton(FacadeFabricatorMenu.BUTTON_MODE_BASE + mode.ordinal()))
                    .bounds(x, topPos + MODE_Y, MODE_WIDTH, 18)
                    .tooltip(Tooltip.create(mode.description()))
                    .build());
        }
        styleButton = addRenderableWidget(Button.builder(Component.empty(), button -> pressButton(FacadeFabricatorMenu.BUTTON_STYLE))
                .bounds(leftPos + BAR_X, topPos + STYLE_Y, PROGRESS_WIDTH, 14)
                .tooltip(Tooltip.create(Component.translatable("gui.logicraft.facade_fabricator.style.tooltip")))
                .build());
        createButton = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.facade_fabricator.create"),
                        button -> pressButton(FacadeFabricatorMenu.BUTTON_CREATE))
                .bounds(leftPos + 67, topPos + FacadeFabricatorMenu.SLOT_Y - 2, 33, 20)
                .build());
    }

    private void pressButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        boolean hasBlock = FacadeFabricatorBlockEntity.isFacadeSource(menu.getSlot(0).getItem());
        boolean recraft = FacadeFabricatorBlockEntity.isRecraft(menu.getSlot(0).getItem());
        boolean hasPlug = recraft || !menu.getSlot(1).getItem().isEmpty();
        boolean powered = menu.energyStored() >= FacadeFabricatorBlockEntity.RF_COST;
        styleButton.setMessage(Component.translatable("gui.logicraft.facade_fabricator.style", menu.style().displayName()));
        styleButton.active = menu.mode().hasHole();
        createButton.active = hasBlock && hasPlug && powered && !menu.isCrafting();
        Component tip = menu.isCrafting() ? Component.translatable("gui.logicraft.facade_fabricator.busy")
                : !hasBlock ? Component.translatable("gui.logicraft.facade_fabricator.no_block")
                : !hasPlug ? Component.translatable("gui.logicraft.facade_fabricator.no_plug")
                : !powered ? Component.translatable("gui.logicraft.facade_fabricator.no_power", FacadeFabricatorBlockEntity.RF_COST)
                : recraft ? Component.translatable("gui.logicraft.facade_fabricator.recraft.tooltip", FacadeFabricatorBlockEntity.RF_COST)
                : Component.translatable("gui.logicraft.facade_fabricator.create.tooltip", FacadeFabricatorBlockEntity.RF_COST);
        createButton.setTooltip(Tooltip.create(tip));
        if (autoSpin) {
            previewYaw += 0.5F;
        }
    }

    private boolean overPreview(double mouseX, double mouseY) {
        return mouseX >= leftPos + PREVIEW_X && mouseX < leftPos + PREVIEW_X + PREVIEW_W
                && mouseY >= topPos + PREVIEW_Y && mouseY < topPos + PREVIEW_Y + PREVIEW_H;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && overPreview(mouseX, mouseY)) {
            draggingPreview = true;
            autoSpin = false;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingPreview) {
            previewYaw += (float) dragX * 1.5F;
            previewPitch = Math.max(-80F, Math.min(80F, previewPitch + (float) dragY * 1.5F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingPreview = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (overPreview(mouseX, mouseY)) {
            previewZoom = Math.max(0.6F, Math.min(5F, previewZoom * (scrollY > 0 ? 1.15F : 1F / 1.15F)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF8B8B8B);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF373737);
        }

        FacadeMode mode = menu.mode();
        int selectedX = leftPos + BAR_X + mode.ordinal() * (MODE_WIDTH + MODE_GAP);
        int selectedY = topPos + MODE_Y;
        graphics.renderOutline(selectedX - 1, selectedY - 1, MODE_WIDTH + 2, 20, SELECTED_BORDER);

        List<FormattedCharSequence> lines = font.split(mode.description(), imageWidth - 16);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), leftPos + BAR_X, topPos + DESCRIPTION_Y + i * 9, 0xFFB0B0B0, false);
        }

        int barTop = topPos + PROGRESS_Y;
        drawBar(graphics, leftPos + BAR_X, barTop, PROGRESS_WIDTH,
                PROGRESS_WIDTH * menu.progress() / FacadeFabricatorBlockEntity.CRAFT_TICKS, PROGRESS_FILL);
        drawBar(graphics, leftPos + BAR_X, topPos + ENERGY_Y, BAR_WIDTH,
                (int) ((long) BAR_WIDTH * menu.energyStored() / FacadeFabricatorBlockEntity.ENERGY_CAPACITY), ENERGY_FILL);

        renderPreview(graphics, mode);
    }

    private void drawBar(GuiGraphics graphics, int x, int y, int width, int filled, int color) {
        graphics.fill(x, y, x + width, y + BAR_HEIGHT, BAR_BORDER);
        graphics.fill(x + 1, y + 1, x + width - 1, y + BAR_HEIGHT - 1, BAR_BG);
        graphics.fill(x + 1, y + 1, x + 1 + Math.max(0, Math.min(width - 2, filled)), y + BAR_HEIGHT - 1, color);
    }

    /** A slowly turning pipe run with facades in the selected mode on its free sides, the way it looks in the world. */
    private void renderPreview(GuiGraphics graphics, FacadeMode mode) {
        int x0 = leftPos + PREVIEW_X;
        int y0 = topPos + PREVIEW_Y;
        graphics.fill(x0 - 1, y0 - 1, x0 + PREVIEW_W + 1, y0 + PREVIEW_H + 1, BAR_BORDER);
        graphics.fill(x0, y0, x0 + PREVIEW_W, y0 + PREVIEW_H, 0xFF1A1A1A);

        ItemStack input = menu.getSlot(0).getItem();
        BlockState source = FacadeFabricatorBlockEntity.sourceState(input);
        BlockState facade = source != null ? source : Blocks.STONE.defaultBlockState();
        FacadeSocket socket = new FacadeSocket(menu.style(), FacadeSocket.trimBlockFor(menu.getSlot(2).getItem()));
        BlockState pipe = ModBlocks.BASIC_PIPE.get().defaultBlockState();

        float yaw = previewYaw + (autoSpin ? Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false) * 0.5F : 0F);
        PoseStack pose = graphics.pose();
        graphics.enableScissor(x0, y0, x0 + PREVIEW_W, y0 + PREVIEW_H);
        pose.pushPose();
        pose.translate(x0 + PREVIEW_W / 2F, y0 + PREVIEW_H / 2F, 150);
        float scale = 13F * previewZoom;
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(previewPitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(-1.0F, -1.5F, -0.5F);
        Lighting.setupFor3DItems();
        var buffers = graphics.bufferSource();
        int light = LightTexture.FULL_BRIGHT;
        int overlay = OverlayTexture.NO_OVERLAY;
        var blocks = Minecraft.getInstance().getBlockRenderer();

        // Three pipes stacked, a fourth branching off the middle one; the branch's end and the middle's free sides carry facades.
        BlockState bottom = pipe.setValue(PipeBlock.UP, true);
        BlockState middle = pipe.setValue(PipeBlock.UP, true).setValue(PipeBlock.DOWN, true).setValue(PipeBlock.EAST, true);
        BlockState top = pipe.setValue(PipeBlock.DOWN, true);
        BlockState branch = pipe.setValue(PipeBlock.WEST, true);
        renderPipe(blocks, bottom, 0, 0, pose, buffers, light, overlay);
        renderPipe(blocks, middle, 0, 1, pose, buffers, light, overlay);
        renderPipe(blocks, top, 0, 2, pose, buffers, light, overlay);
        renderPipe(blocks, branch, 1, 1, pose, buffers, light, overlay);
        // Open facades only have a hole where a pipe connects through; everywhere else they are closed.
        FacadeMode closed = FacadeMode.COVER;
        for (int y = 0; y < 3; y++) {
            facadeAt(facade, y == 1 ? mode : closed, Direction.EAST, socket, 0, y, pose, buffers, light, overlay);
            facadeAt(facade, closed, Direction.NORTH, socket, 0, y, pose, buffers, light, overlay);
        }
        graphics.flush();
        Lighting.setupForFlatItems();
        pose.popPose();
        graphics.disableScissor();
    }

    private static void renderPipe(net.minecraft.client.renderer.block.BlockRenderDispatcher blocks, BlockState state, int x, int y,
                                   PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(x, y, 0);
        blocks.renderSingleBlock(state, pose, buffers, light, overlay);
        pose.popPose();
    }

    private static void facadeAt(BlockState facade, FacadeMode mode, Direction side, FacadeSocket socket, int x, int y, PoseStack pose,
                                 net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(x, y, 0);
        FacadePanelRenderer.renderOnSide(facade, mode, socket, side, d -> d == Direction.EAST || d == Direction.NORTH, pose, buffers, light, overlay);
        pose.popPose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int barLeft = leftPos + BAR_X;
        int barTop = topPos + ENERGY_Y;
        if (mouseX >= barLeft && mouseX < barLeft + BAR_WIDTH && mouseY >= barTop && mouseY < barTop + BAR_HEIGHT) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.facade_fabricator.energy",
                    menu.energyStored(), FacadeFabricatorBlockEntity.ENERGY_CAPACITY), mouseX, mouseY);
        }
        if (hoveredSlot != null && hoveredSlot.index == 0 && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.facade_fabricator.input_hint"), mouseX, mouseY);
        }
        if (overPreview(mouseX, mouseY) && !draggingPreview) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.facade_fabricator.preview_hint"), mouseX, mouseY);
        }
        if (hoveredSlot != null && hoveredSlot.index == 1 && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.facade_fabricator.plug_hint"), mouseX, mouseY);
        }
        if (hoveredSlot != null && hoveredSlot.index == 2 && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.facade_fabricator.trim_hint"), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
