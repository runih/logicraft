package net.okkara.logicraft.client.screen;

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
import net.okkara.logicraft.item.PairedSignalKeyItem;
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
    private static final int SIGNAL_DIVIDER_Y = 150;
    private static final int TOGGLE_OFFSET_Y = 11;
    private static final int SIGNAL_HEADER_Y = 154;
    private static final int TOGGLE_WIDTH = 44;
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

    /** The divider between the stage and the dock, the signal divider and the toggle. */
    void renderChrome(GuiGraphics graphics, int mouseX, int mouseY) {
        int x0 = left.getAsInt();
        int y0 = top.getAsInt();
        graphics.fill(x0 + STAGE_DIVIDER_X + shift, y0 + 14, x0 + STAGE_DIVIDER_X + shift + 1, y0 + 150, 0x3050EBD2);
        graphics.fill(x0 + keyX - 4, y0 + SIGNAL_DIVIDER_Y, x0 + width - 8, y0 + SIGNAL_DIVIDER_Y + 1, 0x4050EBD2);
        hoveredCard = cardAt(mouseX, mouseY);
        for (int i = 0; i < view.signalCount(); i++) {
            renderToggle(graphics, i, mouseX, mouseY);
        }
    }

    /** The bracket frame for a dock slot, drawn at its screen position. */
    void renderSlotFrame(GuiGraphics graphics, Slot slot) {
        int x = left.getAsInt() + slot.x;
        int y = top.getAsInt() + slot.y;
        if (slot.getContainerSlot() >= view.cardCount()) {
            signalFrame(graphics, x, y, slot.getContainerSlot() - view.cardCount());
        } else {
            cardFrame(graphics, x, y, slot.getContainerSlot());
        }
    }

    private boolean signalSending(int index) {
        return view.signalOn(index) && !view.signalKey(index).isEmpty();
    }

    private void signalFrame(GuiGraphics graphics, int x, int y, int index) {
        boolean sending = signalSending(index);
        if (sending) {
            graphics.fill(x - 3, y - 3, x + 19, y + 19, 0x46FF4646);
        }
        boolean empty = view.signalKey(index).isEmpty();
        TabletTheme.brackets(graphics, x - 2, y - 2, x + 18, y + 18, 5, sending ? TabletTheme.SIGNAL : empty ? 0x6050EBD2 : TabletTheme.CYAN);
        if (empty) {
            graphics.fill(x + 7, y + 8, x + 9, y + 10, 0x6050EBD2);
        }
    }

    private void cardFrame(GuiGraphics graphics, int x, int y, int index) {
        boolean linked = RemoteLink.get(view.card(index)) != null;
        boolean active = linked && index == view.activeCard();
        if (active) {
            graphics.fill(x - 3, y - 3, x + 19, y + 19, 0x403CEB96);
        }
        TabletTheme.brackets(graphics, x - 2, y - 2, x + 18, y + 18, 5, active ? TabletTheme.EMERALD : linked ? TabletTheme.CYAN : 0x6050EBD2);
        if (view.card(index).isEmpty()) {
            graphics.fill(x + 7, y + 8, x + 9, y + 10, 0x6050EBD2);
        }
    }

    private int signalRowY(int index) {
        return RemoteVaultMenu.SIGNAL_Y + index * RemoteVaultMenu.SIGNAL_PITCH;
    }

    private void renderToggle(GuiGraphics graphics, int index, int mouseX, int mouseY) {
        boolean enabled = !view.signalKey(index).isEmpty();
        if (!enabled) {
            return;
        }
        int x = left.getAsInt() + textX;
        int y = top.getAsInt() + signalRowY(index) + TOGGLE_OFFSET_Y;
        boolean on = signalSending(index);
        int accent = on ? TabletTheme.SIGNAL : TabletTheme.CYAN;
        if (overToggle(index, mouseX, mouseY)) {
            accent = on ? 0xFFFF8A80 : TabletTheme.EMERALD;
        }
        graphics.fill(x, y, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, on ? 0x50FF4646 : 0x40000000);
        graphics.fill(x, y, x + TOGGLE_WIDTH, y + 1, accent);
        graphics.fill(x, y + TOGGLE_HEIGHT - 1, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, accent);
        graphics.fill(x, y, x + 1, y + TOGGLE_HEIGHT, accent);
        graphics.fill(x + TOGGLE_WIDTH - 1, y, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, accent);
        int knobX = on ? x + TOGGLE_WIDTH - 9 : x + 2;
        graphics.fill(knobX, y + 2, knobX + 7, y + TOGGLE_HEIGHT - 2, on ? TabletTheme.SIGNAL : 0xFF466068);
    }

    /** The dock's text, in the window's label coordinate space (origin at the window's top-left). */
    void renderLabels(GuiGraphics graphics) {
        graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.cards"), keyX, 6, TabletTheme.CYAN, false);
        boolean online = view.online();
        Component status = Component.translatable(online ? "gui.logicraft.remote_vault.stable" : "gui.logicraft.remote_vault.no_signal");
        graphics.drawString(font, status, width - 6 - font.width(status), 6, online ? TabletTheme.EMERALD : TabletTheme.RED, false);
        for (int i = 0; i < view.cardCount(); i++) {
            renderCardText(graphics, i);
        }
        boolean anySending = false;
        for (int i = 0; i < view.signalCount(); i++) {
            anySending |= signalSending(i);
        }
        graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.signal"), keyX, SIGNAL_HEADER_Y,
                anySending ? TabletTheme.SIGNAL : TabletTheme.CYAN, false);
        for (int i = 0; i < view.signalCount(); i++) {
            renderSignalText(graphics, i);
        }
    }

    private void renderSignalText(GuiGraphics graphics, int index) {
        ItemStack key = view.signalKey(index);
        int y = signalRowY(index);
        if (key.isEmpty() || SignalLink.get(key) == null) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.signal_key_empty"), textX, y + 4, TabletTheme.FAINT, false);
            return;
        }
        boolean sending = signalSending(index);
        String name = key.has(DataComponents.CUSTOM_NAME)
                ? key.getHoverName().getString()
                : Component.translatable("item.logicraft.signal_key.channel", SignalLink.shortId(SignalLink.get(key))).getString();
        graphics.drawString(font, font.plainSubstrByWidth(name, TEXT_WIDTH), textX, y, sending ? TabletTheme.SIGNAL : 0xFFFFFFFF, false);
        graphics.drawString(font, Component.translatable(sending ? "gui.logicraft.remote_vault.signal_on" : "gui.logicraft.remote_vault.signal_off"),
                textX + 4, y + TOGGLE_OFFSET_Y + 1, sending ? 0xFFFFDCD7 : TabletTheme.DIM, false);
        graphics.drawString(font, Integer.toString(PairedSignalKeyItem.level(key)), textX + TOGGLE_WIDTH + 4, y + TOGGLE_OFFSET_Y + 1, TabletTheme.FAINT, false);
    }

    private void renderCardText(GuiGraphics graphics, int index) {
        ItemStack card = view.card(index);
        int y = RemoteVaultMenu.KEY_Y + index * RemoteVaultMenu.KEY_PITCH;
        RemoteLink.Link link = RemoteLink.get(card);
        if (card.isEmpty()) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.empty_slot"), textX, y + 4, TabletTheme.FAINT, false);
            return;
        }
        if (link == null) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.blank_card"), textX, y + 4, TabletTheme.DIM, false);
            return;
        }
        boolean active = index == view.activeCard();
        String name = card.has(DataComponents.CUSTOM_NAME)
                ? card.getHoverName().getString()
                : link.pos().pos().getX() + " " + link.pos().pos().getY() + " " + link.pos().pos().getZ();
        graphics.drawString(font, font.plainSubstrByWidth(name, TEXT_WIDTH), textX, y,
                active ? 0xFFFFFFFF : index == hoveredCard ? TabletTheme.CYAN : TabletTheme.TEXT, false);
        Component sub = active
                ? Component.translatable("gui.logicraft.remote_vault.active")
                : Component.literal(link.pos().dimension().location().getPath());
        graphics.drawString(font, sub, textX, y + 10, active ? TabletTheme.EMERALD : index == hoveredCard ? TabletTheme.CYAN : TabletTheme.DIM, false);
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

    /** The container slot of the card or signal key row under the mouse (cards first, then signal keys), or -1. */
    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < left.getAsInt() + keyX + 20 || mouseX >= left.getAsInt() + width - 2) {
            return -1;
        }
        double y = mouseY - top.getAsInt();
        int card = (int) Math.floor((y - RemoteVaultMenu.KEY_Y + 4) / RemoteVaultMenu.KEY_PITCH);
        if (card >= 0 && card < view.cardCount()) {
            return card;
        }
        int signal = (int) Math.floor((y - RemoteVaultMenu.SIGNAL_Y + 4) / RemoteVaultMenu.SIGNAL_PITCH);
        return signal >= 0 && signal < view.signalCount() ? view.cardCount() + signal : -1;
    }

    private ItemStack itemAt(int slot) {
        return slot < view.cardCount() ? view.card(slot) : view.signalKey(slot - view.cardCount());
    }

    private int rowY(int slot) {
        return slot < view.cardCount() ? RemoteVaultMenu.KEY_Y + slot * RemoteVaultMenu.KEY_PITCH : signalRowY(slot - view.cardCount());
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
        int y = top.getAsInt() + signalRowY(index) + TOGGLE_OFFSET_Y;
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
