package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.menu.LogisticsTabletMenu;

/**
 * The Logistics Tablet's terminal: the shared {@link NetworkTerminalPanel} on one vanilla-styled
 * panel whose height follows the game window, with the pipe it delivers to named in the title.
 * There is no inventory or slot of any kind, so nothing but the panel is drawn.
 */
public class LogisticsTabletScreen extends AbstractContainerScreen<LogisticsTabletMenu> {

    private static final int WINDOW_MARGIN = NetworkTerminalPanel.HUD_CLEARANCE;
    private static final int CELL = 18;
    /** Panel height with no grid rows at all: everything above the grid and the controls below it. */
    private static final int BASE_HEIGHT = 110;
    private static final int TITLE_MAX_WIDTH = 124;
    private static final int LABEL_COLOR = 0xFF404040;

    /** Created in {@link #init} (the font is not available before), then kept across window resizes. */
    private NetworkTerminalPanel network;
    private int rows = NetworkTerminalPanel.MIN_ROWS;

    public LogisticsTabletScreen(LogisticsTabletMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = NetworkTerminalPanel.WIDTH;
    }

    @Override
    protected void init() {
        rows = NetworkTerminalPanel.rowsFor(height, WINDOW_MARGIN, BASE_HEIGHT, NetworkTerminalPanel.MIN_ROWS);
        imageHeight = BASE_HEIGHT + rows * CELL;
        super.init();
        if (network == null) {
            network = new NetworkTerminalPanel(font, menu, true, stack -> getTooltipFromItem(minecraft, stack), this::setFocused, this::rebuildWidgets);
        }
        network.init(leftPos, topPos, rows, widget -> addRenderableWidget(widget));
    }

    /** "Tablet → Iron Basic Pipe": the pipe everything ordered here is sent to, by its block name if it's loaded on this side. */
    private Component destinationTitle() {
        BlockPos pos = menu.requestPipePos();
        Component target = minecraft != null && minecraft.level != null && minecraft.level.isLoaded(pos)
                ? minecraft.level.getBlockState(pos).getBlock().getName()
                : Component.literal(pos.toShortString());
        return Component.translatable("gui.logicraft.logistics_tablet.title", target);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        network.update();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        TerminalPanel.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        network.renderBg(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        String text = font.plainSubstrByWidth(destinationTitle().getString(), TITLE_MAX_WIDTH);
        graphics.drawString(font, text, 8, 6, LABEL_COLOR, false);
        network.renderLabels(graphics);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!network.renderTooltip(graphics, mouseX, mouseY)) {
            super.renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return network.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return network.mouseDragged(mouseY) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        network.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return network.mouseScrolled(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return network.keyPressed(keyCode, scanCode, modifiers) || super.keyPressed(keyCode, scanCode, modifiers);
    }
}
