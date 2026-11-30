package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.logistics.RouteEntry;

import java.util.List;

/**
 * A standalone, scrollable window listing a pipe's full routing table — opened over top of
 * whichever pipe screen it was requested from ({@link PipeInfoScreen}/{@link RequestPipeScreen}/
 * {@link WithdrawPipeScreen}), closing back to it rather than to the game. Needs no menu or
 * server round-trip of its own: the table it shows was already pushed to the opening screen's
 * menu by the pipe's periodic info snapshot, so this just renders the list that's already there.
 */
public class RoutingTableScreen extends Screen {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/routing_table.png");

    private static final int WIDTH = 200;
    private static final int HEIGHT = 183;
    private static final int VISIBLE_ROWS = 10;
    private static final int ROW_HEIGHT = 12;
    private static final int LIST_X = 7;
    private static final int LIST_Y = 29;
    private static final int LIST_WIDTH = WIDTH - 2 * LIST_X;
    private static final int LIST_HEIGHT = VISIBLE_ROWS * ROW_HEIGHT + 2;
    private static final int SCROLLBAR_WIDTH = 10;
    private static final int MIN_THUMB_HEIGHT = 12;
    private static final int LABEL_COLOR = 0xFF404040;
    private static final int HEADER_COLOR = 0xFF606060;
    private static final int COUNT_COLOR = 0xFF707070;
    private static final int ROW_TEXT_COLOR = 0xFF202020;
    private static final int LIST_BG = 0xFF8B8B8B;
    private static final int ROW_STRIPE = 0xFF838383;
    private static final int LIST_SHADOW = 0xFF373737;
    private static final int TRACK_COLOR = 0xFF6E6E6E;
    private static final int THUMB_COLOR = 0xFFC6C6C6;
    private static final int THUMB_SHADOW = 0xFF555555;

    private final Screen parent;
    private final List<RouteEntry> table;
    private int scrollOffset;
    private boolean draggingThumb;

    public RoutingTableScreen(Screen parent, List<RouteEntry> table) {
        super(Component.translatable("gui.logicraft.pipe_info.routing_table_title"));
        this.parent = parent;
        this.table = table;
    }

    private int left() {
        return (this.width - WIDTH) / 2;
    }

    private int top() {
        return (this.height - HEIGHT) / 2;
    }

    private int maxScroll() {
        return Math.max(0, table.size() - VISIBLE_ROWS);
    }

    private boolean scrollable() {
        return maxScroll() > 0;
    }

    private int trackTop() {
        return top() + LIST_Y + 1;
    }

    private int trackHeight() {
        return LIST_HEIGHT - 2;
    }

    private int trackX() {
        return left() + LIST_X + LIST_WIDTH - 1 - SCROLLBAR_WIDTH;
    }

    private int thumbHeight() {
        return Math.max(MIN_THUMB_HEIGHT, trackHeight() * VISIBLE_ROWS / table.size());
    }

    private int thumbTop() {
        int travel = trackHeight() - thumbHeight();
        return trackTop() + (maxScroll() == 0 ? 0 : travel * scrollOffset / maxScroll());
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.pipe_info.close"), btn -> onClose())
                .bounds(left() + WIDTH / 2 - 40, top() + HEIGHT - 24, 80, 18)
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
        graphics.blit(TEXTURE, x, y, 0, 0, WIDTH, HEIGHT);

        graphics.drawString(font, title, x + 8, y + 6, LABEL_COLOR, false);
        Component count = Component.translatable("gui.logicraft.pipe_info.routing_table_count", table.size());
        graphics.drawString(font, count, x + WIDTH - 8 - font.width(count), y + 6, COUNT_COLOR, false);

        Component hopsHeader = Component.translatable("gui.logicraft.pipe_info.column_hops");
        graphics.drawString(font, Component.translatable("gui.logicraft.pipe_info.column_direction"), x + 10, y + 19, HEADER_COLOR, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.pipe_info.column_pipe"), x + 34, y + 19, HEADER_COLOR, false);
        graphics.drawString(font, hopsHeader, x + WIDTH - 20 - font.width(hopsHeader), y + 19, HEADER_COLOR, false);

        int listX = x + LIST_X;
        int listY = y + LIST_Y;
        graphics.fill(listX, listY, listX + LIST_WIDTH, listY + LIST_HEIGHT, 0xFFFFFFFF);
        graphics.fill(listX, listY, listX + LIST_WIDTH - 1, listY + LIST_HEIGHT - 1, LIST_SHADOW);
        graphics.fill(listX + 1, listY + 1, listX + LIST_WIDTH - 1, listY + LIST_HEIGHT - 1, LIST_BG);

        int scrollbarWidth = scrollable() ? SCROLLBAR_WIDTH : 0;
        int rowRight = listX + LIST_WIDTH - 1 - scrollbarWidth;
        scrollOffset = Math.min(scrollOffset, maxScroll());
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int rowY = listY + 1 + i * ROW_HEIGHT;
            if (i % 2 == 0) {
                graphics.fill(listX + 1, rowY, rowRight, rowY + ROW_HEIGHT, ROW_STRIPE);
            }
            int index = scrollOffset + i;
            if (index >= table.size()) {
                continue;
            }
            RouteEntry entry = table.get(index);
            graphics.drawCenteredString(font, PipeInfoPanelRenderer.abbreviateDirection(entry.nextHop()), listX + 14, rowY + 2, ROW_TEXT_COLOR);
            graphics.drawString(font, Component.translatable(entry.blockDescriptionId()), listX + 28, rowY + 2, ROW_TEXT_COLOR, false);
            String hops = Integer.toString(entry.distance());
            graphics.drawString(font, hops, rowRight - 5 - font.width(hops), rowY + 2, ROW_TEXT_COLOR, false);
        }
        if (table.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("gui.logicraft.pipe_info.no_routes"),
                    listX + LIST_WIDTH / 2, listY + 6, ROW_TEXT_COLOR);
        }
        if (scrollable()) {
            renderScrollbar(graphics);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderScrollbar(GuiGraphics graphics) {
        int sx = trackX();
        graphics.fill(sx, trackTop(), sx + SCROLLBAR_WIDTH, trackTop() + trackHeight(), TRACK_COLOR);
        int tx = sx + 1;
        int ty = thumbTop();
        int tw = SCROLLBAR_WIDTH - 2;
        int th = thumbHeight();
        graphics.fill(tx, ty, tx + tw, ty + th, THUMB_SHADOW);
        graphics.fill(tx, ty, tx + tw - 1, ty + th - 1, 0xFFFFFFFF);
        graphics.fill(tx + 1, ty + 1, tx + tw - 1, ty + th - 1, THUMB_COLOR);
    }

    private void dragThumbTo(double mouseY) {
        int travel = trackHeight() - thumbHeight();
        if (travel <= 0) {
            return;
        }
        double fraction = (mouseY - trackTop() - thumbHeight() / 2.0) / travel;
        scrollOffset = Math.max(0, Math.min(maxScroll(), (int) Math.round(fraction * maxScroll())));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && scrollable()
                && mouseX >= trackX() && mouseX < trackX() + SCROLLBAR_WIDTH
                && mouseY >= trackTop() && mouseY < trackTop() + trackHeight()) {
            draggingThumb = true;
            dragThumbTo(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingThumb) {
            dragThumbTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingThumb = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollOffset = Math.max(0, Math.min(maxScroll(), scrollOffset - (int) Math.signum(scrollY)));
        return true;
    }
}
