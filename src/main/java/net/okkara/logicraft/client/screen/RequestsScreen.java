package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.menu.PowerControllerMenu;
import net.okkara.logicraft.network.CancelPendingWantPacket;
import net.okkara.logicraft.network.CancelTransitPacket;
import net.okkara.logicraft.network.ResetAllRequestsPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A standalone, scrollable window listing everything currently moving or waiting on a Power
 * Controller's network(s) — one row per in-flight transit (source pipe -> destination pipe) and
 * one per Withdraw pipe's outstanding want still short of its target — each with its own Cancel
 * hotspot, plus one "Reset Everything" button that clears the lot in one go. Reads straight from
 * {@link PowerControllerMenu}, which keeps receiving fresh snapshots from the server the whole
 * time this is open, the same way {@link RoutingTableScreen} reads its parent's own menu rather
 * than tracking anything here itself.
 */
public class RequestsScreen extends Screen {

    private static final int WIDTH = 260;
    private static final int VISIBLE_ROWS = 12;
    private static final int ROW_HEIGHT = 14;
    private static final int HEADER_HEIGHT = 12;
    // Fully opaque (alpha FF), not the translucent 0xE8 panels elsewhere in this mod use —
    // whatever's behind this screen (the Power Controller screen, or the world with "Blur
    // effects" on) must not show through at all, or its own text ghosts together with this
    // panel's, reading as blurred nonsense instead of two separate screens.
    private static final int PANEL_BG = 0xFF101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int ROW_BG = 0xFF2A2A2A;
    private static final int HEADER_BG = 0xFF181818;
    private static final int CANCEL_WIDTH = 44;

    private sealed interface Row {
        record Header(Component text) implements Row {
        }

        record Transit(TransitInfo info) implements Row {
        }

        record Pending(PendingRequestInfo info) implements Row {
        }
    }

    private final Screen parent;
    private final PowerControllerMenu menu;
    private List<Row> rows = List.of();
    private int scrollOffset;

    public RequestsScreen(Screen parent, PowerControllerMenu menu) {
        super(Component.translatable("gui.logicraft.power_controller.requests_title"));
        this.parent = parent;
        this.menu = menu;
    }

    private int left() {
        return (this.width - WIDTH) / 2;
    }

    private int top() {
        return (this.height - height()) / 2;
    }

    private int height() {
        return 28 + VISIBLE_ROWS * ROW_HEIGHT + 30;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.power_controller.reset_all"), btn -> resetAll())
                .bounds(left() + 8, top() + height() - 24, 120, 18)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.pipe_info.close"), btn -> onClose())
                .bounds(left() + WIDTH - 88, top() + height() - 24, 80, 18)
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

    private void rebuildRows() {
        List<Row> next = new ArrayList<>();
        next.add(new Row.Header(Component.translatable("gui.logicraft.power_controller.in_transit")));
        for (TransitInfo transit : menu.transits()) {
            next.add(new Row.Transit(transit));
        }
        next.add(new Row.Header(Component.translatable("gui.logicraft.power_controller.pending_requests")));
        for (PendingRequestInfo pending : menu.pendingRequests()) {
            next.add(new Row.Pending(pending));
        }
        rows = next;
        int maxScroll = Math.max(0, rows.size() - VISIBLE_ROWS);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render() calls this after our panel is drawn; the vanilla version would blur the panel text.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        rebuildRows();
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

        int rowY = y + 26;
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int index = scrollOffset + i;
            if (index >= rows.size()) {
                break;
            }
            renderRow(graphics, rows.get(index), x, rowY, mouseX, mouseY);
            rowY += rowHeightOf(rows.get(index));
        }

        boolean empty = menu.transits().isEmpty() && menu.pendingRequests().isEmpty();
        if (empty) {
            graphics.drawCenteredString(font, Component.translatable("gui.logicraft.power_controller.no_requests"),
                    x + WIDTH / 2, rowY + 4, 0xFF808080);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private int rowHeightOf(Row row) {
        return row instanceof Row.Header ? HEADER_HEIGHT : ROW_HEIGHT;
    }

    private void renderRow(GuiGraphics graphics, Row row, int x, int rowY, int mouseX, int mouseY) {
        if (row instanceof Row.Header header) {
            graphics.fill(x + 1, rowY, x + WIDTH - 1, rowY + HEADER_HEIGHT, HEADER_BG);
            graphics.drawString(font, header.text(), x + 8, rowY + 2, 0xFF808080, false);
            return;
        }

        int rowHeight = ROW_HEIGHT;
        graphics.fill(x + 8, rowY, x + WIDTH - 8, rowY + rowHeight - 1, ROW_BG);

        Component label;
        if (row instanceof Row.Transit transit) {
            label = transitLabel(transit.info());
        } else {
            label = pendingLabel(((Row.Pending) row).info());
        }
        graphics.drawString(font, label, x + 12, rowY + 3, 0xFFE0E0E0, false);

        int cancelX = x + WIDTH - 8 - CANCEL_WIDTH;
        boolean hovered = mouseX >= cancelX && mouseX < cancelX + CANCEL_WIDTH && mouseY >= rowY && mouseY < rowY + rowHeight - 1;
        graphics.drawString(font, Component.translatable("gui.logicraft.power_controller.cancel"),
                cancelX + 4, rowY + 3, hovered ? 0xFFFFFFFF : 0xFFB04040, false);
    }

    private Component transitLabel(TransitInfo info) {
        return Component.literal(formatPos(info.source()) + " → " + formatPos(info.destination()) + "  ")
                .append(itemCountLabel(info.item()))
                .append(info.returning() ? Component.translatable("gui.logicraft.power_controller.returning") : Component.empty());
    }

    private Component pendingLabel(PendingRequestInfo info) {
        Component status = info.crafting()
                ? Component.translatable("gui.logicraft.power_controller.crafting")
                : Component.translatable("gui.logicraft.power_controller.waiting");
        return Component.literal(formatPos(info.withdrawPipePos()) + "  ")
                .append(Component.translatable("gui.logicraft.power_controller.wants", info.outstanding()))
                .append(" ").append(itemCountLabel(info.wanted().copyWithCount(1))).append(" (").append(status).append(")");
    }

    private Component itemCountLabel(ItemStack stack) {
        return Component.literal(stack.getCount() + "x ").append(stack.getHoverName());
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    @Nullable
    private Row rowAt(double mouseX, double mouseY) {
        int x = left();
        int rowY = top() + 26;
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int index = scrollOffset + i;
            if (index >= rows.size()) {
                break;
            }
            Row row = rows.get(index);
            int rowHeight = rowHeightOf(row);
            if (mouseX >= x + 8 && mouseX < x + WIDTH - 8 && mouseY >= rowY && mouseY < rowY + rowHeight - 1) {
                return row;
            }
            rowY += rowHeight;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Row row = rowAt(mouseX, mouseY);
        int cancelX = left() + WIDTH - 8 - CANCEL_WIDTH;
        if (row instanceof Row.Transit transit && mouseX >= cancelX) {
            PacketDistributor.sendToServer(new CancelTransitPacket(menu.controllerPos(), transit.info().id()));
            return true;
        }
        if (row instanceof Row.Pending pending && mouseX >= cancelX) {
            PacketDistributor.sendToServer(new CancelPendingWantPacket(menu.controllerPos(), pending.info().withdrawPipePos()));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void resetAll() {
        PacketDistributor.sendToServer(new ResetAllRequestsPacket(menu.controllerPos()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, rows.size() - VISIBLE_ROWS);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(scrollY)));
        return true;
    }
}
