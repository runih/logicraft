package net.okkara.logicraft.christmas.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.christmas.ChristmasTheme;
import net.okkara.logicraft.christmas.network.SetChristmasOpacityPacket;
import net.okkara.logicraft.christmas.network.ToggleChristmasThemePacket;
import net.okkara.logicraft.client.screen.PowerControllerScreen;

/** Adds the "Christmas" toggle switch and opacity slider to the Settings tab of the Power Controller screen from the outside, without the screen knowing about it. */
@EventBusSubscriber(modid = LogiCraftMod.MODID, value = Dist.CLIENT)
public final class ChristmasControllerToggle {

    private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE = ResourceLocation.withDefaultNamespace("widget/button_highlighted");
    private static final int LABEL_COLOR = 0xFFE0E0E0;
    private static final int LABEL_GAP = 4;
    private static final int SWITCH_WIDTH = 22;
    private static final int SWITCH_HEIGHT = 12;
    private static final int SWITCH_ON_COLOR = 0xFF3C9A3C;
    private static final int SWITCH_OFF_COLOR = 0xFF373737;

    private ChristmasControllerToggle() {
    }

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof PowerControllerScreen screen) || screen.tab() != PowerControllerScreen.Tab.SETTINGS) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        Component label = Component.translatable("gui.logicraft.power_controller.christmas");
        int labelWidth = font.width(label);
        int width = labelWidth + LABEL_GAP + SWITCH_WIDTH;
        event.addListener(new ToggleSwitch(screen.getGuiLeft() + 8, screen.getGuiTop() + PowerControllerScreen.CONTENT_Y, width, labelWidth,
                label, font));
        event.addListener(new OpacitySlider(screen.getGuiLeft() + 8, screen.getGuiTop() + PowerControllerScreen.CONTENT_Y + 22, 160));
    }

    /** Sets how opaque the wrapping is; shown at once, and sent to the server when released. */
    private static final class OpacitySlider extends AbstractSliderButton {

        OpacitySlider(int x, int y, int width) {
            super(x, y, width, 16, Component.empty(), ChristmasTheme.clientOpacity() / 100.0);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("gui.logicraft.power_controller.christmas_opacity", Math.round(value * 100)));
        }

        @Override
        protected void applyValue() {
            ChristmasTheme.setClient(ChristmasTheme.clientEnabled(), (int) Math.round(value * 100));
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            PacketDistributor.sendToServer(new SetChristmasOpacityPacket((int) Math.round(value * 100)));
        }
    }

    /** The label plus a switch in the same style as the pipe screens: dark track with the knob on the left when off, green with the knob on the right when on. */
    private static final class ToggleSwitch extends AbstractWidget {

        private final int labelWidth;
        private final Font font;

        ToggleSwitch(int x, int y, int width, int labelWidth, Component label, Font font) {
            super(x, y, width, 14, label);
            this.labelWidth = labelWidth;
            this.font = font;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            PacketDistributor.sendToServer(new ToggleChristmasThemePacket());
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.drawString(font, getMessage(), getX(), getY() + 3, LABEL_COLOR, false);

            int switchX = getX() + labelWidth + LABEL_GAP;
            int switchY = getY() + 1;
            boolean on = ChristmasTheme.clientEnabled();
            graphics.fill(switchX, switchY, switchX + SWITCH_WIDTH, switchY + SWITCH_HEIGHT, 0xFF000000);
            graphics.fill(switchX + 1, switchY + 1, switchX + SWITCH_WIDTH - 1, switchY + SWITCH_HEIGHT - 1,
                    on ? SWITCH_ON_COLOR : SWITCH_OFF_COLOR);
            int knobX = on ? switchX + SWITCH_WIDTH - 11 : switchX + 1;
            graphics.blitSprite(isHoveredOrFocused() ? BUTTON_HIGHLIGHTED_SPRITE : BUTTON_SPRITE, knobX, switchY + 1, 10, SWITCH_HEIGHT - 2);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
