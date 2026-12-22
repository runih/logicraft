package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.okkara.logicraft.item.module.PowerLink;
import net.okkara.logicraft.menu.PowerConverterMenu;

/** Flat-fill GUI in the same style as the Power Controller's: an RF gauge, the module/dye slot, and link/throughput readouts. */
public class PowerConverterScreen extends AbstractContainerScreen<PowerConverterMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int BAR_BG = 0xFF2A2A2A;
    private static final int BAR_BORDER = 0xFF8B8B8B;
    private static final int ENERGY_FILL = 0xFFD9822B;

    private static final int BAR_X = 8;
    private static final int BAR_WIDTH = 160;
    private static final int BAR_HEIGHT = 10;

    public PowerConverterScreen(PowerConverterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 188;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 94;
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
        super.render(graphics, mouseX, mouseY, partialTick);

        int stored = menu.energyStored();
        int capacity = menu.energyCapacity();
        graphics.drawString(font, Component.translatable("gui.logicraft.power_converter.energy"), leftPos + BAR_X, topPos + 20, 0xFFE0E0E0, false);
        int barY = topPos + 32;
        int barLeft = leftPos + BAR_X;
        graphics.fill(barLeft, barY, barLeft + BAR_WIDTH, barY + BAR_HEIGHT, BAR_BORDER);
        graphics.fill(barLeft + 1, barY + 1, barLeft + BAR_WIDTH - 1, barY + BAR_HEIGHT - 1, BAR_BG);
        int fill = (int) ((long) (BAR_WIDTH - 2) * stored / capacity);
        graphics.fill(barLeft + 1, barY + 1, barLeft + 1 + fill, barY + BAR_HEIGHT - 1, ENERGY_FILL);
        if (mouseX >= barLeft && mouseX < barLeft + BAR_WIDTH && mouseY >= barY && mouseY < barY + BAR_HEIGHT) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.power_converter.energy_value", stored, capacity), mouseX, mouseY);
        }

        int textX = leftPos + 32;
        graphics.drawString(font, Component.translatable("gui.logicraft.power_converter.link", PowerLink.shortId(menu.linkId())), textX, topPos + 50, 0xFF000000 | menu.colorRgb(), false);
        graphics.drawString(font, Component.translatable("gui.logicraft.power_converter.receivers", menu.receivers()), textX, topPos + 62, 0xFFB0B0B0, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.power_converter.output", menu.delivered(), menu.maxRate()), textX, topPos + 74, 0xFFB0B0B0, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.power_converter.hint"), leftPos + 32, topPos + 86, 0xFF808080, false);

        int hovered = hoveredSlot == null ? -1 : menu.slots.indexOf(hoveredSlot);
        if (hovered == PowerConverterMenu.CHARGE_SLOT_INDEX && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.power_converter.charge_hint"), mouseX, mouseY);
        } else if (hovered == 0 && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.power_converter.dye_hint"), mouseX, mouseY);
        }
        if (hovered > 0 && hovered < PowerConverterMenu.CHARGE_SLOT_INDEX && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.power_converter.upgrade_hint", menu.maxRate()), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
