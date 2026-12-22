package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** A text field tinted cyan for the tablet. */
final class ThemedEditBox extends EditBox {

    ThemedEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        setTextColor(TabletTheme.TEXT);
        setTextColorUneditable(TabletTheme.FAINT);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.setColor(0.45f, 0.95f, 0.85f, 1f);
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        graphics.setColor(1f, 1f, 1f, 1f);
    }
}
