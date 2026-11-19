package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logiflow.menu.RequestPipeMenu;
import net.okkara.logiflow.network.AdjustPriorityPacket;
import net.okkara.logiflow.network.LogiFlowNetworking;

/**
 * Reuses vanilla's dispenser background (3x3 slot grid) for the filter slots — only the top row
 * of 3 is wired up — with a hand-drawn side panel added for the routing table/priority/
 * pass-through-counter every "smart" pipe now shows, same panel {@link PipeInfoScreen} uses on
 * its own; see {@link PipeInfoPanelRenderer}.
 */
public class RequestPipeScreen extends AbstractContainerScreen<RequestPipeMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/dispenser.png");

    private static final int DISPENSER_WIDTH = 176;
    private static final int DISPENSER_HEIGHT = 166;
    private static final int PANEL_GAP = 8;
    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;

    public RequestPipeScreen(RequestPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = DISPENSER_WIDTH + PANEL_GAP + PANEL_WIDTH;
        this.imageHeight = DISPENSER_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.pipe_info.view_routing_table"), btn -> openRoutingTable())
                .bounds(panelX + 8, topPos + 8, 144, 16)
                .build());

        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustPriority(-1))
                .bounds(panelX + 8, topPos + 32, 16, 16)
                .build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustPriority(1))
                .bounds(panelX + 100, topPos + 32, 16, 16)
                .build());
    }

    private void openRoutingTable() {
        Minecraft.getInstance().setScreen(new RoutingTableScreen(this, menu.routingTable()));
    }

    private void adjustPriority(int delta) {
        LogiFlowNetworking.CHANNEL.sendToServer(new AdjustPriorityPacket(menu.pipePos(), delta));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, DISPENSER_WIDTH, DISPENSER_HEIGHT);

        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;
        graphics.fill(panelX, topPos, panelX + PANEL_WIDTH, topPos + DISPENSER_HEIGHT, PANEL_BG);
        graphics.fill(panelX, topPos, panelX + PANEL_WIDTH, topPos + 1, PANEL_BORDER);
        graphics.fill(panelX, topPos + DISPENSER_HEIGHT - 1, panelX + PANEL_WIDTH, topPos + DISPENSER_HEIGHT, PANEL_BORDER);
        graphics.fill(panelX, topPos, panelX + 1, topPos + DISPENSER_HEIGHT, PANEL_BORDER);
        graphics.fill(panelX + PANEL_WIDTH - 1, topPos, panelX + PANEL_WIDTH, topPos + DISPENSER_HEIGHT, PANEL_BORDER);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP + 8;
        PipeInfoPanelRenderer.renderPriorityLabel(graphics, font, panelX, topPos + 36, menu.priority());
        PipeInfoPanelRenderer.renderItemsRouted(graphics, font, panelX, topPos + 52, menu.itemsRouted());
    }
}
