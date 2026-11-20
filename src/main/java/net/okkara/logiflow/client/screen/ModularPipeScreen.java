package net.okkara.logiflow.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.menu.ModularPipeMenu;
import net.okkara.logiflow.network.AdjustPriorityPacket;
import net.okkara.logiflow.network.WithdrawRequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * One module slot + filter slot per row on the right, the shared pipe-info panel (routing table
 * button, priority stepper, pass-through counter) on the left, and — only when this pipe
 * currently holds a Withdraw module — the same network browse/withdraw grid {@code
 * WithdrawPipeScreen} uses, inside that same left panel.
 */
public class ModularPipeScreen extends AbstractContainerScreen<ModularPipeMenu> {

    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_GAP = 8;
    private static final int RIGHT_WIDTH = 176;

    private static final int GRID_COLS = 8;
    private static final int GRID_ROWS = 4;
    private static final int CELL = 18;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 92;

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int CELL_BG = 0xFF2A2A2A;
    private static final int CELL_SELECTED = 0xFF4A6A3A;

    @Nullable
    private EditBox searchBox;
    @Nullable
    private EditBox quantityBox;
    private List<ItemStack> filtered = List.of();
    private int scrollOffset;
    @Nullable
    private ItemStack selected;

    public ModularPipeScreen(ModularPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        int rightHeight = 17 + menu.moduleSlotCount() * 20 + 20 + 58 + 18 + 8;
        int leftHeight = menu.hasWithdrawModule() ? 224 : 70;
        this.imageWidth = PANEL_WIDTH + PANEL_GAP + RIGHT_WIDTH;
        this.imageHeight = Math.max(rightHeight, leftHeight);
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = PANEL_WIDTH + PANEL_GAP + 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = this.titleLabelX;
        this.inventoryLabelY = 17 + menu.moduleSlotCount() * 20 + 10;

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.pipe_info.view_routing_table"), btn -> openRoutingTable())
                .bounds(leftPos + 8, topPos + 8, 144, 16)
                .build());

        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustPriority(-1))
                .bounds(leftPos + 8, topPos + 32, 16, 16)
                .build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustPriority(1))
                .bounds(leftPos + 100, topPos + 32, 16, 16)
                .build());

        if (!menu.hasWithdrawModule()) {
            return;
        }

        searchBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + 68, 144, 14,
                Component.translatable("gui.logiflow.withdraw_pipe.search")));
        searchBox.setMaxLength(50);
        searchBox.setResponder(text -> {
            scrollOffset = 0;
            selected = null;
        });

        quantityBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + 166, 56, 16,
                Component.translatable("gui.logiflow.withdraw_pipe.quantity")));
        quantityBox.setMaxLength(6);
        quantityBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        quantityBox.setValue("1");

        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.withdraw_pipe.withdraw"), btn -> doWithdraw())
                .bounds(leftPos + 70, topPos + 164, 82, 18)
                .build());
    }

    private void openRoutingTable() {
        Minecraft.getInstance().setScreen(new RoutingTableScreen(this, menu.routingTable()));
    }

    private void adjustPriority(int delta) {
        PacketDistributor.sendToServer(new AdjustPriorityPacket(menu.pipePos(), delta));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (menu.hasWithdrawModule()) {
            refreshFiltered();
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        PipeInfoPanelRenderer.renderPriorityLabel(graphics, font, leftPos + 28, topPos + 36, menu.priority());
        PipeInfoPanelRenderer.renderItemsRouted(graphics, font, leftPos + 8, topPos + 52, menu.itemsRouted());
        if (menu.hasWithdrawModule()) {
            renderGrid(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + PANEL_WIDTH, topPos, leftPos + PANEL_WIDTH + 1, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            drawSlotCell(graphics, leftPos + slot.x, topPos + slot.y);
        }
    }

    private void drawSlotCell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
        graphics.fill(x, y, x + 16, y + 16, 0xFF373737);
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
                graphics.renderItemDecorations(font, stack, x + 1, y + 1, String.valueOf(stack.getCount()));
                if (mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL) {
                    hovered = stack;
                }
            }
        }

        if (hovered != null) {
            graphics.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (menu.hasWithdrawModule()) {
            int gx = leftPos + GRID_X;
            int gy = topPos + GRID_Y;
            int gridWidth = GRID_COLS * CELL;
            int gridHeight = GRID_ROWS * CELL;
            if (mouseX >= gx && mouseX < gx + gridWidth && mouseY >= gy && mouseY < gy + gridHeight) {
                int col = (int) ((mouseX - gx) / CELL);
                int row = (int) ((mouseY - gy) / CELL);
                int index = (scrollOffset + row) * GRID_COLS + col;
                if (index >= 0 && index < filtered.size()) {
                    selected = filtered.get(index).copy();
                    quantityBox.setValue(String.valueOf(Math.min(selected.getCount(), 64)));
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!menu.hasWithdrawModule()) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int maxScroll = Math.max(0, ceilDiv(filtered.size(), GRID_COLS) - GRID_ROWS);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (menu.hasWithdrawModule() && (keyCode == 257 || keyCode == 335) && quantityBox.isFocused()) {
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
