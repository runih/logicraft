package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logiflow.menu.CraftingPipeMenu;

/**
 * The Power Upgrade slot every pipe built on Routing now has, plus a labeled slot for the
 * furnace-ingredient filter ({@code CraftingPipeBlockEntity#ingredientFilter}) — drop in a log,
 * get told it builds charcoal, same idea as a Request pipe's own filter slots. The label is just
 * static text; it doesn't change when attached to an Improved Crafting Grid or a Fabricator
 * instead, since the slot is simply inert there — nothing reads it.
 */
public class CraftingPipeScreen extends RoutingPipeScreen<CraftingPipeMenu> {

    private static final int FILTER_SLOT_X = 80;
    private static final int FILTER_SLOT_Y = 80;
    private static final int UPGRADE_SLOT_X = 8;
    private static final int UPGRADE_SLOT_Y = 80;
    private static final int ROUTING_CONTROLS_Y = 20;

    public CraftingPipeScreen(CraftingPipeMenu menu, Inventory playerInventory, Component title) {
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

        addRoutingControls(leftPos + 8, topPos + ROUTING_CONTROLS_Y);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        fillPanel(graphics, leftPos, topPos, imageWidth, imageHeight);

        drawUpgradeSlotCell(graphics, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y);
        drawSlotCell(graphics, leftPos + FILTER_SLOT_X, topPos + FILTER_SLOT_Y);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotCell(graphics, leftPos + 8 + col * 18, topPos + 140 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotCell(graphics, leftPos + 8 + col * 18, topPos + 198);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderRoutingLabels(graphics, leftPos + 8, topPos + ROUTING_CONTROLS_Y);
        renderUpgradeSlotLabel(graphics, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y);
        graphics.drawString(font, Component.translatable("gui.logiflow.crafting_pipe.ingredient_filter"),
                leftPos + 8, topPos + FILTER_SLOT_Y + 24, 0xA0A0A0, false);
    }
}
