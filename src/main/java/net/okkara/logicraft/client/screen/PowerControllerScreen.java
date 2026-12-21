package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.okkara.logicraft.menu.PowerControllerMenu;

/**
 * Two hand-drawn gauges: buffered RF, and the attached network's item-storage usage (excluding
 * the Improved Crafting Grid's buffer — see {@code LogisticsNetwork#storageStats}). The storage
 * gauge fills with how much is <em>used</em>, not how much is free — a full bar means the network
 * has no room left, which is the state worth noticing, so it also turns red at that point instead
 * of just topping out quietly. No background texture, same flat-fill approach as every other
 * custom screen in this mod.
 */
public class PowerControllerScreen extends AbstractContainerScreen<PowerControllerMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int BAR_BG = 0xFF2A2A2A;
    private static final int BAR_BORDER = 0xFF8B8B8B;
    private static final int ENERGY_FILL = 0xFFB33A1E;
    private static final int STORAGE_FILL = 0xFF3A6AB3;
    private static final int STORAGE_FILL_FULL = 0xFFB3281E;

    private static final int TAB_Y = 18;
    private static final int TAB_GAP = 2;
    /** Top of the area below the tab row, where each tab puts its content. */
    public static final int CONTENT_Y = 38;

    public enum Tab { STATUS, SETTINGS, LOG }

    private Tab tab = Tab.STATUS;

    private static final int BAR_X = 8;
    private static final int BAR_WIDTH = 160;
    private static final int BAR_HEIGHT = 10;

    public PowerControllerScreen(PowerControllerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 206;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 112;

        int tabWidth = (BAR_WIDTH - 2 * TAB_GAP) / 3;
        int tabX = leftPos + BAR_X;
        for (Tab each : Tab.values()) {
            addRenderableWidget(new TabButton(font, tabX, topPos + TAB_Y, tabWidth, Component.translatable("gui.logicraft.power_controller.tab." + each.name().toLowerCase()),
                    () -> tab == each, () -> selectTab(each)));
            tabX += tabWidth + TAB_GAP;
        }

        if (tab == Tab.LOG) {
            addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.power_controller.view_requests"), btn -> openRequests())
                    .bounds(leftPos + BAR_X, topPos + CONTENT_Y, BAR_WIDTH, 14)
                    .build());
        }
    }

    /** The tab currently shown; other mods' widgets, like the Christmas settings, use this to decide whether to add themselves. */
    public Tab tab() {
        return tab;
    }

    private void selectTab(Tab selected) {
        if (selected != tab) {
            tab = selected;
            rebuildWidgets();
        }
    }

    private void openRequests() {
        Minecraft.getInstance().setScreen(new RequestsScreen(this, menu));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            drawSlotCell(graphics, leftPos + slot.x, topPos + slot.y);
        }
    }

    private void drawSlotCell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
        graphics.fill(x, y, x + 16, y + 16, 0xFF373737);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (tab != Tab.STATUS) {
            return;
        }

        int energyStored = menu.energyStored();
        int energyCapacity = Math.max(1, menu.energyCapacity());
        renderGauge(graphics, mouseX, mouseY, topPos + CONTENT_Y,
                Component.translatable("gui.logicraft.power_controller.energy"),
                Component.translatable("gui.logicraft.power_controller.energy_value", energyStored, energyCapacity),
                energyStored, energyCapacity, ENERGY_FILL);

        int totalStorage = Math.max(1, menu.totalStorage());
        int usedStorage = totalStorage - menu.freeStorage();
        boolean full = menu.totalStorage() > 0 && menu.freeStorage() <= 0;
        renderGauge(graphics, mouseX, mouseY, topPos + CONTENT_Y + 38,
                Component.translatable("gui.logicraft.power_controller.storage"),
                Component.translatable("gui.logicraft.power_controller.storage_value", usedStorage, totalStorage),
                usedStorage, totalStorage, full ? STORAGE_FILL_FULL : STORAGE_FILL);
    }

    private void renderGauge(GuiGraphics graphics, int mouseX, int mouseY, int labelY,
                              Component label, Component valueText, int value, int max, int fillColor) {
        graphics.drawString(font, label, leftPos + BAR_X, labelY, 0xFFE0E0E0, false);

        int barY = labelY + 10;
        int barX = leftPos + BAR_X;
        graphics.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, BAR_BG);
        int filled = (int) ((long) BAR_WIDTH * Math.max(0, Math.min(value, max)) / max);
        if (filled > 0) {
            graphics.fill(barX, barY, barX + filled, barY + BAR_HEIGHT, fillColor);
        }
        graphics.fill(barX, barY, barX + BAR_WIDTH, barY + 1, BAR_BORDER);
        graphics.fill(barX, barY + BAR_HEIGHT - 1, barX + BAR_WIDTH, barY + BAR_HEIGHT, BAR_BORDER);
        graphics.fill(barX, barY, barX + 1, barY + BAR_HEIGHT, BAR_BORDER);
        graphics.fill(barX + BAR_WIDTH - 1, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, BAR_BORDER);

        graphics.drawString(font, valueText, leftPos + BAR_X, barY + BAR_HEIGHT + 2, 0xFFA0A0A0, false);

        if (mouseX >= barX && mouseX < barX + BAR_WIDTH && mouseY >= barY && mouseY < barY + BAR_HEIGHT) {
            graphics.renderTooltip(font, valueText, mouseX, mouseY);
        }
    }
}
