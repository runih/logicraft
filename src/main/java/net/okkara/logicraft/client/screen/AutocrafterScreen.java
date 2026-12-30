package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import net.okkara.logicraft.blockentity.crafting.AutocrafterBlockEntity;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.AutocrafterMenu;
import net.okkara.logicraft.network.ChooseAutocrafterIngredientPacket;
import net.okkara.logicraft.network.ResetAutocrafterPacket;
import net.okkara.logicraft.network.RotateAutocrafterLayoutPacket;
import net.okkara.logicraft.network.ToggleAutocrafterCollectPacket;
import net.okkara.logicraft.network.ToggleAutocrafterLockPacket;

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
    private static final int ROTATE_BUTTON_SIZE = 16;
    /** Under the two redstone slots, beside the grid. */
    private static final int ROTATE_BUTTON_X = AutocrafterMenu.KEY_SLOT_X;
    private static final int ROTATE_BUTTON_Y = AutocrafterMenu.KEY_SLOT_Y + 20;

    private static final String[] STATE_KEYS = {"crafting", "missing", "output_full", "ready"};
    private static final int[] STATE_COLORS = {0xFF55FF55, 0xFFFF5555, 0xFFFFAA00, 0xFF55AAFF};
    private static final int SIDE_PANEL_WIDTH = 132;
    private static final int SIDE_PANEL_GAP = 3;
    private static final int ROW_TOP = 20;
    private static final int ROW_HEIGHT = 22;
    private static final int STEP_BUTTON = 12;

    private static final int POPUP_COLS = 6;
    private static final int POPUP_MAX_ROWS = 5;
    private static final int POPUP_CELL = 18;
    private static final int POPUP_PADDING = 4;

    /** The pattern slot whose alternatives are open in the picker, or -1. */
    private int popupSlot = -1;
    private List<ItemStack> popupItems = List.of();
    private int popupScroll;
    private int popupLeft;
    private int popupTop;

    private int altCacheSlot = -1;
    private List<Item> altCacheKey = List.of();
    private List<ItemStack> altCache = List.of();

    private Button lockButton;
    private final Button[] minusButtons = new Button[AutocrafterBlockEntity.STATE_COUNT];
    private final Button[] plusButtons = new Button[AutocrafterBlockEntity.STATE_COUNT];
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
        addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.autocrafter.reset"), btn -> resetGrid())
                .bounds(leftPos + 8, topPos + RESET_BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
        collectButton = addRenderableWidget(Button.builder(collectButtonLabel(), btn -> toggleCollect())
                .bounds(leftPos + 8, topPos + COLLECT_BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("gui.logicraft.autocrafter.output_mode.tooltip")))
                .build());

        addRenderableWidget(Button.builder(Component.literal("\u21BB"), btn -> rotateLayout())
                .bounds(leftPos + ROTATE_BUTTON_X, topPos + ROTATE_BUTTON_Y, ROTATE_BUTTON_SIZE, ROTATE_BUTTON_SIZE)
                .tooltip(Tooltip.create(Component.translatable("gui.logicraft.autocrafter.rotate_layout.tooltip")))
                .build());

        int panelLeft = leftPos + imageWidth + SIDE_PANEL_GAP;
        for (int state = 0; state < AutocrafterBlockEntity.STATE_COUNT; state++) {
            int id = state * AutocrafterMenu.BUTTON_LEVEL_STEP;
            int rowY = topPos + ROW_TOP + state * ROW_HEIGHT;
            minusButtons[state] = addRenderableWidget(Button.builder(Component.literal("-"), btn -> clickLevel(id))
                    .bounds(panelLeft + SIDE_PANEL_WIDTH - 46, rowY + 6, STEP_BUTTON, STEP_BUTTON).build());
            plusButtons[state] = addRenderableWidget(Button.builder(Component.literal("+"), btn -> clickLevel(id + 1))
                    .bounds(panelLeft + SIDE_PANEL_WIDTH - 18, rowY + 6, STEP_BUTTON, STEP_BUTTON).build());
        }
    }

    private void clickLevel(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private Component lockButtonLabel() {
        return menu.autocrafter().isLocked()
                ? Component.translatable("gui.logicraft.autocrafter.unlock")
                : Component.translatable("gui.logicraft.autocrafter.lock");
    }

    private Component collectButtonLabel() {
        return Component.translatable("gui.logicraft.autocrafter.output_mode." + menu.autocrafter().outputMode().id());
    }

    private void toggleLock() {
        PacketDistributor.sendToServer(new ToggleAutocrafterLockPacket(menu.autocrafter().getBlockPos()));
    }

    private void resetGrid() {
        PacketDistributor.sendToServer(new ResetAutocrafterPacket(menu.autocrafter().getBlockPos()));
    }

    private void rotateLayout() {
        PacketDistributor.sendToServer(new RotateAutocrafterLayoutPacket(menu.autocrafter().getBlockPos()));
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
            if (!slot.isActive()) {
                continue;
            }
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF8B8B8B);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF373737);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        lockButton.setMessage(lockButtonLabel());
        collectButton.setMessage(collectButtonLabel());
        boolean upgraded = menu.autocrafter().hasRedstoneUpgrade();
        for (int state = 0; state < AutocrafterBlockEntity.STATE_COUNT; state++) {
            minusButtons[state].visible = upgraded;
            plusButtons[state].visible = upgraded;
            minusButtons[state].active = menu.autocrafter().signalLevel(state) > 0;
            plusButtons[state].active = menu.autocrafter().signalLevel(state) < AutocrafterBlockEntity.MAX_LEVEL;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderGhosts(graphics, mouseX, mouseY);
        renderStatus(graphics);
        if (upgraded) {
            renderRedstonePanel(graphics, mouseX, mouseY);
        }
        renderSlotHints(graphics, mouseX, mouseY);
        renderPopup(graphics, mouseX, mouseY);
    }

    /** The alternatives for an empty pattern slot, cached until the pattern changes since working them out scans recipes. */
    private List<ItemStack> alternatives(int slot) {
        List<Item> key = new ArrayList<>();
        for (ItemStack template : menu.autocrafter().slotTemplate()) {
            key.add(template.getItem());
        }
        if (slot != altCacheSlot || !key.equals(altCacheKey)) {
            altCacheSlot = slot;
            altCacheKey = key;
            altCache = menu.autocrafter().alternativesFor(slot);
        }
        return altCache;
    }

    private boolean choosable(Slot slot) {
        return slot != null && slot.index < AutocrafterMenu.GRID_SLOT_COUNT && !slot.hasItem() && menu.getCarried().isEmpty()
                && !menu.autocrafter().slotTemplate().get(slot.index).isEmpty() && !alternatives(slot.index).isEmpty();
    }

    private int popupRows() {
        return Math.min(POPUP_MAX_ROWS, (popupItems.size() + POPUP_COLS - 1) / POPUP_COLS);
    }

    private int popupWidth() {
        return POPUP_COLS * POPUP_CELL + 2 * POPUP_PADDING;
    }

    private int popupHeight() {
        return popupRows() * POPUP_CELL + 2 * POPUP_PADDING + 10;
    }

    private void openPopup(Slot slot) {
        popupSlot = slot.index;
        popupItems = alternatives(slot.index);
        popupScroll = 0;
        popupLeft = Math.max(2, Math.min(width - popupWidth() - 2, leftPos + slot.x - popupWidth() / 2 + 8));
        popupTop = Math.max(2, Math.min(height - popupHeight() - 2, topPos + slot.y + 20));
    }

    private void closePopup() {
        popupSlot = -1;
        popupItems = List.of();
    }

    private int popupMaxScroll() {
        return Math.max(0, (popupItems.size() + POPUP_COLS - 1) / POPUP_COLS - POPUP_MAX_ROWS);
    }

    /** The picker's item under the mouse, or -1. */
    private int popupIndexAt(double mouseX, double mouseY) {
        int col = (int) Math.floor((mouseX - popupLeft - POPUP_PADDING) / POPUP_CELL);
        int row = (int) Math.floor((mouseY - popupTop - POPUP_PADDING - 10) / POPUP_CELL);
        if (col < 0 || col >= POPUP_COLS || row < 0 || row >= popupRows()) {
            return -1;
        }
        int index = (popupScroll + row) * POPUP_COLS + col;
        return index < popupItems.size() ? index : -1;
    }

    private void renderPopup(GuiGraphics graphics, int mouseX, int mouseY) {
        if (popupSlot < 0) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        int w = popupWidth();
        int h = popupHeight();
        graphics.fill(popupLeft - 1, popupTop - 1, popupLeft + w + 1, popupTop + h + 1, PANEL_BORDER);
        graphics.fill(popupLeft, popupTop, popupLeft + w, popupTop + h, 0xFF101010);
        graphics.drawString(font, Component.translatable("gui.logicraft.autocrafter.choose_ingredient"), popupLeft + POPUP_PADDING, popupTop + 3, 0xFFE0E0E0, false);
        int hovered = popupIndexAt(mouseX, mouseY);
        for (int row = 0; row < popupRows(); row++) {
            for (int col = 0; col < POPUP_COLS; col++) {
                int index = (popupScroll + row) * POPUP_COLS + col;
                if (index >= popupItems.size()) {
                    break;
                }
                int x = popupLeft + POPUP_PADDING + col * POPUP_CELL;
                int y = popupTop + POPUP_PADDING + 10 + row * POPUP_CELL;
                boolean current = index == 0;
                graphics.fill(x, y, x + 17, y + 17, current ? 0xFF55AA55 : index == hovered ? 0xFFC0C0C0 : 0xFF555555);
                graphics.fill(x + 1, y + 1, x + 16, y + 16, 0xFF2B2B2B);
                graphics.renderItem(popupItems.get(index), x + 1, y + 1);
            }
        }
        if (hovered >= 0) {
            graphics.renderTooltip(font, popupItems.get(hovered), mouseX, mouseY);
        }
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (popupSlot >= 0) {
            int index = button == 0 ? popupIndexAt(mouseX, mouseY) : -1;
            if (index >= 0) {
                PacketDistributor.sendToServer(new ChooseAutocrafterIngredientPacket(menu.autocrafter().getBlockPos(), popupSlot, popupItems.get(index)));
            }
            closePopup();
            return true;
        }
        if (button == 0 && choosable(hoveredSlot)) {
            openPopup(hoveredSlot);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (popupSlot >= 0) {
            popupScroll = Math.max(0, Math.min(popupMaxScroll(), popupScroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (popupSlot >= 0 && keyCode == 256) {
            closePopup();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void renderSlotHints(GuiGraphics graphics, int mouseX, int mouseY) {
        if (popupSlot >= 0 || hoveredSlot == null || hoveredSlot.hasItem()) {
            return;
        }
        if (hoveredSlot.index == AutocrafterMenu.UPGRADE_SLOT_INDEX) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.autocrafter.redstone.upgrade_slot"), mouseX, mouseY);
        } else if (hoveredSlot.index == AutocrafterMenu.KEY_SLOT_INDEX && hoveredSlot.isActive()) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.autocrafter.redstone.key_slot"), mouseX, mouseY);
        }
    }

    /** One row per state: a lamp that shows whether it is true right now, its name, and the level it adds. */
    private void renderRedstonePanel(GuiGraphics graphics, int mouseX, int mouseY) {
        AutocrafterBlockEntity crafter = menu.autocrafter();
        int left = leftPos + imageWidth + SIDE_PANEL_GAP;
        int top = topPos;
        int height = ROW_TOP + AutocrafterBlockEntity.STATE_COUNT * ROW_HEIGHT + 26;
        graphics.fill(left, top, left + SIDE_PANEL_WIDTH, top + height, PANEL_BG);
        graphics.fill(left, top, left + SIDE_PANEL_WIDTH, top + 1, PANEL_BORDER);
        graphics.fill(left, top + height - 1, left + SIDE_PANEL_WIDTH, top + height, PANEL_BORDER);
        graphics.fill(left, top, left + 1, top + height, PANEL_BORDER);
        graphics.fill(left + SIDE_PANEL_WIDTH - 1, top, left + SIDE_PANEL_WIDTH, top + height, PANEL_BORDER);
        graphics.drawString(font, Component.translatable("gui.logicraft.autocrafter.redstone.title"), left + 6, top + 6, 0xFFFF5555, false);

        Component tooltip = null;
        for (int state = 0; state < AutocrafterBlockEntity.STATE_COUNT; state++) {
            int rowY = top + ROW_TOP + state * ROW_HEIGHT;
            boolean on = crafter.isStateActive(state);
            int lampX = left + 6;
            graphics.fill(lampX, rowY + 8, lampX + 7, rowY + 15, 0xFF000000);
            graphics.fill(lampX + 1, rowY + 9, lampX + 6, rowY + 14, on ? STATE_COLORS[state] : 0xFF3A2020);
            Component name = Component.translatable("gui.logicraft.autocrafter.redstone.state." + STATE_KEYS[state]);
            graphics.drawString(font, name, left + 17, rowY + 2, on ? 0xFFFFFF : 0xA0A0A0, false);
            String level = Integer.toString(crafter.signalLevel(state));
            graphics.drawString(font, level, left + SIDE_PANEL_WIDTH - 26 - font.width(level) / 2, rowY + 9, 0xFFFF7777, false);
            if (mouseX >= left && mouseX < left + SIDE_PANEL_WIDTH - 48 && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT) {
                tooltip = Component.translatable("gui.logicraft.autocrafter.redstone.state." + STATE_KEYS[state] + ".tooltip");
            }
        }
        int footer = top + ROW_TOP + AutocrafterBlockEntity.STATE_COUNT * ROW_HEIGHT + 2;
        graphics.drawString(font, Component.translatable("gui.logicraft.autocrafter.redstone.output", crafter.redstoneOutput()), left + 6, footer, 0xFFFFFF, false);
        ItemStack key = crafter.keySlot().getStackInSlot(0);
        if (!key.isEmpty() && SignalLink.get(key) != null) {
            graphics.drawString(font, Component.translatable("gui.logicraft.autocrafter.redstone.channel", SignalLink.shortId(SignalLink.get(key))), left + 6, footer + 11, 0xA0A0A0, false);
        }
        if (tooltip != null) {
            graphics.renderTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    private void renderStatus(GuiGraphics graphics) {
        Component status = menu.autocrafter().isLocked()
                ? Component.translatable("gui.logicraft.autocrafter.status_locked")
                : Component.translatable("gui.logicraft.autocrafter.status_unlocked");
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
        if (hovered != null && popupSlot < 0) {
            List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, hovered));
            if (choosable(hoveredSlot)) {
                lines.add(Component.translatable("gui.logicraft.autocrafter.choose_hint").withStyle(ChatFormatting.GRAY));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }
}
