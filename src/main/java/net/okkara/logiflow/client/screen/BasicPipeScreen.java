package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logiflow.menu.BasicPipeMenu;

/**
 * Same layout as {@link RequestPipeScreen}: vanilla's dispenser background for the phantom slots
 * (two rows of the 3x3 grid used) and a side panel with the Power Upgrade slot every pipe built
 * on Routing now has, the routing table/priority/pass-through counter, plus the "default for
 * everything" toggle.
 */
public class BasicPipeScreen extends RoutingPipeScreen<BasicPipeMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/dispenser.png");

    private static final int DISPENSER_WIDTH = 176;
    private static final int DISPENSER_HEIGHT = 166;
    private static final int PANEL_GAP = 8;
    private static final int PANEL_WIDTH = 160;
    private static final int UPGRADE_SLOT_X = 8;
    private static final int UPGRADE_SLOT_Y = 8;
    private static final int ROUTING_CONTROLS_Y = 36;

    private Button acceptEverythingButton;

    public BasicPipeScreen(BasicPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = DISPENSER_WIDTH + PANEL_GAP + PANEL_WIDTH;
        this.imageHeight = DISPENSER_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;

        addRoutingControls(panelX + 8, topPos + ROUTING_CONTROLS_Y);

        acceptEverythingButton = addRenderableWidget(Button.builder(Component.empty(), btn -> toggleAcceptEverything())
                .bounds(panelX + 8, topPos + 76, 144, 20)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.basic_pipe.accept_everything_tooltip")))
                .build());
    }

    private void toggleAcceptEverything() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, BasicPipeMenu.BUTTON_TOGGLE_ACCEPT_EVERYTHING);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, DISPENSER_WIDTH, DISPENSER_HEIGHT);
        drawUpgradeSlotCell(graphics, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y);

        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;
        fillPanel(graphics, panelX, topPos, PANEL_WIDTH, DISPENSER_HEIGHT);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        acceptEverythingButton.setMessage(Component.translatable(menu.acceptsEverything()
                ? "gui.logiflow.basic_pipe.accept_everything_on"
                : "gui.logiflow.basic_pipe.accept_everything_off"));
        super.render(graphics, mouseX, mouseY, partialTick);
        renderUpgradeSlotLabel(graphics, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y);
        int panelX = leftPos + DISPENSER_WIDTH + PANEL_GAP;
        renderRoutingLabels(graphics, panelX + 8, topPos + ROUTING_CONTROLS_Y);
    }
}
