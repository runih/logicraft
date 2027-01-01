package net.okkara.logicraft.client.screen;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.okkara.logicraft.item.LinkAccess;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.memory.RecipeMemory;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.config.LogiCraftClientConfig;
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;
import net.okkara.logicraft.network.ApplyJeiRecipePacket;
import net.okkara.logicraft.network.ChooseGridIngredientPacket;
import net.okkara.logicraft.network.RequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One vanilla-styled window. On its own it is just the crafting section (grid, result, buffer,
 * inventory); when a Request pipe is attached ({@link ImprovedCraftingGridMenu#hasRequestPipe})
 * the shared {@link NetworkTerminalPanel} — Storage / Crafting / Requests — is merged in on its
 * left, split off by a divider, and the window's height follows the game window the way the
 * Request pipe's does. The network column is entirely hand-drawn rather than backed by menu
 * slots, so only the player inventory has to move when the window grows
 * ({@link ImprovedCraftingGridMenu#layoutPlayerInventory}).
 */
public class ImprovedCraftingGridScreen extends AbstractContainerScreen<ImprovedCraftingGridMenu> {

    private static final int CELL = 18;
    /** Laid over a pattern item so it reads as a ghost rather than a real stack. */
    private static final int GHOST_ITEM_TINT = 0x70C6C6C6;
    private static final int WINDOW_MARGIN = NetworkTerminalPanel.HUD_CLEARANCE;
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
    private static final int NETWORK_TINT = 0x80FFA020;
    private static final int AVAILABLE_TINT = 0x8040C040;

    private static final int POPOUT_COLUMNS = 5;
    private static final int POPOUT_PADDING = 8;
    private static final int POPOUT_TITLE_HEIGHT = 14;
    private static final int POPOUT_WIDTH = POPOUT_COLUMNS * CELL + POPOUT_PADDING * 2;
    private static final int POPOUT_GAP = 2;
    private static final int SAVE_HEIGHT = 16;
    private static final int POPOUT_FOOTER = SAVE_HEIGHT + 6;

    @Nullable
    private NetworkTerminalPanel network;
    private Button saveButton;
    private final long openedAt = Util.getMillis();
    private Button regenerateButton;
    private boolean confirmingRegenerate;
    /** The memory chip whose recipes {@link #savedPatterns} was decoded from; re-decoded when it changes. */
    private ItemStack decodedMemory = ItemStack.EMPTY;
    private List<List<ItemStack>> savedPatterns = List.of();
    private List<ItemStack> savedResults = List.of();
    private EditBox craftCountBox;
    private int craftCount = 1;
    /** Grid slots whose item is missing from the buffer and the player's inventory. */
    private Set<Integer> shortageSlotIndices = Set.of();
    /** The subset of {@link #shortageSlotIndices} whose item the network has enough of, so Request can fetch it. */
    private Set<Integer> networkSlotIndices = Set.of();
    /** Grid slots whose item is already covered by the buffer or the player's inventory. */
    private Set<Integer> availableSlotIndices = Set.of();

    public ImprovedCraftingGridScreen(ImprovedCraftingGridMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = menu.isRemote() ? TabletDockPanel.WIDTH + stageShift() : 176 + menu.leftWidth();
        this.imageHeight = menu.isRemote() ? 240 : ImprovedCraftingGridMenu.CRAFTING_HEIGHT;
    }

    private int craftOffsetX() {
        return menu.leftWidth();
    }

    private static final int STAGE_WIDTH = 194;
    private TabletDockPanel dock;
    private boolean linkEstablished;

    private int stageShift() {
        return ImprovedCraftingGridMenu.dockShift(menu.hasRequestPipe());
    }

    private net.minecraft.core.GlobalPos target() {
        RemoteLink.Link link = menu.dock() == null ? null : RemoteLink.get(menu.card(menu.activeCard()));
        return link == null ? null : link.pos();
    }

    private boolean tabletTheme() {
        return menu.isRemote();
    }

    private Button glassButton(Component label, Button.OnPress press, int x, int y, int width, int height) {
        return tabletTheme() ? new TabletButton(font, x, y, width, height, label, press)
                : Button.builder(label, press).bounds(x, y, width, height).build();
    }

    private long uplinkElapsed() {
        return Util.getMillis() - openedAt;
    }

    private boolean uplinkEstablished() {
        if (!tabletTheme() || linkEstablished) {
            return true;
        }
        net.minecraft.core.GlobalPos target = target();
        if (target != null && TabletUplink.isConnected(target) || uplinkElapsed() >= TabletTheme.connectDurationMs()) {
            linkEstablished = true;
            if (target != null) {
                TabletUplink.connect(target);
            }
        }
        return linkEstablished;
    }

    @Override
    protected void init() {
        int dy = 0;
        int rows = 0;
        if (menu.hasRequestPipe()) {
            rows = NetworkTerminalPanel.rowsFor(height, WINDOW_MARGIN, NETWORK_BASE_HEIGHT, MIN_NETWORK_ROWS);
            imageHeight = Math.max(NETWORK_BASE_HEIGHT + rows * CELL, tabletTheme() ? 240 : 0);
            dy = imageHeight - ImprovedCraftingGridMenu.CRAFTING_HEIGHT;
        }
        super.init();
        dock = menu.dock() != null ? new TabletDockPanel(menu, menu, font, () -> leftPos, () -> topPos, stageShift()) : null;
        titleLabelX = craftOffsetX() + 8;
        titleLabelY = 6;
        inventoryLabelX = titleLabelX;
        inventoryLabelY = 140 + dy;
        menu.layoutPlayerInventory(ImprovedCraftingGridMenu.INVENTORY_Y + dy);

        addCraftDestinationButton();
        addClearButton();
        saveButton = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.improved_crafting_grid.memory_save"),
                        btn -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ImprovedCraftingGridMenu.BUTTON_MEMORY_SAVE))
                .bounds(popoutX() + POPOUT_PADDING, popoutY() + popoutHeight() - POPOUT_FOOTER, POPOUT_WIDTH - POPOUT_PADDING * 2, SAVE_HEIGHT).build());
        decodedMemory = ItemStack.EMPTY;
        addRegenerateButton();
        addSettingsButton();

        if (!menu.hasRequestPipe()) {
            return;
        }
        if (network == null) {
            network = new NetworkTerminalPanel(font, menu, true, stack -> getTooltipFromItem(minecraft, stack), this::setFocused, this::rebuildWidgets);
        }
        network.themed(menu.isRemote());
        network.setCraftByHand(this::loadRecipeFor);
        network.init(leftPos, topPos, rows, widget -> addRenderableWidget(widget));

        int x = leftPos + craftOffsetX();
        addRenderableWidget(glassButton(Component.literal("-"), btn -> setCraftCount(craftCount - 1),
                x + 7, topPos + CRAFT_ROW_Y, 16, 16));
        craftCountBox = addRenderableWidget(tabletTheme()
                ? new ThemedEditBox(font, x + 25, topPos + CRAFT_ROW_Y, 24, 16, Component.translatable("gui.logicraft.improved_crafting_grid.craft_count"))
                : new EditBox(font, x + 25, topPos + CRAFT_ROW_Y, 24, 16, Component.translatable("gui.logicraft.improved_crafting_grid.craft_count")));
        craftCountBox.setMaxLength(3);
        craftCountBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        craftCountBox.setValue(Integer.toString(craftCount));
        craftCountBox.setResponder(text -> craftCount = text.isEmpty() ? 0 : Integer.parseInt(text));
        addRenderableWidget(glassButton(Component.literal("+"), btn -> setCraftCount(craftCount + 1),
                x + 51, topPos + CRAFT_ROW_Y, 16, 16));
        addRenderableWidget(glassButton(Component.translatable("gui.logicraft.improved_crafting_grid.craft_batch"), btn -> doCraftBatch(),
                x + 69, topPos + CRAFT_ROW_Y, 56, 16));
    }

    /** Small red cross above the "=>" arrow that empties the grid. */
    private void addClearButton() {
        Button button = new Button(leftPos + craftOffsetX() + ImprovedCraftingGridMenu.GRID_X + 60, topPos + ImprovedCraftingGridMenu.GRID_Y + 2,
                12, 12, Component.translatable("gui.logicraft.improved_crafting_grid.clear"),
                btn -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ImprovedCraftingGridMenu.BUTTON_CLEAR_GRID),
                java.util.function.Supplier::get) {
            @Override
            public void renderString(GuiGraphics graphics, net.minecraft.client.gui.Font font, int color) {
            }

            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                if (tabletTheme()) {
                    TabletTheme.button(graphics, font, getX(), getY(), width, height, Component.empty(), isHoveredOrFocused(), true, false);
                } else {
                    super.renderWidget(graphics, mouseX, mouseY, partialTick);
                }
                int color = isHoveredOrFocused() ? 0xFFFF5555 : 0xFFC03030;
                for (int k = 0; k < 6; k++) {
                    graphics.fill(getX() + 3 + k, getY() + 3 + k, getX() + 4 + k, getY() + 4 + k, color);
                    graphics.fill(getX() + 8 - k, getY() + 3 + k, getX() + 9 - k, getY() + 4 + k, color);
                    graphics.fill(getX() + 4 + k, getY() + 3 + k, getX() + 5 + k, getY() + 4 + k, color);
                    graphics.fill(getX() + 7 - k, getY() + 3 + k, getX() + 8 - k, getY() + 4 + k, color);
                }
            }
        };
        button.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.improved_crafting_grid.clear")
                .append("\n")
                .append(Component.translatable("gui.logicraft.improved_crafting_grid.clear_tooltip").withStyle(ChatFormatting.GRAY))));
        addRenderableWidget(button);
    }

    /** Small toggle under the result cell: where shift-clicking the result sends the crafted items. */
    private void addCraftDestinationButton() {
        boolean toBuffer = LogiCraftClientConfig.shiftCraftToBuffer();
        menu.setCraftToBuffer(toBuffer);
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                toBuffer ? ImprovedCraftingGridMenu.BUTTON_CRAFT_TO_BUFFER : ImprovedCraftingGridMenu.BUTTON_CRAFT_TO_INVENTORY);

        Button button = glassButton(Component.translatable(toBuffer
                        ? "gui.logicraft.improved_crafting_grid.craft_to_buffer_short"
                        : "gui.logicraft.improved_crafting_grid.craft_to_inventory_short"), btn -> {
                    boolean next = !menu.craftToBuffer();
                    LogiCraftClientConfig.setShiftCraftToBuffer(next);
                    rebuildWidgets();
                }, leftPos + craftOffsetX() + ImprovedCraftingGridMenu.GRID_X + 90, topPos + ImprovedCraftingGridMenu.GRID_Y + 43, 26, 12);
        button.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.improved_crafting_grid.craft_destination_tooltip")
                        .append("\n")
                        .append(Component.translatable(toBuffer
                                ? "gui.logicraft.improved_crafting_grid.craft_to_buffer"
                                : "gui.logicraft.improved_crafting_grid.craft_to_inventory").withStyle(ChatFormatting.YELLOW))
                        .append("\n")
                        .append(Component.translatable("gui.logicraft.improved_crafting_grid.click_to_switch").withStyle(ChatFormatting.GRAY))));
        addRenderableWidget(button);
    }

    private static final String[] GEAR_ICON = {
            "....X....",
            ".X.XXX.X.",
            "..XXXXX..",
            ".XXX.XXX.",
            "XXX...XXX",
            ".XXX.XXX.",
            "..XXXXX..",
            ".X.XXX.X.",
            "....X....",
    };
    private static final int SETTINGS_WIDTH = POPOUT_WIDTH;
    private static final int SETTINGS_HEIGHT = 66;
    private Button settingsButton;

    private boolean settingsVisible() {
        return !tabletTheme() && menu.hasRequestPipe() && menu.canManage() && menu.settingsOpen();
    }

    private int settingsX() {
        return leftPos + imageWidth + ImprovedCraftingGridMenu.SIDE_PANEL_GAP;
    }

    private boolean insideSettings(double mouseX, double mouseY) {
        return settingsVisible() && mouseX >= settingsX() && mouseX < settingsX() + SETTINGS_WIDTH
                && mouseY >= topPos && mouseY < topPos + SETTINGS_HEIGHT;
    }

    /** The gear left of the recipe memory slot: opens the panel with the link slot and the key regeneration. */
    private void addSettingsButton() {
        settingsButton = addRenderableWidget(new Button(leftPos + craftOffsetX() + ImprovedCraftingGridMenu.MEMORY_X - 27, topPos + ImprovedCraftingGridMenu.MEMORY_Y - 1, 18, 18,
                Component.translatable("gui.logicraft.link.title"), btn -> menu.setSettingsOpen(!menu.settingsOpen()), narration -> narration.get()) {
            @Override
            public void renderString(GuiGraphics graphics, net.minecraft.client.gui.Font font, int color) {
            }

            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                super.renderWidget(graphics, mouseX, mouseY, partialTick);
                int color = menu.settingsOpen() ? 0xFF2060C0 : 0xFF202020;
                for (int row = 0; row < GEAR_ICON.length; row++) {
                    for (int col = 0; col < GEAR_ICON[row].length(); col++) {
                        if (GEAR_ICON[row].charAt(col) == 'X') {
                            graphics.fill(getX() + 4 + col, getY() + 4 + row, getX() + 5 + col, getY() + 5 + row, color);
                        }
                    }
                }
            }
        });
        settingsButton.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.link.title")));
    }

    /** In the settings panel: swaps the link key. The first click arms it, the second one confirms. */
    private void addRegenerateButton() {
        confirmingRegenerate = false;
        regenerateButton = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.link.regenerate"), btn -> {
                    if (confirmingRegenerate) {
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ImprovedCraftingGridMenu.BUTTON_REGENERATE_KEY);
                        confirmingRegenerate = false;
                    } else {
                        confirmingRegenerate = true;
                    }
                })
                .bounds(settingsX() + 8, topPos + 44, SETTINGS_WIDTH - 16, 16).build());
    }

    /** Stays up while the regenerate button is armed, so the cost of confirming isn't hidden behind a hover tooltip. */
    private void renderRegenerateWarning(GuiGraphics graphics) {
        if (!confirmingRegenerate || !regenerateButton.visible) {
            return;
        }
        List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.translatable("gui.logicraft.link.warning_body"), 150);
        int width = 158;
        int height = 12 + 10 * (lines.size() + 1) + 4;
        int x = Math.max(2, Math.min(regenerateButton.getX() - 70, this.width - width - 2));
        int y = regenerateButton.getY() + regenerateButton.getHeight() + 4;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFFE03030);
        graphics.fill(x, y, x + width, y + height, 0xF0200808);
        graphics.drawString(font, Component.translatable("gui.logicraft.link.warning_title").withStyle(ChatFormatting.BOLD), x + 4, y + 4, 0xFFFF6060, false);
        int ty = y + 16;
        for (net.minecraft.util.FormattedCharSequence line : lines) {
            graphics.drawString(font, line, x + 4, ty, 0xFFFFFFFF, false);
            ty += 10;
        }
        graphics.pose().popPose();
    }

    private void renderSettingsPanel(GuiGraphics graphics) {
        int x = settingsX();
        TerminalPanel.panel(graphics, x, topPos, SETTINGS_WIDTH, SETTINGS_HEIGHT);
        graphics.drawString(font, Component.translatable("gui.logicraft.link.title"), x + 8, topPos + 6, 0xFF404040, false);
        int ty = topPos + ImprovedCraftingGridMenu.STAMP_Y - 2;
        for (net.minecraft.util.FormattedCharSequence line : font.split(Component.translatable("gui.logicraft.improved_crafting_grid.stamp_hint"), SETTINGS_WIDTH - 40)) {
            graphics.drawString(font, line, x + 30, ty, 0xFF606060, false);
            ty += 9;
        }
    }

    private void updateRegenerateButton() {
        settingsButton.visible = !tabletTheme() && menu.hasRequestPipe() && menu.canManage();
        regenerateButton.visible = settingsVisible();
        regenerateButton.active = menu.canManage();
        regenerateButton.setMessage(Component.translatable(confirmingRegenerate ? "gui.logicraft.link.confirm_short" : "gui.logicraft.link.regenerate"));
        regenerateButton.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.link.regenerate")
                .append("\n").append(Component.translatable(confirmingRegenerate ? "gui.logicraft.link.confirm_hint" : "gui.logicraft.link.regenerate_tooltip").withStyle(confirmingRegenerate ? ChatFormatting.RED : ChatFormatting.GRAY))));
    }

    private void renderStampSlotTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!settingsVisible()) {
            return;
        }
        Slot slot = menu.slots.get(ImprovedCraftingGridMenu.STAMP_SLOT_INDEX);
        if (slot.hasItem() || !isOverSlot(slot, mouseX, mouseY)) {
            return;
        }
        String owner = menu.ownerName().isEmpty() ? Component.translatable("gui.logicraft.link.nobody").getString() : menu.ownerName();
        List<Component> lines = new ArrayList<>(List.of(
                Component.translatable("gui.logicraft.link.title"),
                Component.translatable("gui.logicraft.improved_crafting_grid.stamp_hint").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.logicraft.link.owner", owner).withStyle(ChatFormatting.DARK_AQUA),
                Component.translatable("gui.logicraft.link.key", LinkAccess.format(menu.keyId())).withStyle(ChatFormatting.DARK_AQUA)));
        if (!menu.canManage()) {
            lines.add(Component.translatable("gui.logicraft.link.owner_only").withStyle(ChatFormatting.RED));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private void setCraftCount(int value) {
        craftCount = Math.max(1, Math.min(MAX_CRAFT_COUNT, value));
        craftCountBox.setValue(Integer.toString(craftCount));
    }

    // ---- recipe memory ----

    private ItemStack memoryStack() {
        return menu.slots.get(ImprovedCraftingGridMenu.MEMORY_SLOT_INDEX).getItem();
    }

    private boolean hasMemory() {
        return !menu.isRemote() && !memoryStack().isEmpty();
    }

    private int popoutX() {
        return leftPos + imageWidth + POPOUT_GAP;
    }

    private int popoutY() {
        return topPos + (settingsVisible() ? SETTINGS_HEIGHT + ImprovedCraftingGridMenu.SIDE_PANEL_GAP : 0);
    }

    private int popoutRows() {
        return Math.max(1, (RecipeMemory.capacity(memoryStack()) + POPOUT_COLUMNS - 1) / POPOUT_COLUMNS);
    }

    private int popoutHeight() {
        return POPOUT_TITLE_HEIGHT + POPOUT_PADDING + popoutRows() * CELL + POPOUT_FOOTER;
    }

    private boolean insidePopout(double mouseX, double mouseY) {
        return hasMemory() && mouseX >= popoutX() && mouseX < popoutX() + POPOUT_WIDTH
                && mouseY >= popoutY() && mouseY < popoutY() + popoutHeight();
    }

    /** Index of the recipe cell under the mouse, or -1. */
    private int recipeCellAt(double mouseX, double mouseY) {
        if (!hasMemory()) {
            return -1;
        }
        int col = (int) Math.floor((mouseX - popoutX() - POPOUT_PADDING) / CELL);
        int row = (int) Math.floor((mouseY - popoutY() - POPOUT_TITLE_HEIGHT) / CELL);
        if (col < 0 || col >= POPOUT_COLUMNS || row < 0 || row >= popoutRows()) {
            return -1;
        }
        int index = row * POPOUT_COLUMNS + col;
        return index < savedPatterns.size() ? index : -1;
    }

    /** Decodes the memory's recipes and the item each one crafts — only when the chip actually changed. */
    private void refreshSavedRecipes() {
        ItemStack memory = memoryStack();
        if (ItemStack.matches(memory, decodedMemory)) {
            return;
        }
        decodedMemory = memory.copy();
        if (memory.isEmpty() || minecraft.level == null) {
            savedPatterns = List.of();
            savedResults = List.of();
            return;
        }
        savedPatterns = RecipeMemory.read(memory, minecraft.level.registryAccess());
        List<ItemStack> results = new ArrayList<>();
        for (List<ItemStack> pattern : savedPatterns) {
            results.add(resultOf(pattern));
        }
        savedResults = results;
    }

    private ItemStack resultOf(List<ItemStack> pattern) {
        var level = minecraft.level;
        CraftingInput input = CraftingInput.of(3, 3, pattern);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    private void updateSaveButton() {
        saveButton.visible = hasMemory();
        if (!hasMemory()) {
            return;
        }
        saveButton.setY(popoutY() + popoutHeight() - POPOUT_FOOTER);
        saveButton.active = saveBlocker() == null;
    }

    /** Why the current grid can't be saved, or null if it can. */
    @Nullable
    private Component saveBlocker() {
        List<ItemStack> pattern = menu.terminal().effectiveGrid();
        if (pattern.stream().allMatch(ItemStack::isEmpty)) {
            return Component.translatable("gui.logicraft.improved_crafting_grid.memory_save_empty");
        }
        if (savedPatterns.size() >= RecipeMemory.capacity(memoryStack())) {
            return Component.translatable("gui.logicraft.improved_crafting_grid.memory_save_full");
        }
        for (List<ItemStack> saved : savedPatterns) {
            if (RecipeMemory.samePattern(saved, pattern)) {
                return Component.translatable("gui.logicraft.improved_crafting_grid.memory_save_duplicate");
            }
        }
        return null;
    }

    private void renderPopout(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = popoutX();
        int y = popoutY();
        TerminalPanel.panel(graphics, x, y, POPOUT_WIDTH, popoutHeight());
        ItemStack memory = memoryStack();
        graphics.drawString(font, Component.translatable("gui.logicraft.improved_crafting_grid.memory_title",
                savedPatterns.size(), RecipeMemory.capacity(memory)), x + POPOUT_PADDING, y + 6, 0xFF404040, false);

        int hovered = recipeCellAt(mouseX, mouseY);
        int capacity = RecipeMemory.capacity(memory);
        for (int i = 0; i < capacity; i++) {
            int cx = x + POPOUT_PADDING + (i % POPOUT_COLUMNS) * CELL;
            int cy = y + POPOUT_TITLE_HEIGHT + (i / POPOUT_COLUMNS) * CELL;
            TerminalPanel.slot(graphics, cx, cy);
            if (i < savedPatterns.size()) {
                ItemStack result = savedResults.get(i);
                graphics.renderItem(result.isEmpty() ? new ItemStack(Items.BARRIER) : result, cx + 1, cy + 1);
                if (i == hovered) {
                    graphics.fill(cx + 1, cy + 1, cx + 17, cy + 17, 0x80FFFFFF);
                }
            }
        }
    }

    private boolean renderPopoutTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int index = recipeCellAt(mouseX, mouseY);
        if (index >= 0) {
            ItemStack result = savedResults.get(index);
            List<Component> lines = new ArrayList<>();
            lines.add(result.isEmpty() ? Component.literal("?") : result.getHoverName());
            Map<Item, Integer> needs = new java.util.LinkedHashMap<>();
            Map<Item, ItemStack> samples = new HashMap<>();
            for (ItemStack stack : savedPatterns.get(index)) {
                if (!stack.isEmpty()) {
                    needs.merge(stack.getItem(), 1, Integer::sum);
                    samples.putIfAbsent(stack.getItem(), stack);
                }
            }
            needs.forEach((item, count) -> lines.add(Component.translatable("gui.logicraft.improved_crafting_grid.memory_needs",
                    count, samples.get(item).getHoverName()).withStyle(ChatFormatting.GRAY)));
            lines.add(Component.translatable("gui.logicraft.improved_crafting_grid.memory_load").withStyle(ChatFormatting.YELLOW));
            lines.add(Component.translatable("gui.logicraft.improved_crafting_grid.memory_delete").withStyle(ChatFormatting.YELLOW));
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            return true;
        }
        if (hasMemory() && saveButton.isHovered() && saveBlocker() != null) {
            graphics.renderTooltip(font, saveBlocker(), mouseX, mouseY);
            return true;
        }
        return false;
    }

    private void drawMemoryGhost(GuiGraphics graphics, int x, int y) {
        graphics.fill(x + 4, y + 5, x + 13, y + 12, GHOST_COLOR);
        graphics.fill(x + 6, y + 7, x + 11, y + 10, 0xFF8B8B8B);
        for (int k = 0; k < 4; k++) {
            graphics.fill(x + 5 + k * 2, y + 3, x + 6 + k * 2, y + 5, GHOST_COLOR);
            graphics.fill(x + 5 + k * 2, y + 12, x + 6 + k * 2, y + 14, GHOST_COLOR);
        }
    }

    // ---- rendering ----

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (network != null) {
            network.update();
        }
        computeSlotAvailability();
        refreshSavedRecipes();
        updateSaveButton();
        updateRegenerateButton();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderRegenerateWarning(graphics);
        if (!uplinkEstablished()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            TabletTheme.renderConnecting(graphics, font, leftPos + 6, topPos + 6, STAGE_WIDTH + stageShift() - 6, imageHeight - 12,
                    Component.translatable("block.logicraft.improved_crafting_grid").getString().toUpperCase(java.util.Locale.ROOT).replace(' ', '_'),
                    uplinkElapsed());
            graphics.pose().popPose();
        }
        if (dock != null) {
            dock.renderOverlay(graphics, mouseX, mouseY, partialTick);
        }
        if (!uplinkEstablished()) {
            return;
        }
        renderTooltip(graphics, mouseX, mouseY);
        renderInsertSlotTooltip(graphics, mouseX, mouseY);
        renderMemorySlotTooltip(graphics, mouseX, mouseY);
        renderStampSlotTooltip(graphics, mouseX, mouseY);
        renderPopup(graphics, mouseX, mouseY);
    }

    private static final int POPUP_COLS = 6;
    private static final int POPUP_MAX_ROWS = 5;
    private static final int POPUP_CELL = 18;
    private static final int POPUP_PADDING = 4;
    private static final int POPUP_FOOTER = 12;

    /** The pattern cell whose alternatives are open in the picker, or -1. */
    private int popupCell = -1;
    private List<ItemStack> popupItems = List.of();
    private int popupScroll;
    private int popupLeft;
    private int popupTop;
    /** Whether picking an item changes every cell holding the same item; on by default and remembered while the screen is open. */
    private boolean popupAll = true;

    /** A pattern-only cell (no real item in it) whose recipe takes several kinds of item, and nothing is on the cursor. */
    private boolean choosable(@Nullable Slot slot) {
        int start = ImprovedCraftingGridMenu.GRID_SLOT_START;
        return slot != null && slot.index >= start && slot.index < start + ImprovedCraftingGridMenu.GRID_SLOT_COUNT
                && !slot.hasItem() && menu.getCarried().isEmpty() && !menu.terminal().alternativesFor(slot.index - start).isEmpty();
    }

    private int popupRows() {
        return Math.min(POPUP_MAX_ROWS, (popupItems.size() + POPUP_COLS - 1) / POPUP_COLS);
    }

    private int popupWidth() {
        return POPUP_COLS * POPUP_CELL + 2 * POPUP_PADDING;
    }

    private int popupHeight() {
        return popupRows() * POPUP_CELL + 2 * POPUP_PADDING + 10 + POPUP_FOOTER;
    }

    private void openPopup(Slot slot) {
        popupCell = slot.index - ImprovedCraftingGridMenu.GRID_SLOT_START;
        popupItems = menu.terminal().alternativesFor(popupCell);
        popupScroll = 0;
        popupLeft = Math.max(2, Math.min(width - popupWidth() - 2, leftPos + slot.x - popupWidth() / 2 + 8));
        popupTop = Math.max(2, Math.min(height - popupHeight() - 2, topPos + slot.y + 20));
    }

    private void closePopup() {
        popupCell = -1;
        popupItems = List.of();
    }

    private int popupMaxScroll() {
        return Math.max(0, (popupItems.size() + POPUP_COLS - 1) / POPUP_COLS - POPUP_MAX_ROWS);
    }

    private boolean overPopupCheckbox(double mouseX, double mouseY) {
        int top = popupTop + POPUP_PADDING + 10 + popupRows() * POPUP_CELL;
        return mouseX >= popupLeft && mouseX < popupLeft + popupWidth() && mouseY >= top && mouseY < top + POPUP_FOOTER;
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
        if (popupCell < 0) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        int w = popupWidth();
        int h = popupHeight();
        graphics.fill(popupLeft - 1, popupTop - 1, popupLeft + w + 1, popupTop + h + 1, 0xFF3A6A66);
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
                graphics.fill(x, y, x + 17, y + 17, index == 0 ? 0xFF55AA55 : index == hovered ? 0xFFC0C0C0 : 0xFF555555);
                graphics.fill(x + 1, y + 1, x + 16, y + 16, 0xFF2B2B2B);
                graphics.renderItem(popupItems.get(index), x + 1, y + 1);
            }
        }
        int boxX = popupLeft + POPUP_PADDING;
        int boxY = popupTop + POPUP_PADDING + 10 + popupRows() * POPUP_CELL + 2;
        graphics.fill(boxX, boxY, boxX + 9, boxY + 9, overPopupCheckbox(mouseX, mouseY) ? 0xFFC0C0C0 : 0xFF555555);
        graphics.fill(boxX + 1, boxY + 1, boxX + 8, boxY + 8, 0xFF101010);
        if (popupAll) {
            graphics.fill(boxX + 2, boxY + 2, boxX + 7, boxY + 7, 0xFF55AA55);
        }
        graphics.drawString(font, Component.translatable("gui.logicraft.improved_crafting_grid.choose_all"), boxX + 13, boxY + 1, 0xFFE0E0E0, false);
        if (hovered >= 0) {
            graphics.renderTooltip(font, popupItems.get(hovered), mouseX, mouseY);
        }
        graphics.pose().popPose();
    }

    /**
     * Groups the (phantom) grid's slots by item type to work out how many of each distinct item one
     * craft needs — one per slot that uses it, e.g. a pickaxe's 3 cobblestone slots + 2 stick slots
     * means 3 cobblestone and 2 sticks — then compares that against what the buffer holds. A slot
     * whose item is covered by the buffer or the player's inventory is painted green; one that falls
     * short but exists in the network is painted orange (press Request to fetch it); one that exists
     * nowhere is painted red.
     */
    private void computeSlotAvailability() {
        int gridStart = ImprovedCraftingGridMenu.GRID_SLOT_START;
        int gridEnd = gridStart + ImprovedCraftingGridMenu.GRID_SLOT_COUNT;

        Map<Item, Integer> slotsNeedingItem = new HashMap<>();
        Map<Item, Integer> totalAvailable = new HashMap<>();
        for (int i = gridStart; i < gridEnd; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (stack.isEmpty() || menu.terminal().isRealCell(i - gridStart)) {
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

        if (minecraft != null && minecraft.player != null) {
            for (ItemStack stack : minecraft.player.getInventory().items) {
                if (!stack.isEmpty()) {
                    totalAvailable.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
        }
        Map<Item, Integer> inNetwork = new HashMap<>();
        for (ItemStack stack : menu.networkInventory()) {
            if (!stack.isEmpty()) {
                inNetwork.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }

        Set<Integer> shortage = new HashSet<>();
        Set<Integer> network = new HashSet<>();
        Set<Integer> available = new HashSet<>();
        for (int i = gridStart; i < gridEnd; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (stack.isEmpty() || menu.terminal().isRealCell(i - gridStart)) {
                continue;
            }
            int needed = slotsNeedingItem.getOrDefault(stack.getItem(), 0);
            int held = totalAvailable.getOrDefault(stack.getItem(), 0);
            if (held >= needed) {
                available.add(i);
            } else {
                shortage.add(i);
                if (held + inNetwork.getOrDefault(stack.getItem(), 0) >= needed) {
                    network.add(i);
                }
            }
        }
        shortageSlotIndices = shortage;
        networkSlotIndices = network;
        availableSlotIndices = available;
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        super.renderSlot(graphics, slot);
        int index = slot.index;
        if (index >= ImprovedCraftingGridMenu.GRID_SLOT_START
                && index < ImprovedCraftingGridMenu.GRID_SLOT_START + ImprovedCraftingGridMenu.GRID_SLOT_COUNT
                && !slot.getItem().isEmpty()
                && !menu.terminal().isRealCell(index - ImprovedCraftingGridMenu.GRID_SLOT_START)) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, GHOST_ITEM_TINT);
            graphics.pose().popPose();
        }
    }

    /** Draws the shortage note under the item's name, as the cell's only tooltip so it doesn't overprint the vanilla one. */
    private boolean renderShortageTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        for (Integer index : shortageSlotIndices) {
            Slot slot = menu.slots.get(index);
            if (isOverSlot(slot, mouseX, mouseY)) {
                graphics.renderComponentTooltip(font, List.of(
                        slot.getItem().getHoverName(),
                        Component.translatable(networkSlotIndices.contains(index)
                                ? "gui.logicraft.improved_crafting_grid.shortage"
                                : "gui.logicraft.improved_crafting_grid.missing", slot.getItem().getHoverName()).withStyle(ChatFormatting.GRAY)),
                        mouseX, mouseY);
                return true;
            }
        }
        return false;
    }

    private void renderInsertSlotTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        Slot insertSlot = menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX);
        if (insertSlot.isActive() && !insertSlot.hasItem() && isOverSlot(insertSlot, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.improved_crafting_grid.insert_to_network"), mouseX, mouseY);
        }
    }

    private void renderMemorySlotTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        Slot slot = menu.slots.get(ImprovedCraftingGridMenu.MEMORY_SLOT_INDEX);
        if (slot.isActive() && !slot.hasItem() && isOverSlot(slot, mouseX, mouseY)) {
            graphics.renderComponentTooltip(font, List.of(
                    Component.translatable("gui.logicraft.improved_crafting_grid.memory_slot"),
                    Component.translatable("gui.logicraft.improved_crafting_grid.memory_slot_hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        }
    }

    private boolean isOverSlot(Slot slot, int mouseX, int mouseY) {
        int x = leftPos + slot.x;
        int y = topPos + slot.y;
        return mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (renderPopoutTooltip(graphics, mouseX, mouseY) || renderShortageTooltip(graphics, mouseX, mouseY)) {
            return;
        }
        if (network == null || !network.renderTooltip(graphics, mouseX, mouseY)) {
            super.renderTooltip(graphics, mouseX, mouseY);
            renderPatternTooltip(graphics, mouseX, mouseY);
        }
    }

    /** A cell showing only its pattern item has no real item, so the vanilla tooltip skips it. */
    private void renderPatternTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        Slot hovered = hoveredSlot;
        if (hovered == null || hovered.hasItem() || !menu.getCarried().isEmpty() || hovered.getItem().isEmpty()) {
            return;
        }
        ItemStack stack = hovered.getItem();
        graphics.renderTooltip(font, getTooltipFromContainerItem(stack), stack.getTooltipImage(), stack, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        if (tabletTheme()) {
            renderTabletBg(graphics, mouseX, mouseY);
            return;
        }
        TerminalPanel.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        if (menu.hasRequestPipe()) {
            int dividerX = leftPos + craftOffsetX() - 2;
            graphics.fill(dividerX, topPos + 6, dividerX + 1, topPos + imageHeight - 6, DIVIDER_DARK);
            graphics.fill(dividerX + 1, topPos + 6, dividerX + 2, topPos + imageHeight - 6, DIVIDER_LIGHT);
        }

        if (settingsVisible()) {
            renderSettingsPanel(graphics);
        }

        for (Slot slot : menu.slots) {
            if (slot.index == 0 || !slot.isActive()) {
                continue;
            }
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            TerminalPanel.slot(graphics, x - 1, y - 1);
            if (networkSlotIndices.contains(slot.index)) {
                graphics.fill(x, y, x + 16, y + 16, NETWORK_TINT);
            } else if (shortageSlotIndices.contains(slot.index)) {
                graphics.fill(x, y, x + 16, y + 16, SHORTAGE_TINT);
            } else if (availableSlotIndices.contains(slot.index)) {
                graphics.fill(x, y, x + 16, y + 16, AVAILABLE_TINT);
            }
        }

        renderCraftArea(graphics);
        if (menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX).isActive() && !menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX).hasItem()) {
            Slot insert = menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX);
            drawInsertGhost(graphics, leftPos + insert.x - 1, topPos + insert.y - 1);
        }

        Slot memorySlot = menu.slots.get(ImprovedCraftingGridMenu.MEMORY_SLOT_INDEX);
        if (!memorySlot.hasItem()) {
            drawMemoryGhost(graphics, leftPos + memorySlot.x - 1, topPos + memorySlot.y - 1);
        } else {
            renderPopout(graphics, mouseX, mouseY);
        }

        if (network != null) {
            network.renderBg(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (tabletTheme()) {
            graphics.drawString(font, title, titleLabelX, titleLabelY, TabletTheme.CYAN, false);
            graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TabletTheme.DIM, false);
        } else {
            super.renderLabels(graphics, mouseX, mouseY);
        }
        renderWatchers(graphics);
        if (dock != null) {
            dock.renderLabels(graphics);
        }
        if (network != null) {
            network.renderLabels(graphics);
            graphics.drawString(font, Component.translatable("gui.logicraft.improved_crafting_grid.network"), 8, 6, 0xFF404040, false);
        }
    }

    /** A pulsing red dot and the names of whoever else has this grid open from afar, in a pill just above the window. */
    private void renderWatchers(GuiGraphics graphics) {
        List<String> watchers = menu.otherRemoteViewers();
        if (watchers.isEmpty()) {
            return;
        }
        Component text = Component.translatable("gui.logicraft.improved_crafting_grid.watching", String.join(", ", watchers));
        int width = Math.min(font.width(text), imageWidth - 22);
        int x = 0;
        int y = -16;
        graphics.fill(x, y, x + width + 18, y + 14, 0xE0101418);
        graphics.fill(x, y, x + width + 18, y + 1, 0xFF7A2020);
        int pulse = 0x80 + (int) (0x7F * (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 250.0)));
        graphics.fill(x + 5, y + 4, x + 11, y + 10, 0xFF000000 | pulse << 16 | 0x2020);
        graphics.drawString(font, font.plainSubstrByWidth(text.getString(), width), x + 14, y + 3, 0xFFFFD0D0, false);
    }

    /** The tablet's own rendering of the grid, buffer and result: hologram glass on the left, the card dock on the right. */
    private void renderTabletBg(GuiGraphics graphics, int mouseX, int mouseY) {
        TabletTheme.glass(graphics, leftPos, topPos, leftPos + imageWidth, topPos + imageHeight);
        if (dock != null) {
            dock.renderChrome(graphics, mouseX, mouseY);
        }
        if (network != null) {
            TabletTheme.inset(graphics, leftPos + 2, topPos + 2, 176 - 4, imageHeight - 4);
            network.renderBg(graphics, mouseX, mouseY);
        }

        if (settingsVisible()) {
            renderSettingsPanel(graphics);
        }

        for (Slot slot : menu.slots) {
            if (slot.index == 0 || !slot.isActive()) {
                continue;
            }
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            if (dock != null && menu.dock().isDockSlot(slot.index)) {
                dock.renderSlotFrame(graphics, slot);
                continue;
            }
            if (slot.container instanceof net.minecraft.world.entity.player.Inventory) {
                TabletTheme.pad(graphics, x, y, slot.hasItem(), 0x38);
            } else {
                TabletTheme.cell(graphics, x, y);
            }
            if (networkSlotIndices.contains(slot.index)) {
                graphics.fill(x, y, x + 16, y + 16, NETWORK_TINT);
            } else if (shortageSlotIndices.contains(slot.index)) {
                graphics.fill(x, y, x + 16, y + 16, SHORTAGE_TINT);
            } else if (availableSlotIndices.contains(slot.index)) {
                graphics.fill(x, y, x + 16, y + 16, AVAILABLE_TINT);
            }
        }

        int gridLeft = leftPos + craftOffsetX() + ImprovedCraftingGridMenu.GRID_X;
        int gridTop = topPos + ImprovedCraftingGridMenu.GRID_Y;
        int arrowX = gridLeft + 60;
        int arrowY = gridTop + 26;
        graphics.fill(arrowX, arrowY, arrowX + 14, arrowY + 5, TabletTheme.FAINT);
        for (int k = 0; k < 6; k++) {
            graphics.fill(arrowX + 14 + k, arrowY - (5 - k), arrowX + 15 + k, arrowY + 5 + (5 - k), TabletTheme.FAINT);
        }
        int rx = gridLeft + 90;
        int ry = gridTop + 14;
        graphics.fill(rx + 1, ry + 1, rx + 25, ry + 25, 0x4004161C);
        TabletTheme.brackets(graphics, rx, ry, rx + 26, ry + 26, 6, TabletTheme.CYAN);

        Slot insert = menu.slots.get(ImprovedCraftingGridMenu.INSERT_SLOT_INDEX);
        if (insert.isActive() && !insert.hasItem()) {
            drawInsertGhost(graphics, leftPos + insert.x - 1, topPos + insert.y - 1);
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
        if (popupCell >= 0) {
            if (button == 0 && overPopupCheckbox(mouseX, mouseY)) {
                popupAll = !popupAll;
                return true;
            }
            int index = button == 0 ? popupIndexAt(mouseX, mouseY) : -1;
            if (index >= 0) {
                PacketDistributor.sendToServer(new ChooseGridIngredientPacket(menu.terminal().getBlockPos(), popupCell, popupItems.get(index), popupAll));
            }
            closePopup();
            return true;
        }
        if (button == 1 && uplinkEstablished() && choosable(hoveredSlot)) {
            openPopup(hoveredSlot);
            return true;
        }
        if (dock != null && dock.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (!uplinkEstablished() && mouseX < leftPos + STAGE_WIDTH + stageShift()) {
            return true;
        }
        int recipe = recipeCellAt(mouseX, mouseY);
        if (recipe >= 0 && (button == 0 || button == 1)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                    (button == 0 ? ImprovedCraftingGridMenu.BUTTON_MEMORY_LOAD_BASE : ImprovedCraftingGridMenu.BUTTON_MEMORY_DELETE_BASE) + recipe);
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }
        if (button == 0 && hoveredSlot != null && menu.getCarried().isEmpty() && !hasShiftDown()
                && shortageSlotIndices.contains(hoveredSlot.index) && loadRecipeFor(hoveredSlot.getItem())) {
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }
        return (network != null && network.mouseClicked(mouseX, mouseY, button)) || super.mouseClicked(mouseX, mouseY, button);
    }

    /** Puts the first crafting recipe that makes {@code wanted} into the grid, so the missing ingredient can be crafted by hand. */
    private boolean loadRecipeFor(ItemStack wanted) {
        if (minecraft == null || minecraft.level == null) {
            return false;
        }
        var access = minecraft.level.registryAccess();
        for (var holder : minecraft.level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (ItemStack.isSameItem(holder.value().getResultItem(access), wanted)) {
                PacketDistributor.sendToServer(new ApplyJeiRecipePacket(menu.terminal().getBlockPos(), holder.id()));
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton) && !insidePopout(mouseX, mouseY) && !insideSettings(mouseX, mouseY);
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
        if (popupCell >= 0) {
            popupScroll = Math.max(0, Math.min(popupMaxScroll(), popupScroll - (int) Math.signum(scrollY)));
            return true;
        }
        return (network != null && network.mouseScrolled(mouseX, mouseY, scrollY)) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (popupCell >= 0 && keyCode == 256) {
            closePopup();
            return true;
        }
        if (dock != null && dock.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (network != null) {
            if (network.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            if ((keyCode == 257 || keyCode == 335) && craftCountBox.isFocused()) {
                doCraftBatch();
                return true;
            }
            if (craftCountBox.isFocused() && keyCode != 256) {
                return craftCountBox.keyPressed(keyCode, scanCode, modifiers) || craftCountBox.canConsumeInput();
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /**
     * For every distinct item in the grid (pattern or real), requests enough from the network, into
     * the buffer, to craft the grid's current recipe {@code craftCountBox} times over: one per cell
     * per craft, less what real items already sit in the grid's cells. Cells holding a real item
     * are first pinned as pattern (see {@link ImprovedCraftingGridMenu#BUTTON_PIN_REAL_ITEMS}) so
     * the buffer's copies take over once those are used up. Reuses the same {@link RequestPacket}/server-side handling as the
     * network browse panel's single-item request; the server re-validates and clamps each one
     * independently, so a shortfall on one ingredient doesn't block the others.
     */
    private void doCraftBatch() {
        BlockPos pipePos = menu.requestPipePos();
        if (pipePos == null || craftCount <= 0) {
            return;
        }
        List<ItemStack> needed = new ArrayList<>();
        boolean hasReal = false;
        for (int i = 0; i < ImprovedCraftingGridMenu.GRID_SLOT_COUNT; i++) {
            ItemStack stack = menu.slots.get(ImprovedCraftingGridMenu.GRID_SLOT_START + i).getItem();
            if (stack.isEmpty()) {
                continue;
            }
            boolean real = menu.terminal().isRealCell(i);
            hasReal |= real;
            ItemStack existing = needed.stream().filter(w -> ItemStack.isSameItemSameComponents(w, stack)).findFirst().orElse(null);
            int delta = craftCount - (real ? stack.getCount() : 0);
            if (existing != null) {
                existing.grow(delta);
            } else {
                needed.add(stack.copyWithCount(1));
                needed.get(needed.size() - 1).setCount(delta);
            }
        }
        if (hasReal) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ImprovedCraftingGridMenu.BUTTON_PIN_REAL_ITEMS);
        }
        for (ItemStack stack : needed) {
            if (stack.getCount() <= 0) {
                continue;
            }
            PacketDistributor.sendToServer(new RequestPacket(pipePos, stack, stack.getCount()));
        }
    }
}
