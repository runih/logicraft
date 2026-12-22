package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The Logistics Tablet's hologram look, shared by every window the tablet opens: glass with scan lines, cyan brackets and glowing
 * pads, plus the uplink "script" that types itself out while the tablet connects to a block.
 */
final class TabletTheme {

    static final int CYAN = 0xFF50EBD2;
    static final int EMERALD = 0xFF3CEB96;
    static final int RED = 0xFFFF7864;
    static final int DIM = 0xFF7FB5AE;
    static final int FAINT = 0xFF4F7F7A;
    static final int TEXT = 0xFFB4DCD6;
    static final int GLASS = 0x6008222A;
    static final int SIGNAL = 0xFFFF4646;
    static final int AMBER = 0xFFFFB347;

    /** The lines typed out while connecting; {@code %s} is the target's name. */
    private static final String[] SCRIPT = {
            "> uplink --target %s",
            "  resolving key card ......... OK",
            "  locating block ............. OK",
            "  handshake [%s]",
            "  verifying key .............. OK",
            "> LINK ESTABLISHED"
    };
    private static final int CHARS_PER_SECOND = 175;
    private static final int LINE_PAUSE_MS = 50;
    private static final int PROGRESS_LINE = 3;
    private static final int PROGRESS_CELLS = 16;
    private static final int PROGRESS_MS = 280;

    private TabletTheme() {
    }

    /** The window's glass pane with scan lines, corner brackets and a highlight along the top edge. */
    static void glass(GuiGraphics graphics, int x0, int y0, int x1, int y1) {
        graphics.fill(x0, y0, x1, y1, GLASS);
        for (int y = y0 + 2; y < y1; y += 4) {
            graphics.fill(x0, y, x1, y + 1, 0x0A80FFE6);
        }
        brackets(graphics, x0, y0, x1, y1, 10, CYAN);
        graphics.fill(x0 + 20, y0, x1 - 20, y0 + 1, 0x4050EBD2);
    }

    static void brackets(GuiGraphics graphics, int x0, int y0, int x1, int y1, int length, int color) {
        graphics.fill(x0, y0, x0 + length, y0 + 1, color);
        graphics.fill(x0, y0, x0 + 1, y0 + length, color);
        graphics.fill(x1 - length, y0, x1, y0 + 1, color);
        graphics.fill(x1 - 1, y0, x1, y0 + length, color);
        graphics.fill(x0, y1 - 1, x0 + length, y1, color);
        graphics.fill(x0, y1 - length, x0 + 1, y1, color);
        graphics.fill(x1 - length, y1 - 1, x1, y1, color);
        graphics.fill(x1 - 1, y1 - length, x1, y1, color);
    }

    /** A soft glow under an item, or a lone dot where there is none. */
    static void pad(GuiGraphics graphics, int x, int y, boolean filled, int alpha) {
        if (filled) {
            graphics.fill(x + 2, y + 15, x + 14, y + 16, alpha << 24 | 0x40FFC8);
            graphics.fill(x + 4, y + 16, x + 12, y + 17, (alpha / 2) << 24 | 0x40FFC8);
        } else {
            graphics.fill(x + 7, y + 8, x + 9, y + 10, (alpha / 2) << 24 | 0x80FFE6);
        }
    }

    /** A glass cell for an item, whose item sits at {@code x, y} (16x16). */
    static void cell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0x3004161C);
        brackets(graphics, x - 2, y - 2, x + 18, y + 18, 4, 0x8050EBD2);
    }

    /** A button in the tablet's glass style; {@code selected} draws it lit, as a chosen tab or preset. */
    static void button(GuiGraphics graphics, Font font, int x, int y, int width, int height, Component label,
                       boolean hovered, boolean active, boolean selected) {
        int accent = !active ? FAINT : selected ? CYAN : hovered ? CYAN : 0xB050EBD2;
        graphics.fill(x, y, x + width, y + height, selected ? 0x6050EBD2 : hovered && active ? 0x4050EBD2 : 0x5004161C);
        graphics.fill(x, y, x + width, y + 1, accent);
        graphics.fill(x, y + height - 1, x + width, y + height, accent);
        graphics.fill(x, y, x + 1, y + height, accent);
        graphics.fill(x + width - 1, y, x + width, y + height, accent);
        graphics.drawCenteredString(font, label, x + width / 2, y + (height - 8) / 2, !active ? FAINT : selected ? 0xFFFFFFFF : TEXT);
    }

    /** A scrollbar groove with a glowing handle; same geometry as {@link TerminalPanel#scrollbar}. */
    static void scrollbar(GuiGraphics graphics, int x, int y, int height, int offset, int maxOffset) {
        int width = TerminalPanel.SCROLLBAR_WIDTH;
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xA050EBD2);
        graphics.fill(x, y, x + width, y + height, 0xE004161C);
        int travel = height - TerminalPanel.SCROLLER_HEIGHT - 2;
        int handleY = y + 1 + (maxOffset <= 0 ? 0 : travel * offset / maxOffset);
        graphics.fill(x + 1, handleY, x + width - 1, handleY + TerminalPanel.SCROLLER_HEIGHT, maxOffset <= 0 ? 0x4050EBD2 : 0xC050EBD2);
    }

    /** A popup pane: dark glass with cyan brackets. */
    static void dialog(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xF0061218);
        graphics.fill(x, y, x + width, y + 1, 0x8050EBD2);
        graphics.fill(x, y + height - 1, x + width, y + height, 0x8050EBD2);
        graphics.fill(x, y, x + 1, y + height, 0x8050EBD2);
        graphics.fill(x + width - 1, y, x + width, y + height, 0x8050EBD2);
        brackets(graphics, x, y, x + width, y + height, 8, CYAN);
    }

    /** The inset pane behind the withdraw grid. */
    static void inset(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0x4004161C);
        brackets(graphics, x, y, x + width, y + height, 6, 0x8050EBD2);
    }

    /** The idle screen: nothing is linked yet. */
    static void renderIdle(GuiGraphics graphics, Font font, int x, int y, int width, int height, long timeMillis) {
        graphics.fill(x, y, x + width, y + height, 0xE004161C);
        header(graphics, font, x, y, width);
        graphics.drawString(font, Component.translatable("gui.logicraft.tablet.insert_card"), x + 8, y + 34, EMERALD, false);
        graphics.drawString(font, timeMillis / 500 % 2 == 0 ? "> _" : ">", x + 8, y + 48, AMBER, false);
        graphics.drawWordWrap(font, Component.translatable("gui.logicraft.tablet.insert_card_hint"), x + 8, y + height - 44, width - 16, DIM);
    }

    private static void header(GuiGraphics graphics, Font font, int x, int y, int width) {
        graphics.drawString(font, "LOGISTICS TABLET // UPLINK", x + 8, y + 8, DIM, false);
        graphics.fill(x + 8, y + 19, x + width - 8, y + 20, 0x4050EBD2);
    }

    /** How long the script takes to type out, so the caller knows when the link counts as established. */
    static long connectDurationMs() {
        long total = 0;
        for (int i = 0; i < SCRIPT.length; i++) {
            total += i == PROGRESS_LINE ? PROGRESS_MS : lineDuration(SCRIPT[i].length());
            total += LINE_PAUSE_MS;
        }
        return total + 120;
    }

    private static long lineDuration(int chars) {
        return chars * 1000L / CHARS_PER_SECOND;
    }

    /** The uplink script typed out for {@code elapsed} milliseconds, with a blinking cursor at its end. */
    static void renderConnecting(GuiGraphics graphics, Font font, int x, int y, int width, int height, String target, long elapsed) {
        graphics.fill(x, y, x + width, y + height, 0xF004161C);
        for (int row = y + 1; row < y + height; row += 3) {
            graphics.fill(x, row, x + width, row + 1, 0x14000000);
        }
        header(graphics, font, x, y, width);
        int lineY = y + 30;
        long remaining = elapsed;
        for (int i = 0; i < SCRIPT.length && remaining >= 0; i++) {
            boolean progress = i == PROGRESS_LINE;
            long duration = progress ? PROGRESS_MS : lineDuration(SCRIPT[i].length());
            String text;
            if (progress) {
                int filled = (int) Math.min(PROGRESS_CELLS, PROGRESS_CELLS * Math.max(0, remaining) / PROGRESS_MS);
                text = String.format(SCRIPT[i], "#".repeat(filled) + ".".repeat(PROGRESS_CELLS - filled));
            } else {
                String full = String.format(SCRIPT[i], target);
                int chars = duration <= 0 ? full.length() : (int) Math.min(full.length(), full.length() * Math.max(0, remaining) / duration);
                text = full.substring(0, chars);
            }
            boolean done = remaining >= duration;
            int color = i == 0 ? AMBER : i == SCRIPT.length - 1 ? EMERALD : DIM;
            graphics.drawString(font, text + (!done && elapsed / 250 % 2 == 0 ? "_" : ""), x + 8, lineY, color, false);
            lineY += 12;
            remaining -= duration + LINE_PAUSE_MS;
        }
    }
}
