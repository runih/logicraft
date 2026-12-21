package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorBlockEntity;
import net.okkara.logicraft.menu.FacadeFabricatorMenu;

/** Flat-fill GUI in the style of the Power Converter's: block in, facades out, a progress arrow and an RF gauge. */
public class FacadeFabricatorScreen extends AbstractContainerScreen<FacadeFabricatorMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int BAR_BG = 0xFF2A2A2A;
    private static final int BAR_BORDER = 0xFF8B8B8B;
    private static final int ENERGY_FILL = 0xFFD9822B;
    private static final int PROGRESS_FILL = 0xFF4FA3E0;

    private static final int BAR_X = 8;
    private static final int BAR_Y = 66;
    private static final int BAR_WIDTH = 160;
    private static final int BAR_HEIGHT = 8;
    private static final int ARROW_X = 78;
    private static final int ARROW_WIDTH = 28;

    public FacadeFabricatorScreen(FacadeFabricatorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 73;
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

        int arrowY = topPos + FacadeFabricatorMenu.SLOT_Y + 6;
        graphics.fill(leftPos + ARROW_X, arrowY, leftPos + ARROW_X + ARROW_WIDTH, arrowY + 4, BAR_BG);
        int done = ARROW_WIDTH * menu.progress() / FacadeFabricatorBlockEntity.CRAFT_TICKS;
        graphics.fill(leftPos + ARROW_X, arrowY, leftPos + ARROW_X + done, arrowY + 4, PROGRESS_FILL);

        int stored = menu.energyStored();
        int barLeft = leftPos + BAR_X;
        int barTop = topPos + BAR_Y;
        graphics.fill(barLeft, barTop, barLeft + BAR_WIDTH, barTop + BAR_HEIGHT, BAR_BORDER);
        graphics.fill(barLeft + 1, barTop + 1, barLeft + BAR_WIDTH - 1, barTop + BAR_HEIGHT - 1, BAR_BG);
        int fill = (int) ((long) (BAR_WIDTH - 2) * stored / FacadeFabricatorBlockEntity.ENERGY_CAPACITY);
        graphics.fill(barLeft + 1, barTop + 1, barLeft + 1 + fill, barTop + BAR_HEIGHT - 1, ENERGY_FILL);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int barLeft = leftPos + BAR_X;
        int barTop = topPos + BAR_Y;
        if (mouseX >= barLeft && mouseX < barLeft + BAR_WIDTH && mouseY >= barTop && mouseY < barTop + BAR_HEIGHT) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.facade_fabricator.energy",
                    menu.energyStored(), FacadeFabricatorBlockEntity.ENERGY_CAPACITY), mouseX, mouseY);
        }
        if (hoveredSlot != null && hoveredSlot.index == 0 && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.facade_fabricator.input_hint"), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
