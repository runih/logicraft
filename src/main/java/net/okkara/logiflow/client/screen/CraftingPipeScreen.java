package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.menu.CraftingPipeMenu;
import net.okkara.logiflow.network.AdjustPriorityPacket;

/**
 * {@link PipeInfoScreen}'s routing table/priority/pass-through panel, plus a labeled slot for the
 * furnace-ingredient filter ({@code CraftingPipeBlockEntity#ingredientFilter}) — drop in a log,
 * get told it builds charcoal, same idea as a Request pipe's own filter slots. The label is just
 * static text; it doesn't change when attached to an Improved Crafting Grid or a Fabricator
 * instead, since the slot is simply inert there — nothing reads it.
 */
public class CraftingPipeScreen extends AbstractContainerScreen<CraftingPipeMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int FILTER_SLOT_X = 80;
    private static final int FILTER_SLOT_Y = 80;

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

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.pipe_info.view_routing_table"), btn -> openRoutingTable())
                .bounds(leftPos + 8, topPos + 20, 144, 16)
                .build());

        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustPriority(-1))
                .bounds(leftPos + 8, topPos + 48, 16, 16)
                .build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustPriority(1))
                .bounds(leftPos + 100, topPos + 48, 16, 16)
                .build());
    }

    private void openRoutingTable() {
        Minecraft.getInstance().setScreen(new RoutingTableScreen(this, menu.routingTable()));
    }

    private void adjustPriority(int delta) {
        PacketDistributor.sendToServer(new AdjustPriorityPacket(menu.pipePos(), delta));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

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

    private void drawSlotCell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF373737);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        PipeInfoPanelRenderer.renderPriorityLabel(graphics, font, leftPos + 28, topPos + 52, menu.priority());
        PipeInfoPanelRenderer.renderItemsRouted(graphics, font, leftPos + 8, topPos + 68, menu.itemsRouted());
        graphics.drawString(font, Component.translatable("gui.logiflow.crafting_pipe.ingredient_filter"),
                leftPos + 8, topPos + FILTER_SLOT_Y + 4, 0xA0A0A0, false);
    }
}
