package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.okkara.logiflow.menu.ModularPipeMenu;

/**
 * The Power Upgrade slot every pipe built on Routing now has, then one module slot + filter slot
 * per row, and the shared pipe-info panel (routing table button, priority stepper, pass-through
 * counter) on the left.
 */
public class ModularPipeScreen extends RoutingPipeScreen<ModularPipeMenu> {

    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_GAP = 8;
    private static final int RIGHT_WIDTH = 176;
    private static final int LEFT_HEIGHT = 70;

    private static final int ROUTING_CONTROLS_Y = 8;

    public ModularPipeScreen(ModularPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        int rightHeight = 17 + menu.moduleSlotCount() * 20 + 20 + 58 + 18 + 8;
        this.imageWidth = PANEL_WIDTH + PANEL_GAP + RIGHT_WIDTH;
        this.imageHeight = Math.max(rightHeight, LEFT_HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = PANEL_WIDTH + PANEL_GAP + 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = this.titleLabelX;
        this.inventoryLabelY = 17 + menu.moduleSlotCount() * 20 + 10;

        addRoutingControls(leftPos + 8, topPos + ROUTING_CONTROLS_Y);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderRoutingLabels(graphics, leftPos + 8, topPos + ROUTING_CONTROLS_Y);
        Slot upgradeSlot = menu.slots.get(ModularPipeMenu.MODULE_SLOT_START - 1);
        renderUpgradeSlotLabel(graphics, leftPos + upgradeSlot.x - 1, topPos + upgradeSlot.y - 1);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        fillPanel(graphics, leftPos, topPos, imageWidth, imageHeight);
        graphics.fill(leftPos + PANEL_WIDTH, topPos, leftPos + PANEL_WIDTH + 1, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            drawSlotCell(graphics, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
    }
}
