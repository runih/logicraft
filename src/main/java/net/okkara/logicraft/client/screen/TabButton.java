package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/** A toggle-style button: drawn pressed in (dark, white text) while {@code selected} says so, a raised button otherwise. */
final class TabButton extends AbstractWidget {

    private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE =
            ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    private static final int SELECTED_COLOR = 0xFF373737;
    static final int HEIGHT = 14;

    private final Font font;
    private final BooleanSupplier selected;
    private final Runnable onPress;
    private boolean themed;
    private IntSupplier highlight = () -> 0;

    TabButton(Font font, int x, int y, int width, Component label, BooleanSupplier selected, Runnable onPress) {
        super(x, y, width, HEIGHT, label);
        this.font = font;
        this.selected = selected;
        this.onPress = onPress;
    }

    TabButton themed(boolean themed) {
        this.themed = themed;
        return this;
    }

    /** Outlines the tab in the ARGB colour {@code highlight} returns (0 for none) while the tab isn't the one selected. */
    TabButton highlightWith(IntSupplier highlight) {
        this.highlight = highlight;
        return this;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        onPress.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBody(graphics);
        int color = highlight.getAsInt();
        if (color != 0 && active && !selected.getAsBoolean()) {
            graphics.renderOutline(getX(), getY(), width, height, color);
            graphics.renderOutline(getX() + 1, getY() + 1, width - 2, height - 2, color & 0x80FFFFFF);
        }
    }

    private void renderBody(GuiGraphics graphics) {
        if (themed) {
            TabletTheme.button(graphics, font, getX(), getY(), width, height, getMessage(), isHoveredOrFocused(), active, selected.getAsBoolean());
            return;
        }
        if (selected.getAsBoolean()) {
            graphics.fill(getX(), getY(), getX() + width, getY() + height, 0xFF000000);
            graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, SELECTED_COLOR);
        } else {
            graphics.blitSprite(isHoveredOrFocused() ? BUTTON_HIGHLIGHTED_SPRITE : BUTTON_SPRITE, getX(), getY(), width, height);
        }
        graphics.drawCenteredString(font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2, 0xFFFFFFFF);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
