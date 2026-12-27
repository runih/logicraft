package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.util.Mth;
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

    private static final int TRACK_WIDTH = 40;
    private static final int TRACK_HEIGHT = 14;

    private ModeSwitch modeSwitch;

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
        modeSwitch = addRenderableWidget(new ModeSwitch(leftPos + 8, topPos + 16, imageWidth - 16, 16));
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
        modeSwitch.active = !keyed;
        super.render(graphics, mouseX, mouseY, partialTick);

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

    /** Input on the left, Output on the right, with a knob that slides to the active side. Clicking anywhere on it flips the mode. */
    private final class ModeSwitch extends AbstractWidget {

        private float knob = menu.isOutput() ? 1F : 0F;

        ModeSwitch(int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("gui.logicraft.redstone_link.mode_input"));
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RedstoneLinkMenu.TOGGLE_MODE_BUTTON_ID);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean output = menu.isOutput();
            knob = Mth.lerp(0.4F, knob, output ? 1F : 0F);
            int trackX = getX() + (width - TRACK_WIDTH) / 2;
            int trackY = getY() + (height - TRACK_HEIGHT) / 2;
            int fade = active ? 0xFF000000 : 0x80000000;
            int accent = output ? 0xE0902A : 0x4FA8E0;
            graphics.fill(trackX - 1, trackY - 1, trackX + TRACK_WIDTH + 1, trackY + TRACK_HEIGHT + 1, fade | 0x8B8B8B);
            graphics.fill(trackX, trackY, trackX + TRACK_WIDTH, trackY + TRACK_HEIGHT, fade | (isHoveredOrFocused() && active ? 0x2A2A2A : 0x1C1C1C));
            int knobWidth = TRACK_WIDTH / 2 - 1;
            int knobX = trackX + 1 + Math.round(knob * (TRACK_WIDTH - 2 - knobWidth));
            graphics.fill(knobX, trackY + 1, knobX + knobWidth, trackY + TRACK_HEIGHT - 1, fade | accent);
            int textY = getY() + (height - font.lineHeight) / 2;
            int onColor = active ? 0xFFFFFFFF : 0xFF909090;
            int offColor = active ? 0xFF707070 : 0xFF505050;
            Component input = Component.translatable("gui.logicraft.redstone_link.mode_input");
            Component outputText = Component.translatable("gui.logicraft.redstone_link.mode_output");
            graphics.drawString(font, input, trackX - 6 - font.width(input), textY, output ? offColor : onColor, false);
            graphics.drawString(font, outputText, trackX + TRACK_WIDTH + 6, textY, output ? onColor : offColor, false);
            setTooltip(Tooltip.create(Component.translatable(output ? "gui.logicraft.redstone_link.mode_output_tooltip" : "gui.logicraft.redstone_link.mode_input_tooltip")));
        }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration) {
            defaultButtonNarrationText(narration);
        }
    }
}
