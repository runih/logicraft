package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.PipeInfoMenu;

/**
 * The inspector for Routing/Provider pipes: a compact vanilla-styled 176x155 panel ({@code
 * pipe_info_panel.png}) with the Power Upgrade slot in the top-right corner (a ghosted bolt while
 * empty), the priority stepper, and the "Routed" counter beside the Routes button. A plain Routing
 * pipe's priority also boosts every pipe behind it, which its tooltip on the priority row says.
 * Slot positions must match {@link PipeInfoMenu}.
 */
public class PipeInfoScreen extends RoutingPipeScreen<PipeInfoMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/pipe_info_panel.png");
    private static final ResourceLocation UPGRADE_BOLT =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/upgrade_bolt.png");

    private static final int WIDTH = 176;
    private static final int HEIGHT = 155;
    private static final int PRIORITY_Y = 25;
    private static final int ROUTED_Y = 41;

    public PipeInfoScreen(PipeInfoMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.inventoryLabelY = 61;
    }

    @Override
    protected void init() {
        super.init();
        addCompactRoutingControls(PRIORITY_Y, ROUTED_Y);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, WIDTH, HEIGHT);
        if (!menu.getSlot(PipeInfoMenu.UPGRADE_SLOT).hasItem()) {
            graphics.blit(UPGRADE_BOLT, leftPos + PipeInfoMenu.UPGRADE_SLOT_X, topPos + PipeInfoMenu.UPGRADE_SLOT_Y,
                    0, 0, 16, 16, 16, 16);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);
        renderCompactRoutingLabels(graphics, PRIORITY_Y, ROUTED_Y);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.boostsPipesBehind() && mouseX >= leftPos + LEFT_EDGE && mouseX < leftPos + RIGHT_EDGE
                && mouseY >= topPos + PRIORITY_Y && mouseY < topPos + PRIORITY_Y + 14) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.pipe_info.routing_priority_tooltip"), mouseX, mouseY);
        }
    }
}
