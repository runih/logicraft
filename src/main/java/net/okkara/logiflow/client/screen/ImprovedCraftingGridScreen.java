package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.config.LogiFlowClientConfig;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.network.WithdrawRequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One vanilla-styled window. On its own it is just the crafting section (grid, result, buffer,
 * inventory); when a Withdraw pipe is attached ({@link ImprovedCraftingGridMenu#hasWithdrawPipe})
 * the shared {@link NetworkTerminalPanel} — Storage / Crafting / Requests — is merged in on its
 * left, split off by a divider, and the window's height follows the game window the way the
 * Withdraw pipe's does. The network column is entirely hand-drawn rather than backed by menu
 * slots, so only the player inventory has to move when the window grows
 * ({@link ImprovedCraftingGridMenu#layoutPlayerInventory}).
 */
public class ImprovedCraftingGridScreen extends AbstractContainerScreen<ImprovedCraftingGridMenu> {

    private static final int CELL = 18;
    /** Laid over a pattern item so it reads as a ghost rather than a real stack. */
    private static final int GHOST_ITEM_TINT = 0x70C6C6C6;
    private static final int WINDOW_MARGIN = 2;
    /** Window height with the network column and no grid rows at all. */
    private static final int NETWORK_BASE_HEIGHT = 113;
    /** The fewest rows that still make the network column as tall as the crafting section. */
    private static final int MIN_NETWORK_ROWS = 7;
    private static final int CRAFT_ROW_Y = ImprovedCraftingGridMenu.INSERT_Y;
    private static final int MAX_CRAFT_COUNT = 999;

    private static final int DIVIDER_DARK = 0xFF8B8B8B;
    private static final int DIVIDER_LIGHT = 0xFFFFFFFF;
    private static final int ARROW_COLOR = 0xFF8B8B8B;
    private static final int GHOST_COLOR = 0xFF5A5A5A;
    private static final int SHORTAGE_TINT = 0x80FF4040;

    @Nullable
    private NetworkTerminalPanel network;
    private EditBox craftCountBox;
    private int craftCount = 1;
    private Set<Integer> shortageSlotIndices = Set.of();

    public ImprovedCraftingGridScreen(ImprovedCraftingGridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = (menu.hasWithdrawPipe() ? ImprovedCraftingGridMenu.NETWORK_WIDTH : 0) + 176;
        this.imageHeight = ImprovedCraftingGridMenu.CRAFTING_HEIGHT;
    }

    private int craftOffsetX() {
        return menu.hasWithdrawPipe() ? ImprovedCraftingGridMenu.NETWORK_WIDTH : 0;
    }

    @Override
    protected void init() {
        int dy = 0;
        int rows = 0;
        if (menu.hasWithdrawPipe()) {
            rows = NetworkTerminalPanel.rowsFor(height, WINDOW_MARGIN, NETWORK_BASE_HEIGHT, MIN_NETWORK_ROWS);
            imageHeight = NETWORK_BASE_HEIGHT + rows * CELL;
            dy = imageHeight - ImprovedCraftingGridMenu.CRAFTING_HEIGHT;
        }
        super.init();
        titleLabelX = craftOffsetX() + 8;
        titleLabelY = 6;
        inventoryLabelX = titleLabelX;
        inventoryLabelY = 140 + dy;
        menu.layoutPlayerInventory(ImprovedCraftingGridMenu.INVENTORY_Y + dy);

        addCraftDestinationButton();

        if (!menu.hasWithdrawPipe()) {
            return;
        }
        if (network == null) {
            network = new NetworkTerminalPanel(font, menu, true, stack -> getTooltipFromItem(minecraft, stack), this::setFocused, this::rebuildWidgets);
        }
        network.init(leftPos, topPos, rows, widget -> addRenderableWidget(widget));

        int x = leftPos + craftOffsetX();
        addRenderableWidget(Button.builder(Component.literal("-"), btn -> setCraftCount(craftCount - 1))
                .bounds(x + 7, topPos + CRAFT_ROW_Y, 16, 16).build());
        craftCountBox = addRenderableWidget(new EditBox(font, x + 25, topPos + CRAFT_ROW_Y, 24, 16,
                Component.translatable("gui.logiflow.improved_crafting_grid.craft_count")));
        craftCountBox.setMaxLength(3);
        craftCountBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        craftCountBox.setValue(Integer.toString(craftCount));
        craftCountBox.setResponder(text -> craftCount = text.isEmpty() ? 0 : Integer.parseInt(text));
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> setCraftCount(craftCount + 1))
                .bounds(x + 51, topPos + CRAFT_ROW_Y, 16, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.improved_crafting_grid.craft_batch"), btn -> doCraftBatch())
                .bounds(x + 69, topPos + CRAFT_ROW_Y, 56, 16).build());
    }

    /** Small toggle under the result cell: where shift-clicking the result sends the crafted items. */
    private void addCraftDestinationButton() {
        boolean toBuffer = LogiFlowClientConfig.shiftCraftToBuffer();
        menu.setCraftToBuffer(toBuffer);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                toBuffer ? ImprovedCraftingGridMenu.BUTTON_CRAFT_TO_BUFFER : ImprovedCraftingGridMenu.BUTTON_CRAFT_TO_INVENTORY);

        Button button = Button.builder(Component.translatable(toBuffer
                        ? "gui.logiflow.improved_crafting_grid.craft_to_buffer_short"
                        : "gui.logiflow.improved_crafting_grid.craft_to_inventory_short"), btn -> {
                    boolean next = !menu.craftToBuffer();
                    LogiFlowClientConfig.setShiftCraftToBuffer(next);
                    rebuildWidgets();
                })
                .bounds(leftPos + craftOffsetX() + ImprovedCraftingGridMenu.GRID_X + 90, topPos + ImprovedCraftingGridMenu.GRID_Y + 43, 26, 12)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.improved_crafting_grid.craft_destination_tooltip")
                        .append("\n")
                        .append(Component.translatable(toBuffer
                                ? "gui.logiflow.improved_crafting_grid.craft_to_buffer"
                                : "gui.logiflow.improved_crafting_grid.craft_to_inventory").withStyle(ChatFormatting.YELLOW))
                        .append("\n")
                        .append(Component.translatable("gui.logiflow.improved_crafting_grid.click_to_switch").withStyle(ChatFormatting.GRAY))))
                .build();
        addRenderableWidget(button);
    }

    private void setCraftCount(int value) {
        craftCount = Math.max(1, Math.min(MAX_CRAFT_COUNT, value));
        craftCountBox.setValue(Integer.toString(craftCount));
    }

    // ---- rendering ----

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (network != null) {
            network.update();
        }
        shortageSlotIndices = computeShortageSlotIndices();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderInsertSlotTooltip(graphics, mouseX, mouseY);
        renderShortageTooltip(graphics, mouseX, mouseY);
    }

    /**
     * Groups the (phantom) grid's slots by item type to work out how many of each distinct item one
     * craft needs — one per slot that uses it, e.g. a pickaxe's 3 cobblestone slots + 2 stick slots
     * means 3 cobblestone and 2 sticks — then compares that against what the buffer holds. A slot
     * whose item falls short is flagged so {@link #renderBg} can paint its cell red: press Request
     * to fetch the missing ingredients from the network.
     */
    private Set<Integer> computeShortageSlotIndices() {
        int gridStart = ImprovedCraftingGridMenu.GRID_SLOT_START;
        int gridEnd = gridStart + ImprovedCraftingGridMenu.GRID_SLOT_COUNT;

        Map<Item, Integer> slotsNeedingItem = new HashMap<>();
        Map<Item, Integer> totalAvailable = new HashMap<>();
        for (int i = gridStart; i < gridEnd; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (stack.isEmpty()) {
                continue;
            }
            slotsNeedingItem.merge(stack.getItem(), 1, Integer::sum);
        }
        for (int i = gridEnd; i < ImprovedCraftingGridMenu.INSERT_SLOT_INDEX; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (!stack.isEmpty()) {
                totalAvailable.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }

        Set<Integer> shortage = new HashSet<>();
        for (int i = gridStart; i < gridEnd; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (stack.isEmpty()) {
                continue;
            }
            if (totalAvailable.getOrDefault(stack.getItem(), 0) < slotsNeedingItem.getOrDefault(stack.getItem(), 0)) {
                shortage.add(i);
            }
        }
        return shortage;
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        super.renderSlot(graphics, slot);
        int index = slot.index;
        if (index >= ImprovedCraftingGridMenu.GRID_SLOT_START
                && index < ImprovedCraftingGridMenu.GRID_SLOT_START + ImprovedCraftingGridMenu.GRID_SLOT_COUNT
                && slot.hasItem()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, GHOST_ITEM_TINT);
            graphics.pose().popPose();
        }
    }

    private void renderShortageTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        for (Integer index : shortageSlotIndices) {
            Slot slot = menu.slots.get(index);
            if (isOverSlot(slot, mouseX, mouseY)) {
                graphics.renderTooltip(font,
                        Component.translatable("gui.logiflow.improved_crafting_grid.shortage", slot.getItem().getHoverName()),
                        mouseX, mouseY);
                return;
            }
        }
    }

    private void renderInsertSlotTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        Slot insertSlot = menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX);
        if (!insertSlot.hasItem() && isOverSlot(insertSlot, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.logiflow.improved_crafting_grid.insert_to_network"), mouseX, mouseY);
        }
    }

    private boolean isOverSlot(Slot slot, int mouseX, int mouseY) {
        int x = leftPos + slot.x;
        int y = topPos + slot.y;
        return mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (network == null || !network.renderTooltip(graphics, mouseX, mouseY)) {
            super.renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        TerminalPanel.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        if (menu.hasWithdrawPipe()) {
            int dividerX = leftPos + craftOffsetX() - 2;
            graphics.fill(dividerX, topPos + 6, dividerX + 1, topPos + imageHeight - 6, DIVIDER_DARK);
            graphics.fill(dividerX + 1, topPos + 6, dividerX + 2, topPos + imageHeight - 6, DIVIDER_LIGHT);
        }

        for (Slot slot : menu.slots) {
            if (slot.index == 0) {
                continue;
            }
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            TerminalPanel.slot(graphics, x - 1, y - 1);
            if (shortageSlotIndices.contains(slot.index)) {
                graphics.fill(x, y, x + 16, y + 16, SHORTAGE_TINT);
            }
        }

        renderCraftArea(graphics);
        if (!menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX).hasItem()) {
            Slot insert = menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX);
            drawInsertGhost(graphics, leftPos + insert.x - 1, topPos + insert.y - 1);
        }

        if (network != null) {
            network.renderBg(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (network != null) {
            network.renderLabels(graphics);
            graphics.drawString(font, Component.translatable("gui.logiflow.improved_crafting_grid.network"), 8, 6, 0xFF404040, false);
        }
    }

    /** The "=>" between the grid and its result, and the result's larger cell. */
    private void renderCraftArea(GuiGraphics graphics) {
        int gridLeft = leftPos + craftOffsetX() + ImprovedCraftingGridMenu.GRID_X;
        int gridTop = topPos + ImprovedCraftingGridMenu.GRID_Y;

        int arrowX = gridLeft + 60;
        int arrowY = gridTop + 26;
        graphics.fill(arrowX, arrowY, arrowX + 14, arrowY + 5, ARROW_COLOR);
        for (int k = 0; k < 6; k++) {
            graphics.fill(arrowX + 14 + k, arrowY - (5 - k), arrowX + 15 + k, arrowY + 5 + (5 - k), ARROW_COLOR);
        }

        int x = gridLeft + 90;
        int y = gridTop + 14;
        graphics.fill(x, y, x + 26, y + 26, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 26, y + 26, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + 25, y + 25, 0xFF8B8B8B);
    }

    /** A faint arrow dropping into a tray, shown in the insert slot while it is empty. */
    private void drawInsertGhost(GuiGraphics graphics, int x, int y) {
        graphics.fill(x + 7, y + 2, x + 10, y + 8, GHOST_COLOR);
        for (int k = 0; k < 4; k++) {
            graphics.fill(x + 4 + k, y + 8 + k, x + 13 - k, y + 9 + k, GHOST_COLOR);
        }
        graphics.fill(x + 3, y + 12, x + 14, y + 13, GHOST_COLOR);
        graphics.fill(x + 3, y + 12, x + 4, y + 15, GHOST_COLOR);
        graphics.fill(x + 13, y + 12, x + 14, y + 15, GHOST_COLOR);
        graphics.fill(x + 3, y + 14, x + 14, y + 15, GHOST_COLOR);
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return (network != null && network.mouseClicked(mouseX, mouseY, button)) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return (network != null && network.mouseDragged(mouseY)) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (network != null) {
            network.mouseReleased();
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return (network != null && network.mouseScrolled(mouseX, mouseY, scrollY)) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (network != null) {
            if (network.keyPressed(keyCode)) {
                return true;
            }
            if ((keyCode == 257 || keyCode == 335) && craftCountBox.isFocused()) {
                doCraftBatch();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /**
     * For every distinct item in the crafting grid's pattern, requests {@code times-it-appears * craftCountBox}
     * of it from the network — enough, together, to craft the grid's current recipe that
     * many times over. Reuses the same {@link WithdrawRequestPacket}/server-side handling as the
     * network browse panel's single-item withdraw; the server re-validates and clamps each one
     * independently, so a shortfall on one ingredient doesn't block the others.
     */
    private void doCraftBatch() {
        BlockPos pipePos = menu.withdrawPipePos();
        if (pipePos == null || craftCount <= 0) {
            return;
        }
        List<ItemStack> wanted = new ArrayList<>();
        for (int i = 0; i < ImprovedCraftingGridMenu.GRID_SLOT_COUNT; i++) {
            ItemStack stack = menu.slots.get(ImprovedCraftingGridMenu.GRID_SLOT_START + i).getItem();
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack existing = wanted.stream().filter(w -> ItemStack.isSameItemSameComponents(w, stack)).findFirst().orElse(null);
            if (existing != null) {
                existing.grow(stack.getCount());
            } else {
                wanted.add(stack.copy());
            }
        }
        for (ItemStack stack : wanted) {
            var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            var customData = stack.get(DataComponents.CUSTOM_DATA);
            PacketDistributor.sendToServer(
                    new WithdrawRequestPacket(pipePos, itemId, customData == null ? null : customData.copyTag(), stack.getCount() * craftCount));
        }
    }
}
