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
    private static final int DIVIDER_X = 194;
    private static final int TEXT_X = RemoteVaultMenu.KEY_X + 22;
    private static final int TEXT_WIDTH = 72;
    private static final int REGEN_WIDTH = 88;

    private static final int LINK_Y = 66;
    private static final int REGEN_Y = 106;
    private static final int REGEN_HEIGHT = 14;

    private final RemoteVaultMenu remote;
    private TabletDockPanel dock;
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
        dock = chest() ? new TabletDockPanel(remote, menu, font, () -> leftPos, () -> topPos, 0) : null;
        if (remote.mode() == RemoteVaultMenu.Mode.BLOCK) {
            regenerate = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.link.regenerate"), btn -> {
                        if (confirming && minecraft != null && minecraft.gameMode != null) {
                            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RemoteVaultMenu.REGENERATE_BUTTON);
                            confirming = false;
                        } else {
                            confirming = true;
                        }
                    })
                    .bounds(leftPos + RemoteVaultMenu.KEY_X, topPos + REGEN_Y, REGEN_WIDTH, REGEN_HEIGHT)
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
        if (chest() && !remote.online() && activeTarget() != null) {
            TabletUplink.drop(activeTarget());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (remote.mode() == RemoteVaultMenu.Mode.CHEST && !remote.online() && noCards()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            TabletTheme.renderIdle(graphics, font, leftPos + 6, topPos + 6, RemoteVaultMenu.KEY_X - 14, imageHeight - 12, net.minecraft.Util.getMillis());
            graphics.pose().popPose();
        }
        if (dock != null) {
            dock.renderOverlay(graphics, mouseX, mouseY, partialTick);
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

    /** The block the active card points at, when it points at one. */
    private net.minecraft.core.GlobalPos activeTarget() {
        RemoteLink.Link link = RemoteLink.get(remote.card(remote.activeCard()));
        return link == null ? null : link.pos();
    }

    private boolean chest() {
        return remote.mode() == RemoteVaultMenu.Mode.CHEST;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (dock != null && dock.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (dock != null && dock.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (dock != null && dock.mouseClicked(mouseX, mouseY, button)) {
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
        TabletTheme.glass(graphics, x0, y0, x1, y1);
        if (!chest()) {
            graphics.fill(x0 + DIVIDER_X, y0 + 14, x0 + DIVIDER_X + 1, y0 + 150, 0x3050EBD2);
        }

        for (Slot slot : menu.slots) {
            if (!slot.isActive()) {
                continue;
            }
            int x = x0 + slot.x;
            int y = y0 + slot.y;
            if (slot.container instanceof Inventory) {
                pad(graphics, x, y, slot.hasItem(), 0x38);
            } else if (dock != null && TabletDockPanel.isDockSlot(slot)) {
                dock.renderSlotFrame(graphics, slot);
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
        if (dock != null) {
            dock.renderChrome(graphics, mouseX, mouseY);
        }
    }

    private static void brackets(GuiGraphics graphics, int x0, int y0, int x1, int y1, int length, int color) {
        TabletTheme.brackets(graphics, x0, y0, x1, y1, length, color);
    }

    private static void pad(GuiGraphics graphics, int x, int y, boolean filled, int alpha) {
        TabletTheme.pad(graphics, x, y, filled, alpha);
    }

    /** The single card slot of a block, framed in cyan. */
    private void cardFrame(GuiGraphics graphics, int x, int y, int index) {
        brackets(graphics, x - 2, y - 2, x + 18, y + 18, 5, RemoteLink.get(remote.card(index)) != null ? CYAN : 0x6050EBD2);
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
        if (!chest) {
            graphics.drawString(font, Component.translatable("gui.logicraft.remote_vault.card"), RemoteVaultMenu.KEY_X, 6, CYAN, false);
        }

        if (dock != null) {
            dock.renderLabels(graphics);
        } else {
            graphics.drawWordWrap(font, Component.translatable("gui.logicraft.remote_vault.stamp_hint"),
                    TEXT_X, RemoteVaultMenu.KEY_Y - 2, TEXT_WIDTH, DIM);
            renderLinkText(graphics);
        }

        if (!remote.online()) {
            boolean noPower = dock != null && TabletDockPanel.outOfPower();
            Component none = Component.translatable(noPower ? "gui.logicraft.remote_vault.out_of_power" : "gui.logicraft.remote_vault.no_signal");
            graphics.drawCenteredString(font, none, 8 + 81, 62, RED);
            graphics.drawWordWrap(font, Component.translatable(noPower ? "gui.logicraft.remote_vault.out_of_power_detail" : "gui.logicraft.remote_vault.offline_detail"), 20, 78, 150, DIM);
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
}
