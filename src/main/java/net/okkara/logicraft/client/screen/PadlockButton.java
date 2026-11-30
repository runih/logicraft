package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** A 16x16 wooden padlock button that shows whether something is unlocked. */
public class PadlockButton extends Button {

    private final BooleanSupplier unlocked;

    public PadlockButton(int x, int y, Component message, BooleanSupplier unlocked, OnPress onPress) {
        super(x, y, 16, 16, message, onPress, Supplier::get);
        this.unlocked = unlocked;
    }

    @Override
    public void renderString(GuiGraphics graphics, Font font, int color) {
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        boolean open = unlocked.getAsBoolean();
        graphics.fill(x, y, x + 16, y + 16, 0xFF5C4122);
        graphics.fill(x + 1, y + 1, x + 15, y + 15, isHoveredOrFocused() ? 0xFFDDBB80 : 0xFFC9A468);
        graphics.fill(x + 1, y + 1, x + 15, y + 2, 0xFFDDBB80);
        graphics.fill(x + 1, y + 1, x + 2, y + 15, 0xFFDDBB80);
        graphics.fill(x + 1, y + 14, x + 15, y + 15, 0xFFA88450);
        graphics.fill(x + 14, y + 1, x + 15, y + 15, 0xFFA88450);
        int shackle = 0xFF4A4A52;
        graphics.fill(x + 5, open ? y + 3 : y + 4, x + 7, y + 9, shackle);
        graphics.fill(x + 5, open ? y + 2 : y + 3, x + 11, open ? y + 4 : y + 5, shackle);
        graphics.fill(x + 9, open ? y + 3 : y + 4, x + 11, open ? y + 5 : y + 9, shackle);
        graphics.fill(x + 3, y + 8, x + 13, y + 14, open ? 0xFF3C9A3C : 0xFFC8A040);
        graphics.fill(x + 3, y + 8, x + 13, y + 9, open ? 0xFF60C860 : 0xFFE8C860);
        graphics.fill(x + 7, y + 10, x + 9, y + 12, 0xFF5C4122);
    }
}
