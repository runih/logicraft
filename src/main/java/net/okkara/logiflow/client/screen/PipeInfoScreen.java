package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.network.chat.Component;
import net.okkara.logiflow.menu.PipeInfoMenu;

/**
 * The read-only inspector for Routing/Supply/Extractor pipes — no functional slots of its own
 * beyond the Power Upgrade slot every pipe built on Routing now has, just that, the routing
 * table, priority stepper, and pass-through counter.
 */
public class PipeInfoScreen extends RoutingPipeScreen<PipeInfoMenu> {

    public PipeInfoScreen(PipeInfoMenu menu, Inventory playerInventory, Component title) {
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
        this.inventoryLabelY = 132;

        addRoutingControls(leftPos + 8, topPos + 20);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        fillPanel(graphics, leftPos, topPos, imageWidth, imageHeight);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotCell(graphics, leftPos + 8 + col * 18, topPos + 140 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotCell(graphics, leftPos + 8 + col * 18, topPos + 198);
        }
        drawUpgradeSlotCell(graphics, leftPos + PipeInfoMenu.UPGRADE_SLOT_X, topPos + PipeInfoMenu.UPGRADE_SLOT_Y);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderRoutingLabels(graphics, leftPos + 8, topPos + 20);
        renderUpgradeSlotLabel(graphics, leftPos + PipeInfoMenu.UPGRADE_SLOT_X, topPos + PipeInfoMenu.UPGRADE_SLOT_Y);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
