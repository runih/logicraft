package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.okkara.logicraft.blockentity.ChunkRodBlockEntity;
import net.okkara.logicraft.item.LinkAccess;
import net.okkara.logicraft.menu.ChunkRodMenu;

/** The Chunk Rod's dimension link: pick master or satellite, put a Remote Key Card in the slot, and keep an eye on the rod's RF. */
public class ChunkRodScreen extends AbstractContainerScreen<ChunkRodMenu> {

    private static final int BUTTON_WIDTH = 52;
    private final Button[] roleButtons = new Button[3];
    private Button newKey;
    private Button modeButton;
    private Button sideButton;
    private boolean confirmingKey;

    public ChunkRodScreen(ChunkRodMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 228;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        inventoryLabelY = 9999;
        for (int role = 0; role < 3; role++) {
            int id = role;
            roleButtons[role] = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.chunk_rod.role." + role), b -> press(id))
                    .bounds(leftPos + 8 + role * (BUTTON_WIDTH + 2), topPos + 20, BUTTON_WIDTH, 16).build());
        }
        newKey = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.chunk_rod.new_key"), b -> newKey())
                .bounds(leftPos + 8, topPos + 70, imageWidth - 16, 14).build());
        int half = (imageWidth - 18) / 2;
        modeButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(ChunkRodMenu.BUTTON_MODE))
                .bounds(leftPos + 8, topPos + 124, half, 16).build());
        sideButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(ChunkRodMenu.BUTTON_SIDE))
                .bounds(leftPos + 10 + half, topPos + 124, half, 16).build());
        confirmingKey = false;
    }

    private void press(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private void newKey() {
        if (!confirmingKey) {
            confirmingKey = true;
            return;
        }
        confirmingKey = false;
        press(ChunkRodMenu.BUTTON_NEW_KEY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xE0101C20);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xFF2A8C86);
        for (Slot slot : menu.slots) {
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF2A8C86);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF0C1418);
        }
        int barX = leftPos + 30;
        int barY = topPos + 51;
        int barWidth = imageWidth - 38;
        graphics.fill(barX - 1, barY - 1, barX + barWidth + 1, barY + 11, 0xFF2A8C86);
        graphics.fill(barX, barY, barX + barWidth, barY + 10, 0xFF0C1418);
        int filled = barWidth * menu.energy() / ChunkRodBlockEntity.ENERGY_CAPACITY;
        graphics.fill(barX, barY, barX + filled, barY + 10, menu.energy() > 0 ? 0xFF50EBD2 : 0xFFAA3333);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean manage = menu.canManage();
        for (int role = 0; role < 3; role++) {
            roleButtons[role].active = manage && !menu.hasCard() && menu.role() != role;
        }
        boolean master = menu.role() == ChunkRodBlockEntity.ROLE_MASTER;
        newKey.visible = master;
        newKey.active = manage;
        if (!master) {
            confirmingKey = false;
        }
        newKey.setMessage(Component.translatable(confirmingKey ? "gui.logicraft.chunk_rod.new_key_confirm" : "gui.logicraft.chunk_rod.new_key"));
        modeButton.setMessage(Component.translatable("gui.logicraft.chunk_rod.mode." + menu.mode()));
        sideButton.setMessage(Component.translatable("gui.logicraft.chunk_rod.side." + menu.panelSide()));
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, Component.translatable("gui.logicraft.chunk_rod.display"), leftPos + 8, topPos + 113, TabletTheme.CYAN, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.chunk_rod.card"), leftPos + 8, topPos + 38, TabletTheme.CYAN, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.chunk_rod.energy", menu.energy(), ChunkRodBlockEntity.ENERGY_CAPACITY),
                leftPos + 34, topPos + 53, 0xFFFFFFFF, true);
        Component state = switch (menu.role()) {
            case ChunkRodBlockEntity.ROLE_MASTER -> Component.translatable("gui.logicraft.chunk_rod.state.master", LinkAccess.format(menu.shortId()));
            case ChunkRodBlockEntity.ROLE_SATELLITE -> Component.translatable(menu.hasCard()
                    ? "gui.logicraft.chunk_rod.state.satellite" : "gui.logicraft.chunk_rod.state.satellite_no_card");
            default -> Component.translatable("gui.logicraft.chunk_rod.state.off");
        };
        if (confirmingKey) {
            graphics.drawWordWrap(font, Component.translatable("gui.logicraft.chunk_rod.new_key_warning"), leftPos + 8, topPos + 88, imageWidth - 16, 0xFFFF5555);
        } else {
            graphics.drawWordWrap(font, state, leftPos + 8, topPos + (master ? 88 : 74), imageWidth - 16, TabletTheme.DIM);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
