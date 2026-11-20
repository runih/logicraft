package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.menu.AutocrafterMenu;
import net.okkara.logiflow.network.ResetAutocrafterPacket;
import net.okkara.logiflow.network.ToggleAutocrafterCollectPacket;
import net.okkara.logiflow.network.ToggleAutocrafterLockPacket;

/**
 * No background texture, same hand-drawn panel as {@code ImprovedCraftingGridScreen} — just the
 * 3x3 grid and the player's inventory, nothing else. Every grid slot that's empty but has a
 * remembered {@code slotTemplate} entry shows a translucent "ghost" of that item (same technique as
 * {@code AbstractFabricatorScreen}'s build-list ghosts), with a tooltip naming it; the moment a real
 * item lands there the ghost is simply not drawn anymore and the slot renders the real stack.
 */
public class AutocrafterScreen extends AbstractContainerScreen<AutocrafterMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int GHOST_OVERLAY = 0x40000000;

    private static final int BUTTON_WIDTH = 76;
    private static final int BUTTON_HEIGHT = 16;
    private static final int BUTTON_GAP = 3;
    /** Three buttons + two gaps (16*3 + 3*2 = 54) exactly spans the grid's own 54px height. */
    private static final int LOCK_BUTTON_Y = AutocrafterMenu.GRID_TOP;
    private static final int RESET_BUTTON_Y = LOCK_BUTTON_Y + BUTTON_HEIGHT + BUTTON_GAP;
    private static final int COLLECT_BUTTON_Y = RESET_BUTTON_Y + BUTTON_HEIGHT + BUTTON_GAP;
    private static final int STATUS_Y = 80;

    private Button lockButton;
    private Button collectButton;

    public AutocrafterScreen(AutocrafterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 190;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 96;

        lockButton = addRenderableWidget(Button.builder(lockButtonLabel(), btn -> toggleLock())
                .bounds(leftPos + 8, topPos + LOCK_BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.autocrafter.reset"), btn -> resetGrid())
                .bounds(leftPos + 8, topPos + RESET_BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
        collectButton = addRenderableWidget(Button.builder(collectButtonLabel(), btn -> toggleCollect())
                .bounds(leftPos + 8, topPos + COLLECT_BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.autocrafter.collect.tooltip")))
                .build());
    }

    private Component lockButtonLabel() {
        return menu.autocrafter().isLocked()
                ? Component.translatable("gui.logiflow.autocrafter.unlock")
                : Component.translatable("gui.logiflow.autocrafter.lock");
    }

    private Component collectButtonLabel() {
        return menu.autocrafter().isCollectOnRightClick()
                ? Component.translatable("gui.logiflow.autocrafter.collect_on")
                : Component.translatable("gui.logiflow.autocrafter.collect_off");
    }

    private void toggleLock() {
        PacketDistributor.sendToServer(new ToggleAutocrafterLockPacket(menu.autocrafter().getBlockPos()));
    }

    private void resetGrid() {
        PacketDistributor.sendToServer(new ResetAutocrafterPacket(menu.autocrafter().getBlockPos()));
    }

    private void toggleCollect() {
        PacketDistributor.sendToServer(new ToggleAutocrafterCollectPacket(menu.autocrafter().getBlockPos()));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF8B8B8B);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF373737);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        lockButton.setMessage(lockButtonLabel());
        collectButton.setMessage(collectButtonLabel());
        super.render(graphics, mouseX, mouseY, partialTick);
        renderGhosts(graphics, mouseX, mouseY);
        renderStatus(graphics);
    }

    private void renderStatus(GuiGraphics graphics) {
        Component status = menu.autocrafter().isLocked()
                ? Component.translatable("gui.logiflow.autocrafter.status_locked")
                : Component.translatable("gui.logiflow.autocrafter.status_unlocked");
        graphics.drawCenteredString(font, status, leftPos + imageWidth / 2, topPos + STATUS_Y, 0xE0E0E0);
    }

    private void renderGhosts(GuiGraphics graphics, int mouseX, int mouseY) {
        ItemStack hovered = null;
        for (int i = 0; i < AutocrafterMenu.GRID_SLOT_COUNT; i++) {
            Slot slot = menu.slots.get(i);
            if (slot.hasItem()) {
                continue;
            }
            ItemStack template = menu.autocrafter().slotTemplate().get(i);
            if (template.isEmpty()) {
                continue;
            }
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            graphics.renderItem(template, x, y);
            graphics.fill(x, y, x + 16, y + 16, GHOST_OVERLAY);
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                hovered = template;
            }
        }
        if (hovered != null) {
            graphics.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }
}
