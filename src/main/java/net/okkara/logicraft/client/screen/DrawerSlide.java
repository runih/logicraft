package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.okkara.logicraft.menu.DrawerMenu;

/** The sliding drawer on the right of a Mobile Chest or Mobile Crafting Grid window, with its knob as the handle. */
final class DrawerSlide {

    private static final float SPEED = 0.2F;
    private static final int PANEL_WIDTH = 176;
    /** How much of a shut drawer still sticks out past the panel. */
    private static final int SHUT_REVEAL = 8;

    private final DrawerMenu menu;
    private final int toggleButton;
    private final ResourceLocation texture;
    private final int openX;
    private final int y;
    private final int width;
    private final int height;
    private final int knobX;
    private final int knobY;
    private float progress;
    private float previous;
    private boolean initialized;

    DrawerSlide(DrawerMenu menu, int toggleButton, ResourceLocation texture, int openX, int y, int width, int height, int knobX, int knobY) {
        this.menu = menu;
        this.toggleButton = toggleButton;
        this.texture = texture;
        this.openX = openX;
        this.y = y;
        this.width = width;
        this.height = height;
        this.knobX = knobX;
        this.knobY = knobY;
    }

    /** Called every tick and before drawing; the first call jumps straight to the synced state instead of sliding. */
    void tick() {
        float target = menu.isDrawerOpen() ? 1.0F : 0.0F;
        if (!initialized) {
            initialized = true;
            progress = target;
            previous = target;
        } else {
            previous = progress;
            progress = progress < target ? Math.min(target, progress + SPEED) : Math.max(target, progress - SPEED);
        }
        menu.setDrawerSlotsVisible(isSettledOpen());
    }

    boolean isSettledOpen() {
        return menu.isDrawerOpen() && progress >= 1.0F;
    }

    private int drawX(float partialTick) {
        float p = Mth.lerp(partialTick, previous, progress);
        p = p * p * (3.0F - 2.0F * p);
        return Math.round(Mth.lerp(p, PANEL_WIDTH + SHUT_REVEAL - width, openX));
    }

    /** Draws the drawer; it has to be drawn before the panel so that it slides out from behind it. */
    void render(GuiGraphics graphics, int left, int top, float partialTick) {
        if (!initialized) {
            tick();
        }
        graphics.blit(texture, left + drawX(partialTick), top + y, 0, 0, width, height, width, height);
    }

    private boolean overKnob(int left, int top, double mouseX, double mouseY) {
        int x = left + drawX(1.0F) + knobX;
        int knobTop = top + y + knobY;
        return mouseX >= x - 1 && mouseX < x + 9 && mouseY >= knobTop - 4 && mouseY < knobTop + 13;
    }

    boolean click(Minecraft minecraft, int left, int top, double mouseX, double mouseY, int button) {
        if (button != 0 || !overKnob(left, top, mouseX, mouseY)) {
            return false;
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        minecraft.gameMode.handleInventoryButtonClick(minecraft.player.containerMenu.containerId, toggleButton);
        return true;
    }

    Component hint(int left, int top, double mouseX, double mouseY) {
        if (!overKnob(left, top, mouseX, mouseY)) {
            return null;
        }
        return Component.translatable(menu.isDrawerOpen() ? "gui.logicraft.drawer.close" : "gui.logicraft.drawer.open");
    }
}
