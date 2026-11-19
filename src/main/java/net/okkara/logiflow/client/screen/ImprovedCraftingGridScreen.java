package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.network.LogiFlowNetworking;
import net.okkara.logiflow.network.WithdrawRequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * No background texture, same hand-drawn approach as {@code WithdrawPipeScreen} — the crafting
 * grid, buffer and player inventory are drawn as plain slot cells, and when the menu reports a
 * Withdraw pipe is attached ({@link ImprovedCraftingGridMenu#hasWithdrawPipe}), a left-hand panel
 * reuses that same search/withdraw grid pattern.
 */
public class ImprovedCraftingGridScreen extends AbstractContainerScreen<ImprovedCraftingGridMenu> {

    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_GAP = 8;

    private static final int GRID_COLS = 8;
    private static final int GRID_ROWS = 4;
    private static final int CELL = 18;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 36;

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int CELL_BG = 0xFF2A2A2A;
    private static final int CELL_SELECTED = 0xFF4A6A3A;

    private static final int CRAFT_ROW_Y = 74;

    @Nullable
    private EditBox searchBox;
    @Nullable
    private EditBox quantityBox;
    @Nullable
    private EditBox craftCountBox;
    private List<ItemStack> filtered = List.of();
    private int scrollOffset;
    @Nullable
    private ItemStack selected;
    private Set<Integer> shortageSlotIndices = Set.of();

    public ImprovedCraftingGridScreen(ImprovedCraftingGridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        boolean hasPipe = menu.hasWithdrawPipe();
        this.imageWidth = (hasPipe ? PANEL_WIDTH + PANEL_GAP : 0) + 176;
        this.imageHeight = 234;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (menu.hasWithdrawPipe() ? PANEL_WIDTH + PANEL_GAP : 0) + 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = this.titleLabelX;
        this.inventoryLabelY = 140;

        if (!menu.hasWithdrawPipe()) {
            return;
        }

        searchBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + 20, 144, 14,
                Component.translatable("gui.logiflow.withdraw_pipe.search")));
        searchBox.setMaxLength(50);
        searchBox.setResponder(text -> {
            scrollOffset = 0;
            selected = null;
        });

        quantityBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + 124, 56, 16,
                Component.translatable("gui.logiflow.withdraw_pipe.quantity")));
        quantityBox.setMaxLength(6);
        quantityBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        quantityBox.setValue("1");

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.withdraw_pipe.withdraw"), btn -> doWithdraw())
                .bounds(leftPos + 70, topPos + 122, 82, 18)
                .build());

        int craftOffsetX = PANEL_WIDTH + PANEL_GAP;
        int gridLeft = craftOffsetX + 30;

        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustCraftCount(-1))
                .bounds(leftPos + gridLeft, topPos + CRAFT_ROW_Y, 16, 16)
                .build());

        craftCountBox = addRenderableWidget(new EditBox(font, leftPos + gridLeft + 18, topPos + CRAFT_ROW_Y, 28, 16,
                Component.translatable("gui.logiflow.improved_crafting_grid.craft_count")));
        craftCountBox.setMaxLength(3);
        craftCountBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        craftCountBox.setValue("1");

        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustCraftCount(1))
                .bounds(leftPos + gridLeft + 48, topPos + CRAFT_ROW_Y, 16, 16)
                .build());

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.improved_crafting_grid.craft_batch"), btn -> doCraftBatch())
                .bounds(leftPos + gridLeft + 68, topPos + CRAFT_ROW_Y, 56, 16)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (menu.hasWithdrawPipe()) {
            refreshFiltered();
        }
        shortageSlotIndices = computeShortageSlotIndices();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (menu.hasWithdrawPipe()) {
            renderGrid(graphics, mouseX, mouseY);
            renderInsertSlotTooltip(graphics, mouseX, mouseY);
        }
        renderShortageTooltip(graphics, mouseX, mouseY);
    }

    /**
     * Groups the grid's own slots by item type to work out how many of each distinct item the
     * current layout actually needs to keep crafting — one per slot that uses it, e.g. a pickaxe's
     * 3 cobblestone slots + 2 stick slots means 3 cobblestone and 2 sticks needed — then compares
     * that against how much of each is on hand across the grid and the buffer combined. A slot
     * whose item falls short is flagged so {@link #renderBg} can paint its cell red: a warning that
     * this ingredient will run out and stall crafting, not that the recipe can't assemble right now.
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
            totalAvailable.merge(stack.getItem(), stack.getCount(), Integer::sum);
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

    private void renderShortageTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        for (Integer index : shortageSlotIndices) {
            Slot slot = menu.slots.get(index);
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                graphics.renderTooltip(font,
                        Component.translatable("gui.logiflow.improved_crafting_grid.shortage", slot.getItem().getHoverName()),
                        mouseX, mouseY);
                return;
            }
        }
    }

    private void renderInsertSlotTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        Slot insertSlot = menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX);
        if (insertSlot.hasItem()) {
            return;
        }
        int x = leftPos + insertSlot.x;
        int y = topPos + insertSlot.y;
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
            graphics.renderTooltip(font, Component.translatable("gui.logiflow.improved_crafting_grid.insert_to_network"), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        if (menu.hasWithdrawPipe()) {
            graphics.fill(leftPos + PANEL_WIDTH, topPos, leftPos + PANEL_WIDTH + 1, topPos + imageHeight, PANEL_BORDER);
        }

        for (Slot slot : menu.slots) {
            drawSlotCell(graphics, leftPos + slot.x, topPos + slot.y, shortageSlotIndices.contains(slot.index));
        }
    }

    private void drawSlotCell(GuiGraphics graphics, int x, int y, boolean shortage) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, shortage ? 0xFFA03030 : 0xFF8B8B8B);
        graphics.fill(x, y, x + 16, y + 16, shortage ? 0xFF5A1F1F : 0xFF373737);
    }

    private void refreshFiltered() {
        String query = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase();
        List<ItemStack> source = menu.networkInventory();
        List<ItemStack> next = new ArrayList<>(source.size());
        for (ItemStack stack : source) {
            if (query.isEmpty() || stack.getHoverName().getString().toLowerCase().contains(query)) {
                next.add(stack);
            }
        }
        next.sort((a, b) -> a.getHoverName().getString().compareToIgnoreCase(b.getHoverName().getString()));
        filtered = next;

        int maxScroll = Math.max(0, ceilDiv(filtered.size(), GRID_COLS) - GRID_ROWS);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }
    }

    private void renderGrid(GuiGraphics graphics, int mouseX, int mouseY) {
        ItemStack hovered = null;
        int gx = leftPos + GRID_X;
        int gy = topPos + GRID_Y;

        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int index = (scrollOffset + row) * GRID_COLS + col;
                int x = gx + col * CELL;
                int y = gy + row * CELL;
                boolean isSelected = index < filtered.size() && selected != null
                        && ItemStack.isSameItemSameTags(filtered.get(index), selected);
                graphics.fill(x, y, x + CELL, y + CELL, isSelected ? CELL_SELECTED : CELL_BG);

                if (index >= filtered.size()) {
                    continue;
                }
                ItemStack stack = filtered.get(index);
                graphics.renderItem(stack, x + 1, y + 1);
                graphics.renderItemDecorations(font, stack, x + 1, y + 1, String.valueOf(stack.getCount()));
                if (mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL) {
                    hovered = stack;
                }
            }
        }

        renderSelectionInfo(graphics);

        if (hovered != null) {
            graphics.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }

    private void renderSelectionInfo(GuiGraphics graphics) {
        int y = topPos + 112;
        if (selected == null) {
            graphics.drawString(font, Component.translatable("gui.logiflow.withdraw_pipe.none_selected"),
                    leftPos + 8, y, 0xA0A0A0, false);
            return;
        }
        int available = 0;
        for (ItemStack stack : menu.networkInventory()) {
            if (ItemStack.isSameItemSameTags(stack, selected)) {
                available = stack.getCount();
                break;
            }
        }
        graphics.drawString(font,
                Component.translatable("gui.logiflow.withdraw_pipe.available", selected.getHoverName(), available),
                leftPos + 8, y, 0xE0E0E0, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (menu.hasWithdrawPipe()) {
            int gx = leftPos + GRID_X;
            int gy = topPos + GRID_Y;
            int gridWidth = GRID_COLS * CELL;
            int gridHeight = GRID_ROWS * CELL;
            if (mouseX >= gx && mouseX < gx + gridWidth && mouseY >= gy && mouseY < gy + gridHeight) {
                int col = (int) ((mouseX - gx) / CELL);
                int row = (int) ((mouseY - gy) / CELL);
                int index = (scrollOffset + row) * GRID_COLS + col;
                if (index >= 0 && index < filtered.size()) {
                    selectForRequest(filtered.get(index));
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * Selects {@code stack}'s item as the target for the quantity box/Withdraw button, prefilling
     * the quantity from however much of it the network currently has on hand — or 64 when picked
     * off a crafting-grid slot for an item the network has none of at all, since the point there is
     * requesting more of something that's run short, not matching what's already available.
     */
    private void selectForRequest(ItemStack stack) {
        selected = stack.copy();
        int available = 0;
        for (ItemStack entry : menu.networkInventory()) {
            if (ItemStack.isSameItemSameTags(entry, selected)) {
                available = entry.getCount();
                break;
            }
        }
        quantityBox.setValue(String.valueOf(available > 0 ? Math.min(available, 64) : 64));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!menu.hasWithdrawPipe()) {
            return super.mouseScrolled(mouseX, mouseY, delta);
        }
        int maxScroll = Math.max(0, ceilDiv(filtered.size(), GRID_COLS) - GRID_ROWS);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(delta)));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (menu.hasWithdrawPipe() && (keyCode == 257 || keyCode == 335)) {
            if (quantityBox.isFocused()) {
                doWithdraw();
                return true;
            }
            if (craftCountBox.isFocused()) {
                doCraftBatch();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void adjustCraftCount(int delta) {
        int current;
        try {
            current = Integer.parseInt(craftCountBox.getValue());
        } catch (NumberFormatException e) {
            current = 1;
        }
        craftCountBox.setValue(String.valueOf(Math.max(1, Math.min(999, current + delta))));
    }

    /**
     * For every filled crafting-grid slot, requests {@code count-in-that-slot * craftCountBox}
     * of that item from the network — enough, together, to craft the grid's current recipe that
     * many times over. Reuses the same {@link WithdrawRequestPacket}/server-side handling as the
     * network browse panel's single-item withdraw; the server re-validates and clamps each one
     * independently, so a shortfall on one ingredient doesn't block the others.
     */
    private void doCraftBatch() {
        BlockPos pipePos = menu.withdrawPipePos();
        if (pipePos == null) {
            return;
        }
        int multiplier;
        try {
            multiplier = Integer.parseInt(craftCountBox.getValue());
        } catch (NumberFormatException e) {
            return;
        }
        if (multiplier <= 0) {
            return;
        }
        for (int i = 0; i < ImprovedCraftingGridMenu.GRID_SLOT_COUNT; i++) {
            ItemStack stack = menu.slots.get(ImprovedCraftingGridMenu.GRID_SLOT_START + i).getItem();
            if (stack.isEmpty()) {
                continue;
            }
            var itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (itemId == null) {
                continue;
            }
            LogiFlowNetworking.CHANNEL.sendToServer(
                    new WithdrawRequestPacket(pipePos, itemId, stack.getTag(), stack.getCount() * multiplier));
        }
    }

    private void doWithdraw() {
        if (selected == null || menu.withdrawPipePos() == null) {
            return;
        }
        int quantity;
        try {
            quantity = Integer.parseInt(quantityBox.getValue());
        } catch (NumberFormatException e) {
            return;
        }
        if (quantity <= 0) {
            return;
        }
        var itemId = ForgeRegistries.ITEMS.getKey(selected.getItem());
        if (itemId == null) {
            return;
        }
        LogiFlowNetworking.CHANNEL.sendToServer(
                new WithdrawRequestPacket(menu.withdrawPipePos(), itemId, selected.getTag(), quantity));
    }

    private static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }
}
