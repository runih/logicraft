package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.okkara.logiflow.logistics.RouteEntry;

import java.util.List;

/**
 * A standalone, scrollable window listing a pipe's full routing table — opened over top of
 * whichever pipe screen it was requested from ({@link PipeInfoScreen}/{@link RequestPipeScreen}/
 * {@link WithdrawPipeScreen}), closing back to it rather than to the game. Needs no menu or
 * server round-trip of its own: the table it shows was already pushed to the opening screen's
 * menu by the pipe's periodic info snapshot, so this just renders the list that's already there.
 */
public class RoutingTableScreen extends Screen {

    private static final int WIDTH = 230;
    private static final int VISIBLE_ROWS = 14;
    private static final int ROW_HEIGHT = 12;
    private static final int PANEL_BG = 0xE8101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int ROW_BG = 0xFF2A2A2A;

    private final Screen parent;
    private final List<RouteEntry> table;
    private int scrollOffset;

    public RoutingTableScreen(Screen parent, List<RouteEntry> table) {
        super(Component.translatable("gui.logiflow.pipe_info.routing_table_title"));
        this.parent = parent;
        this.table = table;
    }

    private int left() {
        return (this.width - WIDTH) / 2;
    }

    private int top() {
        return (this.height - height()) / 2;
    }

    private int height() {
        return 28 + VISIBLE_ROWS * ROW_HEIGHT + 26;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.pipe_info.close"), btn -> onClose())
                .bounds(left() + WIDTH / 2 - 40, top() + height() - 24, 80, 18)
                .build());
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render() calls this after our panel is drawn; the vanilla version would blur the panel text.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Not renderBackground(...): that triggers vanilla's actual background-blur post-effect
        // plus a full-window tiled dirt texture, blurring the parent screen that's still visible
        // behind this popup — renderTransparentBackground is the same plain dark dim used
        // in-world, with no blur and no texture, so the parent screen stays crisp behind it.
        renderTransparentBackground(graphics);

        int x = left();
        int y = top();
        int h = height();
        graphics.fill(x, y, x + WIDTH, y + h, PANEL_BG);
        graphics.fill(x, y, x + WIDTH, y + 1, PANEL_BORDER);
        graphics.fill(x, y + h - 1, x + WIDTH, y + h, PANEL_BORDER);
        graphics.fill(x, y, x + 1, y + h, PANEL_BORDER);
        graphics.fill(x + WIDTH - 1, y, x + WIDTH, y + h, PANEL_BORDER);

        graphics.drawCenteredString(font, title, x + WIDTH / 2, y + 10, 0xFFFFFFFF);

        int maxScroll = Math.max(0, table.size() - VISIBLE_ROWS);
        scrollOffset = Math.min(scrollOffset, maxScroll);

        int rowY = y + 26;
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int index = scrollOffset + i;
            if (index >= table.size()) {
                break;
            }
            RouteEntry entry = table.get(index);
            graphics.fill(x + 8, rowY, x + WIDTH - 8, rowY + ROW_HEIGHT - 1, ROW_BG);
            Component line = Component.literal("[" + PipeInfoPanelRenderer.abbreviateDirection(entry.nextHop()) + "] ")
                    .append(Component.translatable(entry.blockDescriptionId()))
                    .append(Component.literal(" — " + entry.distance()));
            graphics.drawString(font, line, x + 12, rowY + 2, 0xFFE0E0E0, false);
            rowY += ROW_HEIGHT;
        }
        if (table.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("gui.logiflow.pipe_info.no_routes"), x + WIDTH / 2, rowY + 4, 0xFF808080);
        } else if (maxScroll > 0) {
            graphics.drawCenteredString(font, Component.translatable("gui.logiflow.pipe_info.scroll_hint"),
                    x + WIDTH / 2, y + h - 36, 0xFF808080);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, table.size() - VISIBLE_ROWS);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(scrollY)));
        return true;
    }
}
