package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.menu.RoutingPipeMenu;
import net.okkara.logiflow.network.AdjustPriorityPacket;

/**
 * Shared base for every functional pipe's screen — mirrors {@link RoutingPipeMenu} on the menu
 * side, the same way that mirrors {@link net.okkara.logiflow.block.pipe.RoutingPipeBlock} on the
 * block side. Centralizes the panel chrome, the routing-table button + priority stepper, and the
 * priority/pass-through labels that every one of these screens used to hand-copy with slightly
 * different coordinates each time — and, critically, the Power Upgrade slot's own cell + label,
 * which only {@link PipeInfoScreen} used to show even though every pipe built on Routing has had
 * a working upgrade slot since the pipe class hierarchy was introduced. A leaf calls whichever of
 * these it needs, wherever its own layout has room — this base doesn't render anything on its own.
 */
public abstract class RoutingPipeScreen<T extends RoutingPipeMenu> extends AbstractContainerScreen<T> {

    protected static final int PANEL_BG = 0xC0101010;
    protected static final int PANEL_BORDER = 0xFF3A3A3A;

    protected RoutingPipeScreen(T menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    /**
     * The "view routing table" button plus the priority -/+ steppers, anchored at {@code x, y} —
     * {@code y} is the routing-table button's own top, exactly like every one of these screens
     * placed it before consolidation. Pair with {@link #renderRoutingLabels} at the same {@code x, y}.
     */
    protected final void addRoutingControls(int x, int y) {
        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.pipe_info.view_routing_table"), btn -> openRoutingTable())
                .bounds(x, y, 144, 16)
                .build());
        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustPriority(-1))
                .bounds(x, y + 28, 16, 16)
                .build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustPriority(1))
                .bounds(x + 92, y + 28, 16, 16)
                .build());
    }

    private void openRoutingTable() {
        Minecraft.getInstance().setScreen(new RoutingTableScreen(this, menu.routingTable()));
    }

    private void adjustPriority(int delta) {
        PacketDistributor.sendToServer(new AdjustPriorityPacket(menu.pipePos(), delta));
    }

    /** The priority/pass-through-counter labels that pair with {@link #addRoutingControls} at the same {@code x, y}. */
    protected final void renderRoutingLabels(GuiGraphics graphics, int x, int y) {
        PipeInfoPanelRenderer.renderPriorityLabel(graphics, font, x + 20, y + 32, menu.priority());
        PipeInfoPanelRenderer.renderItemsRouted(graphics, font, x, y + 48, menu.itemsRouted());
    }

    /** A rectangular panel with a 1px border, the same hand-drawn chrome every one of these screens uses. */
    protected final void fillPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, PANEL_BG);
        graphics.fill(x, y, x + width, y + 1, PANEL_BORDER);
        graphics.fill(x, y + height - 1, x + width, y + height, PANEL_BORDER);
        graphics.fill(x, y, x + 1, y + height, PANEL_BORDER);
        graphics.fill(x + width - 1, y, x + width, y + height, PANEL_BORDER);
    }

    /** One slot-sized cell, the same recessed-square look every phantom/real slot in these screens uses. */
    protected final void drawSlotCell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF373737);
    }

    /** The Power Upgrade slot's own cell, at the same position passed to {@code RoutingPipeMenu#addUpgradeSlot}. */
    protected final void drawUpgradeSlotCell(GuiGraphics graphics, int x, int y) {
        drawSlotCell(graphics, x, y);
    }

    /** The Power Upgrade slot's label, to the right of its cell at the same position. */
    protected final void renderUpgradeSlotLabel(GuiGraphics graphics, int x, int y) {
        graphics.drawString(font, Component.translatable("gui.logiflow.pipe_info.power_upgrade"), x + 24, y + 5, 0xFFE0A040, false);
    }
}
