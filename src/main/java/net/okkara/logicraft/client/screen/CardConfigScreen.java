package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.menu.CardConfigMenu;
import net.okkara.logicraft.network.RenameCardPacket;

/** Names a Remote Key Card and gives it a Paired Signal Key with a strength; the card then has a toggle in the Logistics Tablet. */
public class CardConfigScreen extends AbstractContainerScreen<CardConfigMenu> {

    private final String originalName;
    private EditBox box;
    private boolean sent;
    private Button reset;
    private Button levelDown;
    private Button levelUp;
    private boolean confirmingReset;

    public CardConfigScreen(CardConfigMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 180;
        ItemStack card = menu.mainHand() ? playerInventory.player.getMainHandItem() : playerInventory.player.getOffhandItem();
        this.originalName = card.has(DataComponents.CUSTOM_NAME) ? card.getHoverName().getString() : "";
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        inventoryLabelY = 9999;
        box = new EditBox(font, leftPos + 8, topPos + 20, imageWidth - 16, 14, Component.translatable("gui.logicraft.link.rename"));
        box.setMaxLength(RenameCardPacket.MAX_LENGTH);
        box.setValue(originalName);
        addRenderableWidget(box);
        levelDown = addRenderableWidget(Button.builder(Component.literal("-"), b -> press(CardConfigMenu.BUTTON_LEVEL_DOWN))
                .bounds(leftPos + 110, topPos + 45, 16, 18).build());
        levelUp = addRenderableWidget(Button.builder(Component.literal("+"), b -> press(CardConfigMenu.BUTTON_LEVEL_UP))
                .bounds(leftPos + 152, topPos + 45, 16, 18).build());
        reset = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.card_config.reset"), b -> resetLink())
                .bounds(leftPos + 8, topPos + 66, imageWidth - 16, 14).build());
        confirmingReset = false;
    }

    private ItemStack card() {
        return menu.mainHand() ? minecraft.player.getMainHandItem() : minecraft.player.getOffhandItem();
    }

    private void resetLink() {
        if (!confirmingReset) {
            confirmingReset = true;
            return;
        }
        confirmingReset = false;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, CardConfigMenu.BUTTON_RESET_LINK);
    }

    private void press(int id) {
        if (!menu.key().isEmpty()) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private void sendName() {
        if (!sent && box != null && !box.getValue().equals(originalName)) {
            sent = true;
            PacketDistributor.sendToServer(new RenameCardPacket(menu.mainHand() ? RenameCardPacket.MAIN_HAND : RenameCardPacket.OFF_HAND, box.getValue()));
        }
    }

    @Override
    public void removed() {
        sendName();
        super.removed();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (box.isFocused() && keyCode != 256) {
            return box.keyPressed(keyCode, scanCode, modifiers) || box.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xE0101C20);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xFF2A8C86);
        for (Slot slot : menu.slots) {
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF2A8C86);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF0C1418);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        levelDown.visible = levelUp.visible = !menu.key().isEmpty();
        super.render(graphics, mouseX, mouseY, partialTick);
        boolean linked = RemoteLink.get(card()) != null;
        reset.active = linked;
        if (!linked) {
            confirmingReset = false;
        }
        reset.setMessage(Component.translatable(confirmingReset ? "gui.logicraft.card_config.reset_confirm" : "gui.logicraft.card_config.reset"));
        if (confirmingReset) {
            graphics.drawCenteredString(font, Component.translatable("gui.logicraft.card_config.reset_warning"), leftPos + imageWidth / 2, topPos + 83, 0xFFFF5555);
        }
        ItemStack key = menu.key();
        graphics.drawString(font, Component.translatable("gui.logicraft.card_config.signal_key"), leftPos + 30, topPos + 36, TabletTheme.CYAN, false);
        graphics.drawString(font, key.isEmpty() ? font.plainSubstrByWidth(Component.translatable("gui.logicraft.card_config.no_key").getString(), 70) : font.plainSubstrByWidth(key.getHoverName().getString(), 70),
                leftPos + 30, topPos + 51, key.isEmpty() ? TabletTheme.FAINT : TabletTheme.TEXT, false);
        if (!key.isEmpty()) {
            graphics.drawCenteredString(font, Integer.toString(PairedSignalKeyItem.level(key)), leftPos + 139, topPos + 50, TabletTheme.SIGNAL);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
