package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.network.RenameCardPacket;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.LinkAccess;
import net.okkara.logicraft.item.RemoteChestItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.RemoteVaultMenu;
import net.okkara.logicraft.menu.StorageVaultMenu;

import java.util.UUID;

/**
 * The vault window restyled as a hologram: no panel and no slot boxes, just glass, cyan brackets and glowing pads under the
 * items. Beside it sits a dock for the Remote Key Cards, with the active card of a Remote Chest lit.
 */
public class RemoteVaultScreen extends StorageVaultScreen {

    private static final int CYAN = 0xFF50EBD2;
    private static final int EMERALD = 0xFF3CEB96;
    private static final int RED = 0xFFFF7864;
    private static final int DIM = 0xFF7FB5AE;
    private static final int GLASS = 0x6008222A;
    private static final int DIVIDER_X = 194;
    private static final int TEXT_X = RemoteVaultMenu.KEY_X + 22;
    private static final int TEXT_WIDTH = 72;
    private static final int SIGNAL = 0xFFFF4646;
    private static final int SIGNAL_DIVIDER_Y = 150;
    private static final int TOGGLE_X = RemoteVaultMenu.KEY_X;
    private static final int TOGGLE_Y = 190;
    private static final int TOGGLE_WIDTH = 88;
    private static final int TOGGLE_HEIGHT = 14;

    private static final int LINK_Y = 66;
    private static final int REGEN_Y = 106;
    private static final int REGEN_HEIGHT = 14;

    private final RemoteVaultMenu remote;
    private int hoveredCard = -1;
    private EditBox renameBox;
    private int renameRow = -1;
    private Button regenerate;
    /** The first click on Regenerate only arms it, so a slip doesn't lock out everyone holding a card. */
    private boolean confirming;

    public RemoteVaultScreen(StorageVaultMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.remote = (RemoteVaultMenu) menu;
        this.imageWidth = 300;
    }

    @Override
    protected void init() {
        super.init();
        confirming = false;
        if (remote.mode() == RemoteVaultMenu.Mode.BLOCK) {
            regenerate = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.link.regenerate"), btn -> {
                        if (confirming && minecraft != null && minecraft.gameMode != null) {
                            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteVaultMenu.REGENERATE_BUTTON);
                            confirming = false;
                        } else {
                            confirming = true;
                        }
                    })
                    .bounds(leftPos + RemoteVaultMenu.KEY_X, topPos + REGEN_Y, TOGGLE_WIDTH, REGEN_HEIGHT)
                    .tooltip(Tooltip.create(Component.translatable("gui.logicraft.link.regenerate_tooltip")))
                    .build());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (regenerate != null) {
            regenerate.active = remote.canManage();
            regenerate.setMessage(Component.translatable(confirming ? "gui.logicraft.link.confirm" : "gui.logicraft.link.regenerate"));
        }
        hoveredCard = cardAt(mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
        if (remote.mode() == RemoteVaultMenu.Mode.CHEST && !remote.online() && noCards()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            TabletTheme.renderIdle(graphics, font, leftPos + 6, topPos + 6, RemoteVaultMenu.KEY_X - 14, imageHeight - 12, net.minecraft.Util.getMillis());
            graphics.pose().popPose();
        }
        if (renameBox != null) {
            graphics.pose().translate(0, 0, 400);
            renameBox.render(graphics, mouseX, mouseY, partialTick);
            graphics.pose().translate(0, 0, -400);
        }
    }

    private boolean noCards() {
        for (int i = 0; i < remote.cardCount(); i++) {
            if (!remote.card(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The card row under the mouse that could be picked (chest mode, linked, not the active one), or -1. */
    private int cardAt(double mouseX, double mouseY) {
        if (remote.mode() != RemoteVaultMenu.Mode.CHEST || mouseX < leftPos + RemoteVaultMenu.KEY_X + 20 || mouseX >= leftPos + imageWidth - 2) {
            return -1;
        }
        int row = (int) Math.floor((mouseY - topPos - RemoteVaultMenu.KEY_Y + 4) / RemoteVaultMenu.KEY_PITCH);
        if (row < 0 || row >= remote.cardCount()) {
            return -1;
        }
        return RemoteLink.get(remote.card(row)) != null && row != remote.activeCard() ? row : -1;
    }

    private boolean overToggle(double mouseX, double mouseY) {
        return remote.mode() == RemoteVaultMenu.Mode.CHEST
                && mouseX >= leftPos + TOGGLE_X && mouseX < leftPos + TOGGLE_X + TOGGLE_WIDTH
                && mouseY >= topPos + TOGGLE_Y && mouseY < topPos + TOGGLE_Y + TOGGLE_HEIGHT;
    }

    /** The card row under the mouse, whatever its state, or -1; right-click on it renames the card. */
    private int renameRowAt(double mouseX, double mouseY) {
        if (remote.mode() != RemoteVaultMenu.Mode.CHEST || mouseX < leftPos + RemoteVaultMenu.KEY_X + 20 || mouseX >= leftPos + imageWidth - 2) {
            return -1;
        }
        int row = (int) Math.floor((mouseY - topPos - RemoteVaultMenu.KEY_Y + 4) / RemoteVaultMenu.KEY_PITCH);
        return row >= 0 && row < remote.cardCount() && !remote.card(row).isEmpty() ? row : -1;
    }

    private void startRename(int row) {
        ItemStack card = remote.card(row);
        renameRow = row;
        renameBox = new EditBox(font, leftPos + RemoteVaultMenu.KEY_X + 20, topPos + RemoteVaultMenu.KEY_Y + row * RemoteVaultMenu.KEY_PITCH,
                imageWidth - RemoteVaultMenu.KEY_X - 24, 12, Component.translatable("gui.logicraft.link.rename"));
        renameBox.setMaxLength(RenameCardPacket.MAX_LENGTH);
        renameBox.setValue(card.has(DataComponents.CUSTOM_NAME) ? card.getHoverName().getString() : "");
        renameBox.setFocused(true);
        setFocused(renameBox);
    }

    private void finishRename(boolean save) {
        if (save && renameBox != null) {
            PacketDistributor.sendToServer(new RenameCardPacket(renameRow, renameBox.getValue()));
        }
        renameBox = null;
        renameRow = -1;
        setFocused(null);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (renameBox != null) {
            if (keyCode == 257 || keyCode == 335) {
                finishRename(true);
            } else if (keyCode == 256) {
                finishRename(false);
            } else {
                renameBox.keyPressed(keyCode, scanCode, modifiers);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (renameBox != null) {
            return renameBox.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (renameBox != null) {
            boolean inside = renameBox.isMouseOver(mouseX, mouseY);
            if (inside) {
                return renameBox.mouseClicked(mouseX, mouseY, button);
            }
            finishRename(true);
            return true;
        }
        int renameTarget = renameRowAt(mouseX, mouseY);
        if (button == 1 && renameTarget >= 0 && !(remote.mode() == RemoteVaultMenu.Mode.BLOCK)) {
            startRename(renameTarget);
            return true;
        }
        if (button == 0 && overToggle(mouseX, mouseY) && !remote.signalKey().isEmpty() && minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteVaultMenu.SIGNAL_BUTTON);
            return true;
        }
        int row = cardAt(mouseX, mouseY);
        if (button == 0 && row >= 0 && minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteVaultMenu.SELECT_BUTTON_BASE + row);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x0 = leftPos;
        int y0 = topPos;
        int x1 = leftPos + imageWidth;
        int y1 = topPos + imageHeight;
        graphics.fill(x0, y0, x1, y1, GLASS);
        for (int y = y0 + 2; y < y1; y += 4) {
            graphics.fill(x0, y, x1, y + 1, 0x0A80FFE6);
        }
        brackets(graphics, x0, y0, x1, y1, 10, CYAN);
        graphics.fill(x0 + 20, y0, x1 - 20, y0 + 1, 0x4050EBD2);
        graphics.fill(x0 + DIVIDER_X, y0 + 14, x0 + DIVIDER_X + 1, y0 + 150, 0x3050EBD2);

        for (Slot slot : menu.slots) {
            if (!slot.isActive()) {
                continue;
            }
            int x = x0 + slot.x;
            int y = y0 + slot.y;
            if (slot.container instanceof Inventory) {
                pad(graphics, x, y, slot.hasItem(), 0x38);
            } else if (slot.x >= RemoteVaultMenu.KEY_X && slot.getContainerSlot() == RemoteChestItem.SIGNAL_SLOT) {
                signalFrame(graphics, x, y);
            } else if (slot.x >= RemoteVaultMenu.KEY_X) {
                cardFrame(graphics, x, y, slot.getContainerSlot());
            } else if (slot.x == StorageVaultMenu.CARD_X && slot.y == StorageVaultMenu.CARD_Y) {
                int color = TIER_COLORS[Math.max(0, Math.min(menu.tier(), TIER_COLORS.length - 1))];
                brackets(graphics, x - 2, y - 2, x + 18, y + 18, 4, color);
            } else {
                pad(graphics, x, y, slot.hasItem(), 0x80);
            }
        }

        renderTrack(graphics);
        renderGauge(graphics);
        if (remote.mode() == RemoteVaultMenu.Mode.CHEST) {
            graphics.fill(x0 + RemoteVaultMenu.KEY_X - 4, y0 + SIGNAL_DIVIDER_Y, x1 - 8, y0 + SIGNAL_DIVIDER_Y + 1, 0x4050EBD2);
            renderToggle(graphics, mouseX, mouseY);
        }
    }

    private boolean signalSending() {
        return remote.signalOn() && !remote.signalKey().isEmpty();
    }

    private void signalFrame(GuiGraphics graphics, int x, int y) {
        boolean sending = signalSending();
        if (sending) {
            graphics.fill(x - 3, y - 3, x + 19, y + 19, 0x46FF4646);
        }
        brackets(graphics, x - 2, y - 2, x + 18, y + 18, 5, sending ? SIGNAL : remote.signalKey().isEmpty() ? 0x6050EBD2 : CYAN);
        if (remote.signalKey().isEmpty()) {
            graphics.fill(x + 7, y + 8, x + 9, y + 10, 0x6050EBD2);
        }
    }

    private void renderToggle(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = leftPos + TOGGLE_X;
        int y = topPos + TOGGLE_Y;
        boolean enabled = !remote.signalKey().isEmpty();
        boolean on = signalSending();
        int accent = on ? SIGNAL : enabled ? CYAN : 0x6050EBD2;
        if (overToggle(mouseX, mouseY) && enabled) {
            accent = on ? 0xFFFF8A80 : EMERALD;
        }
        graphics.fill(x, y, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, on ? 0x50FF4646 : 0x40000000);
        graphics.fill(x, y, x + TOGGLE_WIDTH, y + 1, accent);
        graphics.fill(x, y + TOGGLE_HEIGHT - 1, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, accent);
        graphics.fill(x, y, x + 1, y + TOGGLE_HEIGHT, accent);
        graphics.fill(x + TOGGLE_WIDTH - 1, y, x + TOGGLE_WIDTH, y + TOGGLE_HEIGHT, accent);
        int knobX = on ? x + TOGGLE_WIDTH - 12 : x + 3;
        graphics.fill(knobX, y + 3, knobX + 8, y + 11, on ? SIGNAL : enabled ? 0xFF466068 : 0xFF2F4044);
        if (on) {
            graphics.fill(knobX + 2, y + 5, knobX + 4, y + 7, 0xFFFFC0B8);
        }
    }

    private static void brackets(GuiGraphics graphics, int x0, int y0, int x1, int y1, int length, int color) {
        graphics.fill(x0, y0, x0 + length, y0 + 1, color);
        graphics.fill(x0, y0, x0 + 1, y0 + length, color);
        graphics.fill(x1 - length, y0, x1, y0 + 1, color);
        graphics.fill(x1 - 1, y0, x1, y0 + length, color);
        graphics.fill(x0, y1 - 1, x0 + length, y1, color);
        graphics.fill(x0, y1 - length, x0 + 1, y1, color);
        graphics.fill(x1 - length, y1 - 1, x1, y1, color);
        graphics.fill(x1 - 1, y1 - length, x1, y1, color);
    }

    /** A soft glow under an item, or a lone dot where there is none. */
    private static void pad(GuiGraphics graphics, int x, int y, boolean filled, int alpha) {
        if (filled) {
            graphics.fill(x + 2, y + 15, x + 14, y + 16, alpha << 24 | 0x40FFC8);
            graphics.fill(x + 4, y + 16, x + 12, y + 17, (alpha / 2) << 24 | 0x40FFC8);
        } else {
            graphics.fill(x + 7, y + 8, x + 9, y + 10, (alpha / 2) << 24 | 0x80FFE6);
        }
    }

    private void cardFrame(GuiGraphics graphics, int x, int y, int index) {
        boolean chest = remote.mode() == RemoteVaultMenu.Mode.CHEST;
        boolean active = chest && index == remote.activeCard() && RemoteLink.get(remote.card(index)) != null;
        boolean linked = RemoteLink.get(remote.card(index)) != null;
        if (active) {
            graphics.fill(x - 3, y - 3, x + 19, y + 19, 0x403CEB96);
        }
        int color = active ? EMERALD : linked ? CYAN : 0x6050EBD2;
        brackets(graphics, x - 2, y - 2, x + 18, y + 18, 5, color);
        if (!linked && !remote.card(index).isEmpty()) {
            return;
        }
        if (remote.card(index).isEmpty()) {
            graphics.fill(x + 7, y + 8, x + 9, y + 10, 0x6050EBD2);
        }
    }

    private void renderTrack(GuiGraphics graphics) {
        int x = leftPos + TRACK_X + TRACK_WIDTH / 2;
        int y = topPos + TRACK_Y;
        graphics.fill(x, y, x + 1, y + TRACK_HEIGHT, 0x3050EBD2);
        int max = menu.maxScroll();
        if (max > 0) {
            int thumbHeight = Math.max(14, TRACK_HEIGHT * 6 / menu.totalRows());
            int thumbY = (TRACK_HEIGHT - thumbHeight) * menu.scrollRow() / max;
            graphics.fill(x - 1, y + thumbY, x + 2, y + thumbY + thumbHeight, EMERALD);
        }
    }

    private void renderGauge(GuiGraphics graphics) {
        int capacity = menu.capacity();
        int x = leftPos + BAR_X;
        int y = topPos + BAR_Y;
        graphics.fill(x, y + 2, x + BAR_WIDTH, y + 4, 0x4050EBD2);
        if (capacity > 0) {
            float fraction = menu.used() / (float) capacity;
            int color = fraction >= 1F ? 0xFFFF4A4A : fraction > 0.75F ? 0xFFFFB02E : EMERALD;
            graphics.fill(x, y + 1, x + Math.round(BAR_WIDTH * fraction), y + 5, color);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, CYAN, false);
        boolean chest = remote.mode() == RemoteVaultMenu.Mode.CHEST;
        graphics.drawString(font, Component.translatable(chest ? "gui.logicraft.remote_vault.cards" : "gui.logicraft.remote_vault.card"),
                RemoteVaultMenu.KEY_X, 6, CYAN, false);

        if (chest) {
            for (int i = 0; i < remote.cardCount(); i++) {
                renderCardText(graphics, i);
            }
            renderSignalText(graphics);
            Component status = Component.translatable(remote.online() ? "gui.logicraft.remote_vault.stable" : "gui.logicraft.remote_vault.no_signal");
            graphics.drawString(font, status, RemoteVaultMenu.KEY_X, 210, remote.online() ? EMERALD : RED, false);
            if (!remote.online()) {
                graphics.drawWordWrap(font, Component.translatable("gui.logicraft.remote_vault.offline_hint"),
                        RemoteVaultMenu.KEY_X, 221, imageWidth - RemoteVaultMenu.KEY_X - 6, DIM);
            }
        } else {
            graphics.drawWordWrap(font, Component.translatable("gui.logicraft.remote_vault.stamp_hint"),
                    TEXT_X, RemoteVaultMenu.KEY_Y - 2, TEXT_WIDTH, DIM);
            renderLinkText(graphics);
        }

        if (!remote.online()) {
            Component none = Component.translatable("gui.logicraft.remote_vault.no_signal");
            graphics.drawCenteredString(font, none, 8 + 81, 62, RED);
            graphics.drawWordWrap(font, Component.translatable("gui.logicraft.remote_vault.offline_detail"), 20, 78, 150, DIM);
        }
    }

    private void renderLinkText(GuiGraphics graphics) {
        graphics.drawString(font, Component.translatable("gui.logicraft.link.title"), RemoteVaultMenu.KEY_X, LINK_Y, CYAN, false);
        String owner = remote.ownerName().isEmpty() ? Component.translatable("gui.logicraft.link.nobody").getString() : remote.ownerName();
        graphics.drawString(font, font.plainSubstrByWidth(Component.translatable("gui.logicraft.link.owner", owner).getString(), 90),
                RemoteVaultMenu.KEY_X, LINK_Y + 12, 0xFFB4DCD6, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.link.key", LinkAccess.format(remote.keyId())),
                RemoteVaultMenu.KEY_X, LINK_Y + 24, 0xFFB4DCD6, false);
        if (!remote.canManage()) {
            graphics.drawWordWrap(font, Component.translatable("gui.logicraft.link.owner_only"),
                    RemoteVaultMenu.KEY_X, REGEN_Y + 20, 90, RED);
        } else if (confirming) {
            graphics.drawWordWrap(font, Component.translatable("gui.logicraft.link.confirm_hint"),
                    RemoteVaultMenu.KEY_X, REGEN_Y + 20, 90, RED);
        }
    }

    private void renderSignalText(GuiGraphics graphics) {
        boolean sending = signalSending();
        graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.signal"), RemoteVaultMenu.KEY_X, 154, sending ? SIGNAL : CYAN, false);
        ItemStack key = remote.signalKey();
        UUID channel = SignalLink.get(key);
        if (key.isEmpty() || channel == null) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.signal_key_empty"), TEXT_X, RemoteVaultMenu.SIGNAL_Y + 4, 0xFF4F7F7A, false);
        } else {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.signal_key"), TEXT_X, RemoteVaultMenu.SIGNAL_Y, 0xFFFFFFFF, false);
            graphics.drawString(font, font.plainSubstrByWidth(Component.translatable("item.logicraft.signal_key.channel", SignalLink.shortId(channel)).getString(), TEXT_WIDTH),
                    TEXT_X, RemoteVaultMenu.SIGNAL_Y + 10, DIM, false);
        }
        Component label = Component.translatable(sending ? "gui.logicraft.remote_vault.signal_on" : "gui.logicraft.remote_vault.signal_off");
        graphics.drawString(font, label, TOGGLE_X + (sending ? 8 : 15), TOGGLE_Y + 3, sending ? 0xFFFFDCD7 : key.isEmpty() ? 0xFF4F7F7A : DIM, false);
    }

    private void renderCardText(GuiGraphics graphics, int index) {
        ItemStack card = remote.card(index);
        int y = RemoteVaultMenu.KEY_Y + index * RemoteVaultMenu.KEY_PITCH;
        RemoteLink.Link link = RemoteLink.get(card);
        if (card.isEmpty()) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.empty_slot"), TEXT_X, y + 4, 0xFF4F7F7A, false);
            return;
        }
        if (link == null) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.blank_card"), TEXT_X, y + 4, DIM, false);
            return;
        }
        boolean active = index == remote.activeCard();
        String name = card.has(DataComponents.CUSTOM_NAME)
                ? card.getHoverName().getString()
                : link.pos().pos().getX() + " " + link.pos().pos().getY() + " " + link.pos().pos().getZ();
        graphics.drawString(font, font.plainSubstrByWidth(name, TEXT_WIDTH), TEXT_X, y,
                active ? 0xFFFFFFFF : index == hoveredCard ? CYAN : 0xFFB4DCD6, false);
        Component sub = active
                ? Component.translatable("gui.logicraft.remote_vault.active")
                : Component.literal(link.pos().dimension().location().getPath());
        graphics.drawString(font, sub, TEXT_X, y + 10, active ? EMERALD : index == hoveredCard ? CYAN : DIM, false);
    }
}
