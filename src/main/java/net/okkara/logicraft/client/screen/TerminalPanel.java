package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.okkara.logicraft.LogiCraftMod;

/**
 * Drawing helpers for the vanilla-styled terminal screens whose height is not fixed ({@code
 * terminal_panel.png} is a small atlas of the panel's corners, edge strips and one slot cell, so
 * a panel of any size is stretched out of it), plus the scrollbar and progress bars those
 * screens share.
 */
final class TerminalPanel {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/terminal_panel.png");
    private static final ResourceLocation SCROLLER = ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller");
    private static final ResourceLocation SCROLLER_DISABLED =
            ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller_disabled");
    private static final int ATLAS = 256;
    private static final int CORNER = 4;

    static final int SCROLLBAR_WIDTH = 12;
    static final int SCROLLER_HEIGHT = 15;
    static final int BAR_HEIGHT = 6;

    private static final int BAR_FILL = 0xFF3C9A3C;
    static final int BAR_PENDING = 0xFF8B6B2A;
    private static final int BAR_TRACK = 0xFF373737;
    private static final int STRIPE_PERIOD = 6;

    private TerminalPanel() {
    }

    static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        int inner = CORNER;
        graphics.blit(TEXTURE, x + inner, y + inner, width - 2 * inner, height - 2 * inner, 28, 0, 1, 1, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x + inner, y, width - 2 * inner, CORNER, 16, 0, 1, CORNER, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x + inner, y + height - CORNER, width - 2 * inner, CORNER, 17, 0, 1, CORNER, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x, y + inner, CORNER, height - 2 * inner, 20, 0, CORNER, 1, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x + width - CORNER, y + inner, CORNER, height - 2 * inner, 24, 0, CORNER, 1, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x, y, 0, 0, CORNER, CORNER, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x + width - CORNER, y, 4, 0, CORNER, CORNER, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x, y + height - CORNER, 8, 0, CORNER, CORNER, ATLAS, ATLAS);
        graphics.blit(TEXTURE, x + width - CORNER, y + height - CORNER, 12, 0, CORNER, CORNER, ATLAS, ATLAS);
    }

    /** One 18x18 slot cell whose top-left corner is {@code x, y} (the item sits at {@code x + 1, y + 1}). */
    static void slot(GuiGraphics graphics, int x, int y) {
        graphics.blit(TEXTURE, x, y, 0, 8, 18, 18, ATLAS, ATLAS);
    }

    /** A vertical scrollbar groove with its handle; {@code offset} of {@code maxOffset} decides where the handle sits. */
    static void scrollbar(GuiGraphics graphics, int x, int y, int height, int offset, int maxOffset) {
        graphics.fill(x - 1, y - 1, x + SCROLLBAR_WIDTH + 1, y + height + 1, 0xFF373737);
        graphics.fill(x, y, x + SCROLLBAR_WIDTH, y + height, 0xFF555555);
        int travel = height - SCROLLER_HEIGHT - 2;
        int handleY = y + 1 + (maxOffset <= 0 ? 0 : travel * offset / maxOffset);
        graphics.blitSprite(maxOffset <= 0 ? SCROLLER_DISABLED : SCROLLER, x, handleY, SCROLLBAR_WIDTH, SCROLLER_HEIGHT);
    }

    /** The offset a scrollbar drawn by {@link #scrollbar} stands for when its handle is dragged to {@code mouseY}. */
    static int scrollOffsetAt(double mouseY, int y, int height, int maxOffset) {
        if (maxOffset <= 0) {
            return 0;
        }
        double travel = height - SCROLLER_HEIGHT - 2;
        double fraction = (mouseY - y - 1 - SCROLLER_HEIGHT / 2.0) / travel;
        return (int) Math.round(Math.max(0.0, Math.min(1.0, fraction)) * maxOffset);
    }

    static void progressBar(GuiGraphics graphics, int x, int y, int width, float fraction) {
        track(graphics, x, y, width);
        int filled = (int) ((width - 2) * Math.max(0f, Math.min(1f, fraction)));
        if (filled > 0) {
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + BAR_HEIGHT - 1, BAR_FILL);
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + 2, 0x40FFFFFF);
        }
    }

    /** A bar of amber stripes sliding along it, for something that is waiting rather than travelling. */
    static void pendingBar(GuiGraphics graphics, int x, int y, int width, long timeMillis, int color) {
        track(graphics, x, y, width);
        int shift = (int) (timeMillis / 120 % STRIPE_PERIOD);
        for (int k = -STRIPE_PERIOD + shift; k < width - 2; k += STRIPE_PERIOD) {
            int from = Math.max(0, k);
            int to = Math.min(width - 2, k + STRIPE_PERIOD / 2);
            if (to > from) {
                graphics.fill(x + 1 + from, y + 1, x + 1 + to, y + BAR_HEIGHT - 1, color);
            }
        }
    }

    /** A bar that does not move: the craft is stuck on something, so the stripes that mean "working on it" stop. */
    static void stalledBar(GuiGraphics graphics, int x, int y, int width, int color) {
        track(graphics, x, y, width);
        graphics.fill(x + 1, y + 1, x + width - 1, y + BAR_HEIGHT - 1, color);
    }

    /** A 9x9 workbench badge, drawn over an item's bottom-right corner to mark something being crafted. */
    static void craftingBadge(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 9, y + 9, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + 8, y + 8, 0xFF9C6B3A);
        graphics.fill(x + 1, y + 1, x + 8, y + 3, 0xFFC89458);
        graphics.fill(x + 4, y + 3, x + 5, y + 8, 0xFF5A3A1A);
        graphics.fill(x + 1, y + 5, x + 8, y + 6, 0xFF5A3A1A);
    }

    private static void track(GuiGraphics graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + BAR_HEIGHT, 0xFF000000);
        graphics.fill(x + 1, y + 1, x + width - 1, y + BAR_HEIGHT - 1, BAR_TRACK);
    }
}
