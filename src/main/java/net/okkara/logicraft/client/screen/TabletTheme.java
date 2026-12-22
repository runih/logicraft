package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The Logistics Tablet's look: a dark bezel around phosphor-green screens with faint scan lines, and an uplink "script" that
 * types itself out while the tablet connects to a block.
 */
final class TabletTheme {

    static final int BEZEL = 0xFF12171C;
    static final int BEZEL_LIGHT = 0xFF2A3640;
    static final int SCREEN = 0xFF04100A;
    static final int GREEN = 0xFF3CFF8A;
    static final int GREEN_DIM = 0xFF1E8A4C;
    static final int GREEN_FAINT = 0xFF0B2A18;
    static final int AMBER = 0xFFFFB347;
    static final int RED = 0xFFFF5F56;

    /** The lines typed out while connecting; {@code %s} is the target's name. */
    private static final String[] SCRIPT = {
            "> uplink --target %s",
            "  resolving key card ......... OK",
            "  locating block ............. OK",
            "  handshake [%s]",
            "  verifying key .............. OK",
            "> LINK ESTABLISHED"
    };
    private static final int CHARS_PER_SECOND = 70;
    private static final int LINE_PAUSE_MS = 120;
    private static final int PROGRESS_LINE = 3;
    private static final int PROGRESS_CELLS = 16;
    private static final int PROGRESS_MS = 700;

    private TabletTheme() {
    }

    static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y + 1, x + width, y + height - 1, BEZEL);
        graphics.fill(x + 1, y, x + width - 1, y + height, BEZEL);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, BEZEL_LIGHT);
        graphics.fill(x + 1, y + 1, x + 2, y + height - 1, BEZEL_LIGHT);
        graphics.fill(x + 2, y + height - 2, x + width - 1, y + height - 1, 0xFF05080A);
        graphics.fill(x + width - 2, y + 2, x + width - 1, y + height - 1, 0xFF05080A);
    }

    /** A recessed phosphor screen with scan lines, framed in the bezel's light edge. */
    static void screen(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFF05080A);
        graphics.fill(x, y, x + width, y + height, SCREEN);
        for (int row = y + 1; row < y + height; row += 3) {
            graphics.fill(x, row, x + width, row + 1, 0x14000000);
        }
        graphics.fill(x - 1, y + height + 1, x + width + 1, y + height + 2, BEZEL_LIGHT);
    }

    /** One 18x18 slot cell whose top-left corner is {@code x, y}. */
    static void slot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, GREEN_DIM);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, SCREEN);
        graphics.fill(x + 1, y + 1, x + 17, y + 2, GREEN_FAINT);
        graphics.fill(x + 1, y + 1, x + 2, y + 17, GREEN_FAINT);
    }

    static void divider(GuiGraphics graphics, int x, int y, int height) {
        graphics.fill(x, y, x + 1, y + height, 0xFF05080A);
        graphics.fill(x + 1, y, x + 2, y + height, BEZEL_LIGHT);
    }

    /** The idle screen: nothing is linked yet. */
    static void renderIdle(GuiGraphics graphics, Font font, int x, int y, int width, int height, long timeMillis) {
        screen(graphics, x, y, width, height);
        graphics.drawString(font, "LOGISTICS TABLET // UPLINK", x + 8, y + 8, GREEN_DIM, false);
        graphics.fill(x + 8, y + 19, x + width - 8, y + 20, GREEN_FAINT);
        graphics.drawString(font, Component.translatable("gui.logicraft.tablet.insert_card"), x + 8, y + 34, GREEN, false);
        boolean cursor = timeMillis / 500 % 2 == 0;
        graphics.drawString(font, cursor ? "> _" : ">", x + 8, y + 48, AMBER, false);
        graphics.drawWordWrap(font, Component.translatable("gui.logicraft.tablet.insert_card_hint"), x + 8, y + height - 36, width - 16, GREEN_DIM);
    }

    /** How long the script takes to type out, so the caller knows when the link counts as established. */
    static long connectDurationMs() {
        long total = 0;
        for (int i = 0; i < SCRIPT.length; i++) {
            total += i == PROGRESS_LINE ? PROGRESS_MS : lineDuration(SCRIPT[i].length());
            total += LINE_PAUSE_MS;
        }
        return total + 300;
    }

    private static long lineDuration(int chars) {
        return chars * 1000L / CHARS_PER_SECOND;
    }

    /** The uplink script typed out for {@code elapsed} milliseconds, with a blinking cursor at its end. */
    static void renderConnecting(GuiGraphics graphics, Font font, int x, int y, int width, int height, String target, long elapsed) {
        screen(graphics, x, y, width, height);
        graphics.drawString(font, "LOGISTICS TABLET // UPLINK", x + 8, y + 8, GREEN_DIM, false);
        graphics.fill(x + 8, y + 19, x + width - 8, y + 20, GREEN_FAINT);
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
            boolean last = i == SCRIPT.length - 1;
            int color = i == 0 ? AMBER : last ? GREEN : GREEN_DIM;
            graphics.drawString(font, text + (!done && elapsed / 250 % 2 == 0 ? "_" : ""), x + 8, lineY, color, false);
            lineY += 12;
            remaining -= duration + LINE_PAUSE_MS;
        }
    }

    /** The settled uplink panel: what the tablet is linked to, plus a placeholder frame where the withdraw grid will go. */
    static void renderConnected(GuiGraphics graphics, Font font, int x, int y, int width, int height, String target, String owner,
                                String keyId, long timeMillis) {
        screen(graphics, x, y, width, height);
        graphics.drawString(font, "UPLINK // " + target, x + 8, y + 8, GREEN, false);
        graphics.fill(x + 8, y + 19, x + width - 8, y + 20, GREEN_DIM);
        graphics.drawString(font, Component.translatable("gui.logicraft.tablet.owner", owner), x + 8, y + 26, GREEN_DIM, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.tablet.key", keyId), x + 8, y + 38, GREEN_DIM, false);
        boolean blink = timeMillis / 700 % 2 == 0;
        graphics.drawString(font, Component.translatable("gui.logicraft.tablet.link_stable"), x + 8, y + 50, blink ? GREEN : GREEN_DIM, false);

        int gridTop = y + 68;
        graphics.drawString(font, Component.translatable("gui.logicraft.tablet.withdraw"), x + 8, gridTop - 2, AMBER, false);
        int cellsTop = gridTop + 10;
        int columns = (width - 16) / 18;
        int rows = Math.max(1, (y + height - 8 - cellsTop) / 18);
        int gridLeft = x + 8 + (width - 16 - columns * 18) / 2;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < columns; col++) {
                slot(graphics, gridLeft + col * 18, cellsTop + row * 18);
            }
        }
        graphics.drawCenteredString(font, Component.translatable("gui.logicraft.tablet.withdraw_pending"),
                x + width / 2, cellsTop + rows * 9 - 4, GREEN_DIM);
    }
}
