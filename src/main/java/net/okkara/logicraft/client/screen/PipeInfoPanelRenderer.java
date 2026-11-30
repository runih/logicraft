package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/**
 * Draws the priority/pass-through-counter lines shared by every "smart" pipe's GUI — {@link
 * PipeInfoScreen} on its own for Routing/Supply/Extractor/Default, and inline alongside their own
 * functional content for {@link RequestPipeScreen}/{@link WithdrawPipeScreen}. The routing table
 * itself lives in its own scrollable window ({@link RoutingTableScreen}), opened from a button
 * each of those screens adds next to these two lines. Kept as static helpers rather than a common
 * base screen class since the screens it's shared across extend {@code AbstractContainerScreen}
 * over unrelated menu types.
 */
final class PipeInfoPanelRenderer {

    static void renderPriorityLabel(GuiGraphics graphics, Font font, int x, int y, int priority) {
        graphics.drawString(font, Component.translatable("gui.logicraft.pipe_info.priority", priority), x, y, 0xFFFFFFFF, false);
    }

    static void renderItemsRouted(GuiGraphics graphics, Font font, int x, int y, int itemsRouted) {
        graphics.drawString(font, Component.translatable("gui.logicraft.pipe_info.items_routed", itemsRouted), x, y, 0xFF909090, false);
    }

    static String abbreviateDirection(Direction direction) {
        return switch (direction) {
            case NORTH -> "N";
            case SOUTH -> "S";
            case EAST -> "E";
            case WEST -> "W";
            case UP -> "U";
            case DOWN -> "D";
        };
    }

    private PipeInfoPanelRenderer() {
    }
}
