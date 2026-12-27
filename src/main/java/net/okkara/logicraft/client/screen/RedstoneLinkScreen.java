package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.RedstoneLinkMenu;

import java.util.UUID;

/** Flat-fill GUI in the style of the Power Converter's: the mode button, a 15-step signal gauge and the key slot. */
public class RedstoneLinkScreen extends AbstractContainerScreen<RedstoneLinkMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int CELL_OFF = 0xFF3A1A1A;
    private static final int CELL_BORDER = 0xFF8B8B8B;

    private static final int GAUGE_X = 8;
    private static final int GAUGE_Y = 44;
    private static final int CELL_STEP = 10;

    private static final int SELECTED_BORDER = 0xFFE0902A;
    private static final int MODE_WIDTH = 79;
    private static final int MODE_GAP = 2;

    private Button inputButton;
    private Button outputButton;

    public RedstoneLinkScreen(RedstoneLinkMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 194;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 100;
        inputButton = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.redstone_link.mode_input"), button -> selectMode(false))
                .bounds(leftPos + 8, topPos + 16, MODE_WIDTH, 16)
                .tooltip(Tooltip.create(Component.translatable("gui.logicraft.redstone_link.mode_input_tooltip")))
                .build());
        outputButton = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.redstone_link.mode_output"), button -> selectMode(true))
                .bounds(leftPos + 8 + MODE_WIDTH + MODE_GAP, topPos + 16, MODE_WIDTH, 16)
                .tooltip(Tooltip.create(Component.translatable("gui.logicraft.redstone_link.mode_output_tooltip")))
                .build());
    }

    private void selectMode(boolean output) {
        if (menu.isOutput() != output) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RedstoneLinkMenu.TOGGLE_MODE_BUTTON_ID);
        }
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
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean output = menu.isOutput();
        boolean keyed = menu.slots.get(0).hasItem();
        inputButton.active = !keyed;
        outputButton.active = !keyed;
        super.render(graphics, mouseX, mouseY, partialTick);
        Button selected = output ? outputButton : inputButton;
        graphics.renderOutline(selected.getX() - 1, selected.getY() - 1, selected.getWidth() + 2, selected.getHeight() + 2, SELECTED_BORDER);

        int power = menu.power();
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_link.signal", power), leftPos + GAUGE_X, topPos + 34, 0xFFE0E0E0, false);
        for (int i = 0; i < 15; i++) {
            int x = leftPos + GAUGE_X + i * CELL_STEP;
            int y = topPos + GAUGE_Y;
            graphics.fill(x, y, x + CELL_STEP - 1, y + 10, CELL_BORDER);
            int lit = i < power ? 0xFF000000 | (0x80 + i * 8) << 16 | (0x10 + i * 2) << 8 | 0x10 : CELL_OFF;
            graphics.fill(x + 1, y + 1, x + CELL_STEP - 2, y + 9, lit);
        }

        ItemStack key = menu.slots.get(0).getItem();
        UUID channel = output ? SignalLink.get(key) : menu.linkId();
        Component channelText = channel == null
                ? Component.translatable("gui.logicraft.redstone_link.no_channel")
                : Component.translatable("gui.logicraft.redstone_link.channel", SignalLink.shortId(channel));
        int textX = leftPos + 32;
        graphics.drawString(font, channelText, textX, topPos + 62, 0xFFFF6A5E, false);
        graphics.drawString(font, Component.translatable(output ? "gui.logicraft.redstone_link.receiving" + (menu.linked() > 0 ? "" : "_none")
                : "gui.logicraft.redstone_link.outputs", menu.linked()), textX, topPos + 74, 0xFFB0B0B0, false);
        graphics.drawString(font, Component.translatable(keyed ? "gui.logicraft.redstone_link.hint_locked" : "gui.logicraft.redstone_link.hint"),
                leftPos + 8, topPos + 86, 0xFF808080, false);

        if (hoveredSlot != null && hoveredSlot.index == 0 && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable(output ? "gui.logicraft.redstone_link.key_hint_output" : "gui.logicraft.redstone_link.key_hint_input"),
                    mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
