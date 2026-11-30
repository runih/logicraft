package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * The vanilla light-grey container panel and slot cell at any size, cut from the vanilla dispenser
 * texture, for screens whose height depends on their content.
 */
final class VanillaPanel {

    private static final ResourceLocation DISPENSER = ResourceLocation.withDefaultNamespace("textures/gui/container/dispenser.png");
    private static final int SHEET = 256;
    private static final int SOURCE_WIDTH = 176;
    private static final int SOURCE_HEIGHT = 166;
    private static final int CORNER = 4;

    static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFFC6C6C6);
        int right = x + width - CORNER;
        int bottom = y + height - CORNER;
        graphics.blit(DISPENSER, x, y, 0, 0, CORNER, CORNER, SHEET, SHEET);
        graphics.blit(DISPENSER, right, y, SOURCE_WIDTH - CORNER, 0, CORNER, CORNER, SHEET, SHEET);
        graphics.blit(DISPENSER, x, bottom, 0, SOURCE_HEIGHT - CORNER, CORNER, CORNER, SHEET, SHEET);
        graphics.blit(DISPENSER, right, bottom, SOURCE_WIDTH - CORNER, SOURCE_HEIGHT - CORNER, CORNER, CORNER, SHEET, SHEET);
        graphics.blit(DISPENSER, x + CORNER, y, width - 2 * CORNER, CORNER, 10, 0, 1, CORNER, SHEET, SHEET);
        graphics.blit(DISPENSER, x + CORNER, bottom, width - 2 * CORNER, CORNER, 10, SOURCE_HEIGHT - CORNER, 1, CORNER, SHEET, SHEET);
        graphics.blit(DISPENSER, x, y + CORNER, CORNER, height - 2 * CORNER, 0, 10, CORNER, 1, SHEET, SHEET);
        graphics.blit(DISPENSER, right, y + CORNER, CORNER, height - 2 * CORNER, SOURCE_WIDTH - CORNER, 10, CORNER, 1, SHEET, SHEET);
    }

    /** A slot cell whose top-left is {@code x, y} (one pixel up and left of the slot's item). */
    static void slot(GuiGraphics graphics, int x, int y) {
        graphics.blit(DISPENSER, x, y, 61, 16, 18, 18, SHEET, SHEET);
    }

    private VanillaPanel() {
    }
}
