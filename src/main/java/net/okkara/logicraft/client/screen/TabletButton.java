package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** A push button in the tablet's glass style. */
final class TabletButton extends Button {

    private final Font font;

    TabletButton(Font font, int x, int y, int width, int height, Component label, OnPress onPress) {
        super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
        this.font = font;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletTheme.button(graphics, font, getX(), getY(), width, height, getMessage(), isHoveredOrFocused(), active, false);
    }
}
