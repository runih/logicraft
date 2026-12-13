package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.item.MaskCardItem;
import net.okkara.logicraft.menu.MaskCardMenu;

/** One on/off switch under each redstone level from 0 to 15; click a switch to flip it. */
public class MaskCardScreen extends AbstractContainerScreen<MaskCardMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int DIM = 0xFFB0B0B0;
    private static final int SWITCH_X = 14;
    private static final int SWITCH_PITCH = 12;
    private static final int SWITCH_Y = 46;
    private static final int SWITCH_W = 8;
    private static final int SWITCH_H = 20;

    public MaskCardScreen(MaskCardMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 208;
        this.imageHeight = 112;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelY = 9999;
        addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.mask_card.all_off"), btn -> press(MaskCardMenu.BUTTON_ALL_OFF))
                .bounds(leftPos + 8, topPos + 76, 50, 14).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.mask_card.invert"), btn -> press(MaskCardMenu.BUTTON_INVERT))
                .bounds(leftPos + 62, topPos + 76, 50, 14).build());
    }

    private void press(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int mask = menu.mask();
        graphics.drawString(font, Component.translatable("gui.logicraft.mask_card.hint"), leftPos + 8, topPos + 20, DIM, false);
        for (int level = 0; level < MaskCardItem.LEVELS; level++) {
            int x = leftPos + SWITCH_X + level * SWITCH_PITCH;
            boolean on = MaskCardItem.accepts(mask, level);
            String label = Integer.toString(level);
            graphics.drawString(font, label, x + SWITCH_W / 2 - font.width(label) / 2, topPos + 34, on ? 0xFFFFFFFF : 0xFF808080, false);
            int y = topPos + SWITCH_Y;
            graphics.fill(x - 1, y - 1, x + SWITCH_W + 1, y + SWITCH_H + 1, 0xFF141414);
            graphics.fill(x, y, x + SWITCH_W, y + SWITCH_H, 0xFF2C2C2C);
            if (on) {
                graphics.fill(x + 1, y + 1, x + SWITCH_W - 1, y + SWITCH_H / 2, 0xFFC8322D);
                graphics.fill(x + 1, y + SWITCH_H / 2 - 1, x + SWITCH_W - 1, y + SWITCH_H / 2, 0xFFFF7870);
            } else {
                graphics.fill(x + 1, y + SWITCH_H / 2, x + SWITCH_W - 1, y + SWITCH_H - 1, 0xFF696969);
                graphics.fill(x + 1, y + SWITCH_H / 2 - 1, x + SWITCH_W - 1, y + SWITCH_H / 2, 0xFF969696);
            }
        }
        String levels = MaskCardItem.describe(mask);
        graphics.drawString(font, Component.translatable("gui.logicraft.mask_card.on", levels.isEmpty() ? "-" : levels),
                leftPos + 8, topPos + 96, 0xFFFF6A5E, false);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int level = 0; level < MaskCardItem.LEVELS; level++) {
            int x = leftPos + SWITCH_X + level * SWITCH_PITCH;
            if (mouseX >= x - 2 && mouseX < x + SWITCH_W + 2 && mouseY >= topPos + SWITCH_Y && mouseY < topPos + SWITCH_Y + SWITCH_H) {
                press(level);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
