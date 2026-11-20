package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.menu.ImprovedCraftingGridMenu;
import net.okkara.logiflow.menu.WithdrawCapableMenu;
import net.okkara.logiflow.network.WithdrawRequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * No background texture, same hand-drawn approach as {@code WithdrawPipeScreen} — the crafting
 * grid, buffer and player inventory are drawn as plain slot cells, and when the menu reports a
 * Withdraw pipe is attached ({@link ImprovedCraftingGridMenu#hasWithdrawPipe}), a left-hand panel
 * reuses that same search/withdraw grid pattern. That panel can grow past its normal bounds in two
 * independent directions — more columns to the left ({@link #expandedWidth}) and more rows
 * downward ({@link #expandedHeight}) — without moving any real {@link Slot}, since the panel's
 * item grid is entirely hand-drawn rather than backed by menu slots.
 */
public class ImprovedCraftingGridScreen extends AbstractContainerScreen<ImprovedCraftingGridMenu> {

    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_GAP = 8;

    private static final int GRID_COLS = 8;
    private static final int GRID_ROWS = 4;
    private static final int EXTRA_COLS = 6;
    private static final int CELL = 18;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 36;
    /** Space reserved below the grid for the selection line plus the quantity/withdraw row. */
    private static final int BOTTOM_CONTROLS_HEIGHT = 42;

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int CELL_BG = 0xFF2A2A2A;
    private static final int CELL_SELECTED = 0xFF4A6A3A;

    private static final int CRAFT_ROW_Y = 74;

    private enum SortMode { NAME, MOD, AMOUNT }

    @Nullable
    private EditBox searchBox;
    @Nullable
    private EditBox quantityBox;
    @Nullable
    private EditBox craftCountBox;
    @Nullable
    private Button sortButton;
    @Nullable
    private Button recipesToggle;
    private List<ItemStack> filtered = List.of();
    private int scrollOffset;
    private int recipeScrollOffset;
    private boolean showingRecipes;
    @Nullable
    private ItemStack selected;
    private Set<Integer> shortageSlotIndices = Set.of();
    private SortMode sortMode = SortMode.NAME;
    private boolean expandedWidth;
    private boolean expandedHeight;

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

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.improved_crafting_grid.expand_width"), btn -> toggleExpandWidth())
                .bounds(leftPos + 8, topPos + 4, 18, 14)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.improved_crafting_grid.expand_width.tooltip")))
                .build());
        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.improved_crafting_grid.expand_height"), btn -> toggleExpandHeight())
                .bounds(leftPos + 28, topPos + 4, 18, 14)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.improved_crafting_grid.expand_height.tooltip")))
                .build());
        sortButton = addRenderableWidget(Button.builder(sortButtonLabel(), btn -> cycleSort())
                .bounds(leftPos + 48, topPos + 4, 104, 14)
                .build());

        searchBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + 20, 106, 14,
                Component.translatable("gui.logiflow.withdraw_pipe.search")));
        searchBox.setMaxLength(50);
        searchBox.setResponder(text -> {
            scrollOffset = 0;
            selected = null;
        });

        recipesToggle = addRenderableWidget(Button.builder(recipesToggleLabel(), btn -> toggleRecipesView())
                .bounds(leftPos + 116, topPos + 19, 36, 16)
                .build());

        int gridBottomY = gridBottomY();

        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustQuantity(-1))
                .bounds(leftPos + 8, topPos + gridBottomY + 16, 14, 16)
                .build());

        quantityBox = addRenderableWidget(new EditBox(font, leftPos + 24, topPos + gridBottomY + 16, 34, 16,
                Component.translatable("gui.logiflow.withdraw_pipe.quantity")));
        quantityBox.setMaxLength(6);
        quantityBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        quantityBox.setValue("1");

        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustQuantity(1))
                .bounds(leftPos + 60, topPos + gridBottomY + 16, 14, 16)
                .build());

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.withdraw_pipe.withdraw"), btn -> doWithdraw())
                .bounds(leftPos + 78, topPos + gridBottomY + 14, 74, 18)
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

    private int effectiveCols() {
        return GRID_COLS + (expandedWidth ? EXTRA_COLS : 0);
    }

    private int effectiveRows() {
        if (!expandedHeight) {
            return GRID_ROWS;
        }
        int available = this.height - (topPos + GRID_Y) - BOTTOM_CONTROLS_HEIGHT;
        return Math.max(GRID_ROWS, available / CELL);
    }

    /** Where the grid's leftmost column sits, relative to {@code leftPos} — shifts left of {@link #GRID_X} when widened. */
    private int gridOriginX() {
        return GRID_X - (expandedWidth ? EXTRA_COLS * CELL : 0);
    }

    private int gridBottomY() {
        return GRID_Y + effectiveRows() * CELL;
    }

    private void toggleExpandWidth() {
        expandedWidth = !expandedWidth;
        rebuildLayout();
    }

    private void toggleExpandHeight() {
        expandedHeight = !expandedHeight;
        rebuildLayout();
    }

    /** Re-runs layout after an expand toggle, preserving whatever the player had already typed. */
    private void rebuildLayout() {
        String searchText = searchBox == null ? "" : searchBox.getValue();
        String quantityText = quantityBox == null ? "1" : quantityBox.getValue();
        String craftCountText = craftCountBox == null ? "1" : craftCountBox.getValue();
        scrollOffset = 0;
        clearWidgets();
        init();
        if (searchBox != null) {
            searchBox.setValue(searchText);
        }
        if (quantityBox != null) {
            quantityBox.setValue(quantityText);
        }
        if (craftCountBox != null) {
            craftCountBox.setValue(craftCountText);
        }
    }

    private void cycleSort() {
        sortMode = switch (sortMode) {
            case NAME -> SortMode.MOD;
            case MOD -> SortMode.AMOUNT;
            case AMOUNT -> SortMode.NAME;
        };
        if (sortButton != null) {
            sortButton.setMessage(sortButtonLabel());
        }
        scrollOffset = 0;
    }

    private Component sortButtonLabel() {
        return switch (sortMode) {
            case NAME -> Component.translatable("gui.logiflow.improved_crafting_grid.sort_name");
            case MOD -> Component.translatable("gui.logiflow.improved_crafting_grid.sort_mod");
            case AMOUNT -> Component.translatable("gui.logiflow.improved_crafting_grid.sort_amount");
        };
    }

    private static String modNameOf(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "" : id.getNamespace();
    }

    private Component recipesToggleLabel() {
        return showingRecipes
                ? Component.translatable("gui.logiflow.withdraw_pipe.view_items")
                : Component.translatable("gui.logiflow.withdraw_pipe.view_recipes");
    }

    private void toggleRecipesView() {
        showingRecipes = !showingRecipes;
        if (recipesToggle != null) {
            recipesToggle.setMessage(recipesToggleLabel());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (menu.hasWithdrawPipe()) {
            refreshFiltered();
        }
        shortageSlotIndices = computeShortageSlotIndices();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (menu.hasWithdrawPipe()) {
            if (showingRecipes) {
                renderRecipes(graphics, mouseX, mouseY);
            } else {
                renderGrid(graphics, mouseX, mouseY);
            }
            renderInsertSlotTooltip(graphics, mouseX, mouseY);
        }
        renderShortageTooltip(graphics, mouseX, mouseY);
    }

    private void renderRecipes(GuiGraphics graphics, int mouseX, int mouseY) {
        int gx = leftPos + gridOriginX();
        int gy = topPos + GRID_Y;
        int width = effectiveCols() * CELL;
        int height = effectiveRows() * CELL;
        List<NetworkRecipe> recipes = menu.networkRecipes();
        int maxScroll = NetworkRecipesPanelRenderer.maxScroll(recipes, height);
        if (recipeScrollOffset > maxScroll) {
            recipeScrollOffset = maxScroll;
        }
        Component empty = NetworkRecipesPanelRenderer.noRecipesLabel(recipes);
        if (empty != null) {
            graphics.drawString(font, empty, gx, gy, 0xA0A0A0, false);
            renderSelectionInfo(graphics);
            return;
        }
        NetworkRecipesPanelRenderer.render(graphics, font, gx, gy, width, height, recipes, recipeScrollOffset, mouseX, mouseY);
        renderSelectionInfo(graphics);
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
            renderPanelExtension(graphics);
        }

        for (Slot slot : menu.slots) {
            drawSlotCell(graphics, leftPos + slot.x, topPos + slot.y, shortageSlotIndices.contains(slot.index));
        }

        renderCraftAreaDecorations(graphics);
    }

    /**
     * Paints only the parts of the network panel that stick out past its normal bounds when
     * widened/heightened — drawn after (so, on top of) the normal box, it simply overwrites that
     * box's border where the two overlap, so the panel reads as one continuous area either way.
     */
    private void renderPanelExtension(GuiGraphics graphics) {
        int normalLeft = leftPos;
        int normalBottom = topPos + imageHeight;
        int extLeft = leftPos + gridOriginX() - 4;
        int extBottom = topPos + gridBottomY() + BOTTOM_CONTROLS_HEIGHT;

        if (expandedWidth) {
            graphics.fill(extLeft, topPos, normalLeft, normalBottom, PANEL_BG);
            graphics.fill(extLeft, topPos, extLeft + 1, normalBottom, PANEL_BORDER);
            graphics.fill(extLeft, topPos, normalLeft, topPos + 1, PANEL_BORDER);
            graphics.fill(extLeft, normalBottom - 1, normalLeft, normalBottom, PANEL_BORDER);
        }
        if (expandedHeight) {
            int left = expandedWidth ? extLeft : normalLeft;
            int right = leftPos + PANEL_WIDTH;
            graphics.fill(left, normalBottom, right, extBottom, PANEL_BG);
            graphics.fill(left, extBottom - 1, right, extBottom, PANEL_BORDER);
            graphics.fill(left, normalBottom, left + 1, extBottom, PANEL_BORDER);
            graphics.fill(right - 1, normalBottom, right, extBottom, PANEL_BORDER);
        }
    }

    /** The static "=>" between the grid and its result, and the arrow feeding the insert slot into the buffer below it. */
    private void renderCraftAreaDecorations(GuiGraphics graphics) {
        int craftOffsetX = menu.hasWithdrawPipe() ? PANEL_WIDTH + PANEL_GAP : 0;
        int gridLeft = craftOffsetX + 30;
        int gridTop = 17;
        int bufferLeft = craftOffsetX + 8;

        int arrowCenterX = leftPos + gridLeft + 73;
        int arrowCenterY = topPos + gridTop + 22;
        graphics.drawCenteredString(font, "=>", arrowCenterX, arrowCenterY, 0xFFFFFFFF);

        int insertBottom = topPos + gridTop + 36 + 16;
        int bufferTop = topPos + 96;
        int gap = bufferTop - insertBottom;
        int arrowTop = insertBottom + Math.max(0, (gap - 10) / 2);
        drawDownArrow(graphics, leftPos + bufferLeft + 8, arrowTop, 0xFFC0C0C0);
    }

    private void drawDownArrow(GuiGraphics graphics, int centerX, int topY, int color) {
        for (int row = 0; row < 5; row++) {
            int halfWidth = 4 - row;
            int y = topY + row * 2;
            graphics.fill(centerX - halfWidth, y, centerX + halfWidth + 1, y + 2, color);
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
        Comparator<ItemStack> byName = Comparator.comparing(s -> s.getHoverName().getString(), String::compareToIgnoreCase);
        switch (sortMode) {
            case MOD -> next.sort(Comparator.comparing(ImprovedCraftingGridScreen::modNameOf).thenComparing(byName));
            case AMOUNT -> next.sort(Comparator.comparingInt(ItemStack::getCount).reversed().thenComparing(byName));
            default -> next.sort(byName);
        }
        filtered = next;

        int maxScroll = Math.max(0, ceilDiv(filtered.size(), effectiveCols()) - effectiveRows());
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }
    }

    private void renderGrid(GuiGraphics graphics, int mouseX, int mouseY) {
        ItemStack hovered = null;
        int cols = effectiveCols();
        int rows = effectiveRows();
        int gx = leftPos + gridOriginX();
        int gy = topPos + GRID_Y;

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int index = (scrollOffset + row) * cols + col;
                int x = gx + col * CELL;
                int y = gy + row * CELL;
                boolean isSelected = index < filtered.size() && selected != null
                        && ItemStack.isSameItemSameComponents(filtered.get(index), selected);
                graphics.fill(x, y, x + CELL, y + CELL, isSelected ? CELL_SELECTED : CELL_BG);

                if (index >= filtered.size()) {
                    continue;
                }
                ItemStack stack = filtered.get(index);
                graphics.renderItem(stack, x + 1, y + 1);
                graphics.renderItemDecorations(font, stack, x + 1, y + 1, WithdrawCapableMenu.countLabel(stack.getCount()));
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
        int y = topPos + gridBottomY() + 4;
        if (selected == null) {
            graphics.drawString(font, Component.translatable("gui.logiflow.withdraw_pipe.none_selected"),
                    leftPos + 8, y, 0xA0A0A0, false);
            return;
        }
        int available = 0;
        for (ItemStack stack : menu.networkInventory()) {
            if (ItemStack.isSameItemSameComponents(stack, selected)) {
                available = stack.getCount();
                break;
            }
        }
        graphics.drawString(font,
                Component.translatable("gui.logiflow.withdraw_pipe.available", selected.getHoverName(), WithdrawCapableMenu.countLabel(available)),
                leftPos + 8, y, 0xE0E0E0, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (menu.hasWithdrawPipe()) {
            int cols = effectiveCols();
            int rows = effectiveRows();
            int gx = leftPos + gridOriginX();
            int gy = topPos + GRID_Y;
            int gridWidth = cols * CELL;
            int gridHeight = rows * CELL;
            if (showingRecipes) {
                List<NetworkRecipe> recipes = menu.networkRecipes();
                int row = NetworkRecipesPanelRenderer.rowAt(gx, gy, gridWidth, gridHeight, (int) mouseX, (int) mouseY, recipeScrollOffset, recipes);
                if (row >= 0) {
                    selectForRequest(recipes.get(row).result());
                    return true;
                }
                if (mouseX >= gx && mouseX < gx + gridWidth && mouseY >= gy && mouseY < gy + gridHeight) {
                    return true;
                }
            } else if (mouseX >= gx && mouseX < gx + gridWidth && mouseY >= gy && mouseY < gy + gridHeight) {
                int col = (int) ((mouseX - gx) / CELL);
                int row = (int) ((mouseY - gy) / CELL);
                int index = (scrollOffset + row) * cols + col;
                if (index >= 0 && index < filtered.size()) {
                    selectForRequest(filtered.get(index));
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Selects {@code stack}'s item as the target for the quantity box/Withdraw button, always starting at a quantity of 1 — the +/- buttons adjust it from there. */
    private void selectForRequest(ItemStack stack) {
        selected = stack.copy();
        quantityBox.setValue("1");
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!menu.hasWithdrawPipe()) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (showingRecipes) {
            int height = effectiveRows() * CELL;
            int maxScroll = NetworkRecipesPanelRenderer.maxScroll(menu.networkRecipes(), height);
            recipeScrollOffset = Math.max(0, Math.min(maxScroll, recipeScrollOffset - (int) Math.signum(scrollY)));
            return true;
        }
        int maxScroll = Math.max(0, ceilDiv(filtered.size(), effectiveCols()) - effectiveRows());
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(scrollY)));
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

    private void adjustQuantity(int delta) {
        int current;
        try {
            current = Integer.parseInt(quantityBox.getValue());
        } catch (NumberFormatException e) {
            current = 1;
        }
        quantityBox.setValue(String.valueOf(Math.max(1, Math.min(999999, current + delta))));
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
            var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (itemId == null) {
                continue;
            }
            var customData = stack.get(DataComponents.CUSTOM_DATA);
            PacketDistributor.sendToServer(
                    new WithdrawRequestPacket(pipePos, itemId, customData == null ? null : customData.copyTag(), stack.getCount() * multiplier));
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
        var itemId = BuiltInRegistries.ITEM.getKey(selected.getItem());
        if (itemId == null) {
            return;
        }
        var customData = selected.get(DataComponents.CUSTOM_DATA);
        PacketDistributor.sendToServer(
                new WithdrawRequestPacket(menu.withdrawPipePos(), itemId, customData == null ? null : customData.copyTag(), quantity));
    }

    private static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }
}
