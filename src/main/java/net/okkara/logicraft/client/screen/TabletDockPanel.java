package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.okkara.logicraft.item.TabletPower;
import net.okkara.logicraft.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.RemoteVaultMenu;
import net.okkara.logicraft.menu.TabletDockView;
import net.okkara.logicraft.network.RenameCardPacket;

import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * The Logistics Tablet's card dock on the right of its window: the key card rows, the signal key and its toggle. Every window the
 * tablet opens (vault or crafting grid) draws and handles it through this class, so the dock looks and acts the same everywhere.
 */
final class TabletDockPanel {

    static final int WIDTH = 300;
    private static final int TEXT_WIDTH = 72;
    private static final int TOGGLE_OFFSET_Y = 11;
    private static final int TOGGLE_WIDTH = 20;
    private static final int TOGGLE_HEIGHT = 10;
    private static final int STAGE_DIVIDER_X = 194;
    private static final int TEXT_OFFSET = 22;

    private final TabletDockView view;
    private final AbstractContainerMenu menu;
    private final IntSupplier left;
    private final IntSupplier top;
    private final Font font;
    private final int shift;
    private final int keyX;
    private final int textX;
    private final int width;
    private int hoveredCard = -1;
    private EditBox renameBox;
    private int renameRow = -1;

    TabletDockPanel(TabletDockView view, AbstractContainerMenu menu, Font font, IntSupplier left, IntSupplier top, int shift) {
        this.view = view;
        this.menu = menu;
        this.font = font;
        this.left = left;
        this.top = top;
        this.shift = shift;
        this.keyX = RemoteVaultMenu.KEY_X + shift;
        this.textX = keyX + TEXT_OFFSET;
        this.width = WIDTH + shift;
    }

    static boolean isDockSlot(Slot slot) {
        return slot.x >= RemoteVaultMenu.KEY_X && !(slot.container instanceof net.minecraft.world.entity.player.Inventory);
    }

    boolean renaming() {
        return renameBox != null;
    }

    // ---- drawing ----

    /** The divider between the stage and the dock, and the signal keys' toggles. */
    void renderChrome(GuiGraphics graphics, int mouseX, int mouseY) {
        int x0 = left.getAsInt();
        int y0 = top.getAsInt();
        graphics.fill(x0 + STAGE_DIVIDER_X + shift, y0 + 14, x0 + STAGE_DIVIDER_X + shift + 1, y0 + 150, 0x3050EBD2);
        hoveredCard = cardAt(mouseX, mouseY);
        renderBattery(graphics);
        for (int i = 0; i < view.signalCount(); i++) {
            renderToggle(graphics, i, mouseX, mouseY);
        }
    }

    private static final int BATTERY_Y = 170;

    private static ItemStack heldTablet() {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            for (InteractionHand hand : InteractionHand.values()) {
                if (player.getItemInHand(hand).is(ModItems.LOGISTICS_TABLET.get())) {
                    return player.getItemInHand(hand);
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Whether the player holds a tablet with no charge, which is why its window is offline. */
    static boolean outOfPower() {
        ItemStack tablet = heldTablet();
        return !tablet.isEmpty() && !TabletPower.hasPower(tablet);
    }

    private static int batteryColor(float fraction) {
        return fraction <= 0f ? TabletTheme.RED : fraction < 0.2f ? TabletTheme.AMBER : TabletTheme.CYAN;
    }

    /** The tablet's charge: a glass bar below the cards, segmented like a battery. */
    private void renderBattery(GuiGraphics graphics) {
        ItemStack tablet = heldTablet();
        if (tablet.isEmpty()) {
            return;
        }
        float fraction = (float) TabletPower.stored(tablet) / TabletPower.CAPACITY;
        int x = left.getAsInt() + keyX;
        int y = top.getAsInt() + BATTERY_Y;
        int w = width - 8 - keyX;
        int color = batteryColor(fraction);
        if (fraction <= 0f && System.currentTimeMillis() / 400 % 2 == 0) {
            graphics.fill(x - 1, y - 1, x + w + 3, y + 9, 0x60FF3B3B);
        }
        graphics.fill(x, y, x + w, y + 8, 0x5004161C);
        TabletTheme.brackets(graphics, x - 1, y - 1, x + w + 1, y + 9, 3, color);
        int filled = Math.round((w - 4) * fraction);
        graphics.fill(x + 2, y + 2, x + 2 + filled, y + 6, color);
        for (int segment = 1; segment < 10; segment++) {
            int sx = x + 2 + (w - 4) * segment / 10;
            graphics.fill(sx, y + 2, sx + 1, y + 6, 0x8004161C);
        }
        graphics.fill(x + w + 1, y + 2, x + w + 3, y + 6, color);
    }

    /** The bracket frame for a dock slot, drawn at its screen position. */
    void renderSlotFrame(GuiGraphics graphics, Slot slot) {
        int x = left.getAsInt() + slot.x;
        int y = top.getAsInt() + slot.y;
        cardFrame(graphics, x, y, slot.getContainerSlot());
    }

    /** A card with a signal key that is switched off is drawn subdued. */
    private boolean toned(int index) {
        return !view.signalKey(index).isEmpty() && !signalSending(index);
    }

    private boolean signalSending(int index) {
        return view.signalOn(index) && !view.signalKey(index).isEmpty();
    }

    private void cardFrame(GuiGraphics graphics, int x, int y, int index) {
        boolean linked = RemoteLink.get(view.card(index)) != null;
        boolean active = linked && index == view.activeCard();
        if (active) {
            graphics.fill(x - 3, y - 3, x + 19, y + 19, 0x403CEB96);
        }
        if (signalSending(index)) {
            graphics.fill(x - 3, y - 3, x + 19, y + 19, 0x503CEB96);
        }
        TabletTheme.brackets(graphics, x - 2, y - 2, x + 18, y + 18, 5,
                signalSending(index) || active ? TabletTheme.EMERALD : toned(index) ? 0x6050EBD2 : linked ? TabletTheme.CYAN : 0x6050EBD2);
        if (view.card(index).isEmpty()) {
            graphics.fill(x + 7, y + 8, x + 9, y + 10, 0x6050EBD2);
        }
    }

    private void renderToggle(GuiGraphics graphics, int index, int mouseX, int mouseY) {
        boolean enabled = !view.signalKey(index).isEmpty();
        if (!enabled) {
            return;
        }
        int x = left.getAsInt() + textX;
        int y = top.getAsInt() + RemoteVaultMenu.KEY_Y + index * RemoteVaultMenu.KEY_PITCH + TOGGLE_OFFSET_Y;
        boolean on = signalSending(index);
        int accent = on ? TabletTheme.EMERALD : TabletTheme.FAINT;
        if (overToggle(index, mouseX, mouseY)) {
            accent = on ? 0xFF8CFFC8 : TabletTheme.CYAN;
        }
        graphics.fill(x, y, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, on ? 0x503CEB96 : 0x40000000);
        graphics.fill(x, y, x + TOGGLE_WIDTH, y + 1, accent);
        graphics.fill(x, y + TOGGLE_HEIGHT - 1, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, accent);
        graphics.fill(x, y, x + 1, y + TOGGLE_HEIGHT, accent);
        graphics.fill(x + TOGGLE_WIDTH - 1, y, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, accent);
        int knobX = on ? x + TOGGLE_WIDTH - 9 : x + 2;
        graphics.fill(knobX, y + 2, knobX + 7, y + TOGGLE_HEIGHT - 2, on ? TabletTheme.EMERALD : 0xFF466068);
    }

    /** The dock's text, in the window's label coordinate space (origin at the window's top-left). */
    void renderLabels(GuiGraphics graphics) {
        graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.cards"), keyX, 6, TabletTheme.CYAN, false);
        ItemStack tablet = heldTablet();
        if (!tablet.isEmpty()) {
            float fraction = (float) TabletPower.stored(tablet) / TabletPower.CAPACITY;
            Component percent = Component.translatable("gui.logicraft.remote_vault.battery", Math.round(fraction * 100));
            boolean dark = fraction <= 0f && System.currentTimeMillis() / 400 % 2 == 0;
            graphics.drawString(font, percent, keyX, BATTERY_Y - 11, dark ? TabletTheme.FAINT : batteryColor(fraction), false);
        }
        boolean online = view.online();
        Component status = Component.translatable(online ? "gui.logicraft.remote_vault.stable"
                : outOfPower() ? "gui.logicraft.remote_vault.out_of_power" : "gui.logicraft.remote_vault.no_signal");
        graphics.drawString(font, status, width - 6 - font.width(status), 6, online ? TabletTheme.EMERALD : TabletTheme.RED, false);
        for (int i = 0; i < view.cardCount(); i++) {
            renderCardText(graphics, i);
        }
    }

    private void renderCardText(GuiGraphics graphics, int index) {
        ItemStack card = view.card(index);
        int y = RemoteVaultMenu.KEY_Y + index * RemoteVaultMenu.KEY_PITCH;
        RemoteLink.Link link = RemoteLink.get(card);
        if (card.isEmpty()) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.empty_slot"), textX, y + 4, TabletTheme.FAINT, false);
            return;
        }
        boolean active = link != null && index == view.activeCard();
        boolean hasSignal = !view.signalKey(index).isEmpty();
        int nameColor = signalSending(index) ? TabletTheme.EMERALD
                : active ? 0xFFFFFFFF : index == hoveredCard ? TabletTheme.CYAN : toned(index) || link == null ? TabletTheme.DIM : TabletTheme.TEXT;
        String name;
        if (card.has(DataComponents.CUSTOM_NAME)) {
            name = card.getHoverName().getString();
        } else if (link != null) {
            name = link.pos().pos().getX() + " " + link.pos().pos().getY() + " " + link.pos().pos().getZ();
        } else {
            name = Component.translatable("gui.logicraft.remote_vault.blank_card").getString();
        }
        graphics.drawString(font, font.plainSubstrByWidth(name, TEXT_WIDTH), textX, y + (hasSignal ? 0 : link == null ? 4 : 0), nameColor, false);
        int subX = hasSignal ? textX + TOGGLE_WIDTH + 4 : textX;
        int subY = hasSignal ? y + TOGGLE_OFFSET_Y + 1 : y + 10;
        if (link != null) {
            Component sub = active
                    ? Component.translatable("gui.logicraft.remote_vault.active")
                    : Component.literal(link.pos().dimension().location().getPath());
            graphics.drawString(font, font.plainSubstrByWidth(sub.getString(), TEXT_WIDTH - (subX - textX)), subX, subY,
                    active ? TabletTheme.EMERALD : index == hoveredCard ? TabletTheme.CYAN : TabletTheme.DIM, false);
        }
    }

    /** The rename box, drawn above everything else. */
    void renderOverlay(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (renameBox != null) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 400);
            renameBox.render(graphics, mouseX, mouseY, partialTick);
            graphics.pose().popPose();
        }
    }

    // ---- input ----

    /** The card slot row under the mouse, or -1. */
    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < left.getAsInt() + keyX + 20 || mouseX >= left.getAsInt() + width - 2) {
            return -1;
        }
        int row = (int) Math.floor((mouseY - top.getAsInt() - RemoteVaultMenu.KEY_Y + 4) / RemoteVaultMenu.KEY_PITCH);
        return row >= 0 && row < view.cardCount() ? row : -1;
    }

    private ItemStack itemAt(int slot) {
        return view.card(slot);
    }

    private int rowY(int slot) {
        return RemoteVaultMenu.KEY_Y + slot * RemoteVaultMenu.KEY_PITCH;
    }

    /** The card row under the mouse that could be picked (linked, not the active one), or -1. */
    private int cardAt(double mouseX, double mouseY) {
        int row = rowAt(mouseX, mouseY);
        return row >= 0 && row < view.cardCount() && RemoteLink.get(view.card(row)) != null && row != view.activeCard() ? row : -1;
    }

    /** The signal key whose toggle is under the mouse, or -1. */
    private int toggleAt(double mouseX, double mouseY) {
        for (int i = 0; i < view.signalCount(); i++) {
            if (!view.signalKey(i).isEmpty() && overToggle(i, mouseX, mouseY)) {
                return i;
            }
        }
        return -1;
    }

    private boolean overToggle(int index, double mouseX, double mouseY) {
        int x = left.getAsInt() + textX;
        int y = top.getAsInt() + RemoteVaultMenu.KEY_Y + index * RemoteVaultMenu.KEY_PITCH + TOGGLE_OFFSET_Y;
        return mouseX >= x && mouseX < x + TOGGLE_WIDTH && mouseY >= y && mouseY < y + TOGGLE_HEIGHT;
    }

    private void startRename(int row) {
        ItemStack card = itemAt(row);
        renameRow = row;
        renameBox = new EditBox(font, left.getAsInt() + keyX + 20, top.getAsInt() + rowY(row),
                width - keyX - 24, 12, Component.translatable("gui.logicraft.link.rename"));
        renameBox.setMaxLength(RenameCardPacket.MAX_LENGTH);
        renameBox.setValue(card.has(DataComponents.CUSTOM_NAME) ? card.getHoverName().getString() : "");
        renameBox.setFocused(true);
    }

    private void finishRename(boolean save) {
        if (save && renameBox != null) {
            PacketDistributor.sendToServer(new RenameCardPacket(renameRow, renameBox.getValue()));
        }
        renameBox = null;
        renameRow = -1;
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (renameBox == null) {
            return false;
        }
        if (keyCode == 257 || keyCode == 335) {
            finishRename(true);
        } else if (keyCode == 256) {
            finishRename(false);
        } else {
            renameBox.keyPressed(keyCode, scanCode, modifiers);
        }
        return true;
    }

    boolean charTyped(char codePoint, int modifiers) {
        return renameBox != null && renameBox.charTyped(codePoint, modifiers);
    }

    /** Handles a click in the dock; returns true when it was consumed. */
    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (renameBox != null) {
            if (renameBox.isMouseOver(mouseX, mouseY)) {
                renameBox.mouseClicked(mouseX, mouseY, button);
            } else {
                finishRename(true);
            }
            return true;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int renameTarget = rowAt(mouseX, mouseY);
        if (button == 1 && renameTarget >= 0 && !itemAt(renameTarget).isEmpty()) {
            startRename(renameTarget);
            return true;
        }
        int toggle = toggleAt(mouseX, mouseY);
        if (button == 0 && toggle >= 0 && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteVaultMenu.SIGNAL_BUTTON + toggle);
            return true;
        }
        int row = cardAt(mouseX, mouseY);
        if (button == 0 && row >= 0 && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteVaultMenu.SELECT_BUTTON_BASE + row);
            return true;
        }
        return false;
    }
}
