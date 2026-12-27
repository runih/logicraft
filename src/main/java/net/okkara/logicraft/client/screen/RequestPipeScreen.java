package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.RequestPipeMenu;

/**
 * The Request pipe's terminal: one vanilla-styled panel whose height follows the game window
 * (the item grid gets every row that fits, at least {@link NetworkTerminalPanel#MIN_ROWS}), with a
 * small attached panel on its right for the routing controls. Everything under the title — the
 * Storage / Crafting / Requests tabs, the search box, the grid and the amount controls — is the
 * shared {@link NetworkTerminalPanel}.
 *
 * <p>The Power Upgrade slot is a real slot at the top-right; the player inventory slots are
 * moved to match the fitted height ({@link RequestPipeMenu#layoutPlayerInventory}).
 */
public class RequestPipeScreen extends RoutingPipeScreen<RequestPipeMenu> {

    private static final ResourceLocation UPGRADE_BOLT =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/upgrade_bolt.png");

    private static final int MAIN_WIDTH = NetworkTerminalPanel.WIDTH;
    private static final int SIDE_GAP = 4;
    private static final int SIDE_WIDTH = 92;
    private static final int SIDE_HEIGHT = 108;
    private static final int WINDOW_MARGIN = NetworkTerminalPanel.HUD_CLEARANCE;
    /** Panel height with no grid rows at all: everything above the grid, the controls and the inventory below it. */
    private static final int BASE_HEIGHT = 204;

    private static final int UPGRADE_SLOT_X = RequestPipeMenu.UPGRADE_SLOT_X;
    private static final int UPGRADE_SLOT_Y = RequestPipeMenu.UPGRADE_SLOT_Y;
    private static final int CELL = 18;

    private static final int GREY_TEXT = 0xFF707070;

    /** Created in {@link #init} (the font is not available before), then kept across window resizes. */
    private NetworkTerminalPanel network;
    private int rows = NetworkTerminalPanel.MIN_ROWS;

    public RequestPipeScreen(RequestPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = MAIN_WIDTH + SIDE_GAP + SIDE_WIDTH;
    }

    private int inventoryLabelRowY() {
        return network.amountRowY() + 22;
    }

    @Override
    protected void init() {
        rows = NetworkTerminalPanel.rowsFor(height, WINDOW_MARGIN, BASE_HEIGHT, NetworkTerminalPanel.MIN_ROWS);
        imageHeight = BASE_HEIGHT + rows * CELL;
        super.init();
        if (network == null) {
            network = new NetworkTerminalPanel(font, menu, false, stack -> getTooltipFromItem(minecraft, stack), this::setFocused, this::rebuildWidgets);
        }
        network.init(leftPos, topPos, rows, widget -> addRenderableWidget(widget));
        menu.layoutPlayerInventory(inventoryLabelRowY() + 12);

        int sideX = leftPos + MAIN_WIDTH + SIDE_GAP;
        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustPriority(-1))
                .bounds(sideX + 8, topPos + 20, 12, 14).build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustPriority(1))
                .bounds(sideX + 38, topPos + 20, 12, 14).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.pipe_routes.button"), btn -> openRoutingTable())
                .bounds(sideX + 8, topPos + 54, 76, 14)
                .tooltip(Tooltip.create(Component.translatable("gui.logicraft.pipe_info.view_routing_table")))
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        network.update();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        TerminalPanel.panel(graphics, leftPos, topPos, MAIN_WIDTH, imageHeight);
        TerminalPanel.panel(graphics, leftPos + MAIN_WIDTH + SIDE_GAP, topPos, SIDE_WIDTH, SIDE_HEIGHT);

        TerminalPanel.slot(graphics, leftPos + UPGRADE_SLOT_X - 1, topPos + UPGRADE_SLOT_Y - 1);
        if (!menu.getSlot(RequestPipeMenu.UPGRADE_SLOT).hasItem()) {
            graphics.blit(UPGRADE_BOLT, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y, 0, 0, 16, 16, 16, 16);
        }

        int inventoryTop = inventoryLabelRowY() + 11;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                TerminalPanel.slot(graphics, leftPos + 7 + col * CELL, topPos + inventoryTop + row * CELL);
            }
        }
        for (int col = 0; col < 9; col++) {
            TerminalPanel.slot(graphics, leftPos + 7 + col * CELL, topPos + inventoryTop + 58);
        }

        network.renderBg(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelRowY(), LABEL_COLOR, false);
        network.renderLabels(graphics);

        int sideX = MAIN_WIDTH + SIDE_GAP;
        graphics.drawString(font, Component.translatable("gui.logicraft.pipe_routes.priority"), sideX + 8, 8, LABEL_COLOR, false);
        graphics.drawCenteredString(font, Integer.toString(menu.priority()), sideX + 29, 23, 0xFFFFFFFF);
        graphics.drawString(font, Component.translatable("gui.logicraft.pipe_routes.routed", menu.itemsRouted()),
                sideX + 8, 42, GREY_TEXT, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.pipe_info.power_upgrade"), sideX + 8, 74, 0xFFE0A040, false);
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
        return network.keyPressed(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }
}
