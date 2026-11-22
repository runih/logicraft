package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logiflow.menu.RequestPipeMenu;

/**
 * Reuses vanilla's dispenser background (3x3 slot grid) for the filter slots — only the top row
 * of 3 is wired up — with a hand-drawn side panel added for the Power Upgrade slot every pipe
 * built on Routing now has, the routing table/priority/pass-through-counter panel, and a toggle
 * for whether this pipe drops its deliveries into the world when nothing is attached — same
 * behavior a Basic pipe always has, opt-in here since losing a requested item to the world instead
 * of a chest is more often a mistake than not.
 */
public class RequestPipeScreen extends RoutingPipeScreen<RequestPipeMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/dispenser.png");

    private static final int DISPENSER_WIDTH = 176;
    private static final int DISPENSER_HEIGHT = 166;
    private static final int PANEL_GAP = 8;
    private static final int PANEL_WIDTH = 160;
    private static final int UPGRADE_SLOT_X = 8;
    private static final int UPGRADE_SLOT_Y = 8;
    private static final int ROUTING_CONTROLS_Y = 36;
    private static final int DROPS_TO_WORLD_Y = 100;

    private Button dropsToWorldButton;

    public RequestPipeScreen(RequestPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = DISPENSER_WIDTH + PANEL_GAP + PANEL_WIDTH;
        this.imageHeight = DISPENSER_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;
        addRoutingControls(panelX + 8, topPos + ROUTING_CONTROLS_Y);

        dropsToWorldButton = addRenderableWidget(Button.builder(Component.empty(), btn -> toggleDropsToWorld())
                .bounds(panelX + 8, topPos + DROPS_TO_WORLD_Y, 144, 20)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.request_pipe.drops_to_world_tooltip")))
                .build());
    }

    private void toggleDropsToWorld() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RequestPipeMenu.BUTTON_TOGGLE_DROPS_TO_WORLD);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, DISPENSER_WIDTH, DISPENSER_HEIGHT);

        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;
        fillPanel(graphics, panelX, topPos, PANEL_WIDTH, DISPENSER_HEIGHT);
        drawUpgradeSlotCell(graphics, panelX + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        dropsToWorldButton.setMessage(Component.translatable(menu.dropsToWorld()
                ? "gui.logiflow.request_pipe.drops_to_world_on"
                : "gui.logiflow.request_pipe.drops_to_world_off"));
        super.render(graphics, mouseX, mouseY, partialTick);
        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;
        renderUpgradeSlotLabel(graphics, panelX + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y);
        renderRoutingLabels(graphics, panelX + 8, topPos + ROUTING_CONTROLS_Y);
    }
}
