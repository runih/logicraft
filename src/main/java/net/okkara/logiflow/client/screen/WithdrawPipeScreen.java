package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.menu.WithdrawCapableMenu;
import net.okkara.logiflow.menu.WithdrawPipeMenu;
import net.okkara.logiflow.network.AdjustPriorityPacket;
import net.okkara.logiflow.network.WithdrawRequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * No background texture — the whole panel is hand-drawn with flat fills, since this isn't a fixed
 * slot layout a vanilla GUI atlas would already cover. A searchable grid of everything the
 * network's Supply pipes hold sits above the player's own inventory; clicking an entry selects it,
 * then a quantity box and a Withdraw button send a request for that many. A second panel to the
 * right shows the routing table/priority/pass-through-counter every "smart" pipe now has — same
 * panel {@link PipeInfoScreen} uses on its own; see {@link PipeInfoPanelRenderer}.
 */
public class WithdrawPipeScreen extends AbstractContainerScreen<WithdrawPipeMenu> {

    private static final int GRID_COLS = 8;
    private static final int GRID_ROWS = 4;
    private static final int CELL = 18;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 36;

    private static final int BASE_WIDTH = 176;
    private static final int PANEL_GAP = 8;
    private static final int INFO_PANEL_WIDTH = 160;

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int CELL_BG = 0xFF2A2A2A;
    private static final int CELL_SELECTED = 0xFF4A6A3A;

    private EditBox searchBox;
    private EditBox quantityBox;
    private Button recipesToggle;
    private List<ItemStack> filtered = List.of();
    private int scrollOffset;
    private int recipeScrollOffset;
    private boolean showingRecipes;
    @Nullable
    private ItemStack selected;

    public WithdrawPipeScreen(WithdrawPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = BASE_WIDTH + PANEL_GAP + INFO_PANEL_WIDTH;
        this.imageHeight = 224;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 132;

        searchBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + 20, 118, 14,
                Component.translatable("gui.logiflow.withdraw_pipe.search")));
        searchBox.setMaxLength(50);
        searchBox.setResponder(text -> {
            scrollOffset = 0;
            selected = null;
        });
        setInitialFocus(searchBox);

        recipesToggle = addRenderableWidget(Button.builder(recipesToggleLabel(), btn -> toggleRecipesView())
                .bounds(leftPos + 130, topPos + 19, 38, 16)
                .build());

        quantityBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + 124, 56, 16,
                Component.translatable("gui.logiflow.withdraw_pipe.quantity")));
        quantityBox.setMaxLength(6);
        quantityBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        quantityBox.setValue("1");

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.withdraw_pipe.withdraw"), btn -> doWithdraw())
                .bounds(leftPos + 70, topPos + 122, 98, 18)
                .build());

        int panelX = leftPos + BASE_WIDTH + PANEL_GAP;
        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.pipe_info.view_routing_table"), btn -> openRoutingTable())
                .bounds(panelX + 8, topPos + 8, 144, 16)
                .build());

        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustPriority(-1))
                .bounds(panelX + 8, topPos + 32, 16, 16)
                .build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustPriority(1))
                .bounds(panelX + 100, topPos + 32, 16, 16)
                .build());
    }

    private void openRoutingTable() {
        Minecraft.getInstance().setScreen(new RoutingTableScreen(this, menu.routingTable()));
    }

    private void adjustPriority(int delta) {
        PacketDistributor.sendToServer(new AdjustPriorityPacket(menu.pipePos(), delta));
    }

    private Component recipesToggleLabel() {
        return showingRecipes
                ? Component.translatable("gui.logiflow.withdraw_pipe.view_items")
                : Component.translatable("gui.logiflow.withdraw_pipe.view_recipes");
    }

    private void toggleRecipesView() {
        showingRecipes = !showingRecipes;
        recipesToggle.setMessage(recipesToggleLabel());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refreshFiltered();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (showingRecipes) {
            renderRecipes(graphics, mouseX, mouseY);
        } else {
            renderGrid(graphics, mouseX, mouseY);
        }
        int panelX = leftPos + BASE_WIDTH + PANEL_GAP + 8;
        PipeInfoPanelRenderer.renderPriorityLabel(graphics, font, panelX, topPos + 36, menu.priority());
        PipeInfoPanelRenderer.renderItemsRouted(graphics, font, panelX, topPos + 52, menu.itemsRouted());
    }

    private void renderRecipes(GuiGraphics graphics, int mouseX, int mouseY) {
        int gx = leftPos + GRID_X;
        int gy = topPos + GRID_Y;
        int width = GRID_COLS * CELL;
        int height = GRID_ROWS * CELL;
        List<NetworkRecipe> recipes = menu.networkRecipes();
        int maxScroll = NetworkRecipesPanelRenderer.maxScroll(recipes, height);
        if (recipeScrollOffset > maxScroll) {
            recipeScrollOffset = maxScroll;
        }
        Component empty = NetworkRecipesPanelRenderer.noRecipesLabel(recipes);
        if (empty != null) {
            graphics.drawString(font, empty, gx, gy, 0xA0A0A0, false);
            return;
        }
        NetworkRecipesPanelRenderer.render(graphics, font, gx, gy, width, height, recipes, recipeScrollOffset, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + BASE_WIDTH, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + BASE_WIDTH, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + BASE_WIDTH, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + BASE_WIDTH - 1, topPos, leftPos + BASE_WIDTH, topPos + imageHeight, PANEL_BORDER);

        int panelX = leftPos + BASE_WIDTH + PANEL_GAP;
        graphics.fill(panelX, topPos, panelX + INFO_PANEL_WIDTH, topPos + imageHeight, PANEL_BG);
        graphics.fill(panelX, topPos, panelX + INFO_PANEL_WIDTH, topPos + 1, PANEL_BORDER);
        graphics.fill(panelX, topPos + imageHeight - 1, panelX + INFO_PANEL_WIDTH, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(panelX, topPos, panelX + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(panelX + INFO_PANEL_WIDTH - 1, topPos, panelX + INFO_PANEL_WIDTH, topPos + imageHeight, PANEL_BORDER);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotCell(graphics, leftPos + 8 + col * 18, topPos + 140 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotCell(graphics, leftPos + 8 + col * 18, topPos + 198);
        }
    }

    private void drawSlotCell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF373737);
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
        int y = topPos + 112;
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

    /**
     * {@link AbstractContainerScreen#mouseClicked} always returns true once its own slot-click
     * handling runs — even for a click that hit no real {@code Slot} at all — so checking it
     * first and only handling the grid on a {@code false} result never actually reached the grid.
     * Hit-test the grid first instead, and only defer to {@code super} (widgets, real slots, the
     * player inventory) for clicks outside it.
     */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int gx = leftPos + GRID_X;
        int gy = topPos + GRID_Y;
        int gridWidth = GRID_COLS * CELL;
        int gridHeight = GRID_ROWS * CELL;
        if (showingRecipes) {
            List<NetworkRecipe> recipes = menu.networkRecipes();
            int row = NetworkRecipesPanelRenderer.rowAt(gx, gy, gridWidth, gridHeight, (int) mouseX, (int) mouseY, recipeScrollOffset, recipes);
            if (row >= 0) {
                selectResult(recipes.get(row).result());
                return true;
            }
            if (mouseX >= gx && mouseX < gx + gridWidth && mouseY >= gy && mouseY < gy + gridHeight) {
                return true;
            }
        } else if (mouseX >= gx && mouseX < gx + gridWidth && mouseY >= gy && mouseY < gy + gridHeight) {
            int col = (int) ((mouseX - gx) / CELL);
            int row = (int) ((mouseY - gy) / CELL);
            int index = (scrollOffset + row) * GRID_COLS + col;
            if (index >= 0 && index < filtered.size()) {
                selectResult(filtered.get(index));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void selectResult(ItemStack stack) {
        selected = stack.copy();
        int defaultQty = Math.min(Math.max(selected.getCount(), 1), 64);
        quantityBox.setValue(String.valueOf(defaultQty));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (showingRecipes) {
            int height = GRID_ROWS * CELL;
            int maxScroll = NetworkRecipesPanelRenderer.maxScroll(menu.networkRecipes(), height);
            recipeScrollOffset = Math.max(0, Math.min(maxScroll, recipeScrollOffset - (int) Math.signum(scrollY)));
            return true;
        }
        int maxScroll = Math.max(0, ceilDiv(filtered.size(), GRID_COLS) - GRID_ROWS);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && quantityBox.isFocused()) {
            doWithdraw();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void doWithdraw() {
        if (selected == null) {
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
                new WithdrawRequestPacket(menu.pipePos(), itemId, customData == null ? null : customData.copyTag(), quantity));
    }

    private static int ceilDiv(int a, int b) {
        return (a + b - 1) / b;
    }
}
