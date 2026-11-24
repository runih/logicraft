package net.okkara.logiflow.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.logistics.PendingRequestInfo;
import net.okkara.logiflow.logistics.TransitInfo;
import net.okkara.logiflow.menu.WithdrawCapableMenu;
import net.okkara.logiflow.menu.WithdrawPipeMenu;
import net.okkara.logiflow.network.WithdrawCancelPacket;
import net.okkara.logiflow.network.WithdrawRequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Withdraw pipe's terminal: one vanilla-styled panel whose height follows the game window
 * (the item grid gets every row that fits, at least {@link #MIN_ROWS}), with a small attached
 * panel on its right for the routing controls. Three tabs under the title share the area below
 * them — <b>Storage</b> (everything the network holds), <b>Crafting</b> (everything the network
 * can make, ingredients in the tooltip) and <b>Requests</b> (what has been asked for and how far
 * along it is). Storage and Crafting share a search box, a scrollable grid and the amount
 * controls; clicking an entry selects it and Withdraw sends the request.
 *
 * <p>The Power Upgrade slot is a real slot at the top-right; the player inventory slots are
 * moved to match the fitted height ({@link WithdrawPipeMenu#layoutPlayerInventory}).
 */
public class WithdrawPipeScreen extends RoutingPipeScreen<WithdrawPipeMenu> {

    private enum Tab { STORAGE, CRAFTING, REQUESTS }

    private record Entry(ItemStack stack, @Nullable List<ItemStack> ingredients) {
    }

    private record RequestRow(ItemStack stack, int count, @Nullable Float progress, Component status, long cancelTarget) {
    }

    private static final ResourceLocation UPGRADE_BOLT =
            ResourceLocation.fromNamespaceAndPath(LogiFlowMod.MODID, "textures/gui/upgrade_bolt.png");
    private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE =
            ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    private static final int MAIN_WIDTH = 176;
    private static final int SIDE_GAP = 4;
    private static final int SIDE_WIDTH = 92;
    private static final int SIDE_HEIGHT = 74;
    private static final int MIN_ROWS = 3;
    private static final int WINDOW_MARGIN = 2;
    /** Panel height with no grid rows at all: everything above the grid, the controls and the inventory below it. */
    private static final int BASE_HEIGHT = 204;

    private static final int UPGRADE_SLOT_X = 152;
    private static final int UPGRADE_SLOT_Y = 5;
    private static final int TAB_Y = 21;
    private static final int SEARCH_Y = 38;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 56;
    private static final int COLS = 8;
    private static final int CELL = 18;
    private static final int SCROLLBAR_X = 156;

    private static final int[] PRESETS = {1, 5, 10, 32, 64};
    private static final int MAX_AMOUNT = 99999;

    private static final int REQUEST_ROW_HEIGHT = 22;
    private static final int REQUEST_BAR_WIDTH = 62;
    private static final int REQUEST_STATUS_X = 94;
    private static final int CANCEL_X = 154;
    private static final int CANCEL_SIZE = 14;
    private static final float ARRIVING_PROGRESS = 0.9f;

    private static final int GREY_TEXT = 0xFF707070;
    private static final int SELECTED_TINT = 0x8080FF80;
    private static final int HOVER_TINT = 0x80FFFFFF;

    private Tab tab = Tab.STORAGE;
    private String query = "";
    private int amount = 1;
    private int rows = MIN_ROWS;
    private int scrollOffset;
    private int requestScroll;
    private boolean draggingScrollbar;
    @Nullable
    private ItemStack selected;

    private EditBox searchBox;
    private EditBox amountBox;
    private Button withdrawButton;
    private Button clearButton;
    private final List<AbstractWidget> gridWidgets = new ArrayList<>();
    private final List<AbstractWidget> requestWidgets = new ArrayList<>();

    private List<Entry> entries = List.of();
    private List<ItemStack> entriesInventory;
    private List<NetworkRecipe> entriesRecipes;
    private String entriesQuery;
    private Tab entriesTab;

    public WithdrawPipeScreen(WithdrawPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = MAIN_WIDTH + SIDE_GAP + SIDE_WIDTH;
    }

    private int groupTop() {
        return GRID_Y + rows * CELL + 4;
    }

    private int amountRowY() {
        return groupTop() + 28;
    }

    private int inventoryLabelRowY() {
        return amountRowY() + 22;
    }

    @Override
    protected void init() {
        rows = Math.max(MIN_ROWS, (height - 2 * WINDOW_MARGIN - BASE_HEIGHT) / CELL);
        imageHeight = BASE_HEIGHT + rows * CELL;
        super.init();
        menu.layoutPlayerInventory(inventoryLabelRowY() + 12);
        gridWidgets.clear();
        requestWidgets.clear();

        addRenderableWidget(new TabButton(font, leftPos + 8, topPos + TAB_Y, 48,
                Component.translatable("gui.logiflow.withdraw_pipe.tab_storage"), () -> tab == Tab.STORAGE, () -> selectTab(Tab.STORAGE)));
        addRenderableWidget(new TabButton(font, leftPos + 58, topPos + TAB_Y, 52,
                Component.translatable("gui.logiflow.withdraw_pipe.tab_crafting"), () -> tab == Tab.CRAFTING, () -> selectTab(Tab.CRAFTING)));
        addRenderableWidget(new TabButton(font, leftPos + 112, topPos + TAB_Y, 56,
                Component.translatable("gui.logiflow.withdraw_pipe.tab_requests"), () -> tab == Tab.REQUESTS, () -> selectTab(Tab.REQUESTS)));

        searchBox = addRenderableWidget(new EditBox(font, leftPos + 8, topPos + SEARCH_Y, 160, 14,
                Component.translatable("gui.logiflow.withdraw_pipe.search")));
        searchBox.setMaxLength(50);
        searchBox.setHint(Component.translatable("gui.logiflow.withdraw_pipe.search_hint"));
        searchBox.setValue(query);
        searchBox.setResponder(text -> {
            query = text.trim().toLowerCase();
            scrollOffset = 0;
        });
        gridWidgets.add(searchBox);

        int presetsY = topPos + groupTop() + 11;
        for (int i = 0; i < PRESETS.length; i++) {
            int preset = PRESETS[i];
            TabButton button = addRenderableWidget(new TabButton(font, leftPos + 8 + i * 32, presetsY, 30,
                    Component.literal(Integer.toString(preset)), () -> amount == preset, () -> setAmount(preset)));
            gridWidgets.add(button);
        }

        int rowY = topPos + amountRowY();
        gridWidgets.add(addRenderableWidget(Button.builder(Component.literal("-"), btn -> setAmount(amount - 1))
                .bounds(leftPos + 8, rowY, 14, 16).build()));
        amountBox = addRenderableWidget(new EditBox(font, leftPos + 24, rowY, 34, 16,
                Component.translatable("gui.logiflow.withdraw_pipe.quantity")));
        amountBox.setMaxLength(5);
        amountBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        amountBox.setValue(Integer.toString(amount));
        amountBox.setResponder(text -> amount = text.isEmpty() ? 0 : Integer.parseInt(text));
        gridWidgets.add(amountBox);
        gridWidgets.add(addRenderableWidget(Button.builder(Component.literal("+"), btn -> setAmount(amount + 1))
                .bounds(leftPos + 60, rowY, 14, 16).build()));
        withdrawButton = addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.withdraw_pipe.withdraw"), btn -> doWithdraw())
                .bounds(leftPos + 78, rowY, 90, 16).build());
        gridWidgets.add(withdrawButton);

        clearButton = addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.withdraw_pipe.requests_clear"),
                        btn -> PacketDistributor.sendToServer(new WithdrawCancelPacket(menu.pipePos(), WithdrawCancelPacket.EVERYTHING)))
                .bounds(leftPos + 128, topPos + SEARCH_Y, 40, 14)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.withdraw_pipe.requests_clear_tooltip")))
                .build());
        requestWidgets.add(clearButton);

        int sideX = leftPos + MAIN_WIDTH + SIDE_GAP;
        addRenderableWidget(Button.builder(Component.literal("-"), btn -> adjustPriority(-1))
                .bounds(sideX + 8, topPos + 20, 12, 14).build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> adjustPriority(1))
                .bounds(sideX + 38, topPos + 20, 12, 14).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.logiflow.pipe_routes.button"), btn -> openRoutingTable())
                .bounds(sideX + 8, topPos + 54, 76, 14)
                .tooltip(Tooltip.create(Component.translatable("gui.logiflow.pipe_info.view_routing_table")))
                .build());

        applyTab();
    }

    private void selectTab(Tab next) {
        if (tab == next) {
            return;
        }
        tab = next;
        scrollOffset = 0;
        requestScroll = 0;
        applyTab();
    }

    private void applyTab() {
        boolean requests = tab == Tab.REQUESTS;
        gridWidgets.forEach(widget -> widget.visible = !requests);
        requestWidgets.forEach(widget -> widget.visible = requests);
        setFocused(requests ? null : searchBox);
    }

    private void setAmount(int value) {
        amount = Math.max(1, Math.min(MAX_AMOUNT, value));
        amountBox.setValue(Integer.toString(amount));
    }

    // ---- data ----

    private void refreshEntries() {
        List<ItemStack> inventory = menu.networkInventory();
        List<NetworkRecipe> recipes = menu.networkRecipes();
        if (inventory == entriesInventory && recipes == entriesRecipes && query.equals(entriesQuery) && tab == entriesTab) {
            return;
        }
        entriesInventory = inventory;
        entriesRecipes = recipes;
        entriesQuery = query;
        entriesTab = tab;

        List<Entry> next = new ArrayList<>();
        if (tab == Tab.STORAGE) {
            for (ItemStack stack : inventory) {
                if (stack.getCount() > 0 && matches(stack)) {
                    next.add(new Entry(stack, null));
                }
            }
        } else if (tab == Tab.CRAFTING) {
            for (NetworkRecipe recipe : recipes) {
                if (matches(recipe.result()) && !containsStack(next, recipe.result())) {
                    next.add(new Entry(recipe.result().copyWithCount(1), recipe.ingredients()));
                }
            }
            // Items listed purely because a Crafting Pipe produces them can have no recipe row.
            for (ItemStack stack : inventory) {
                if (stack.getCount() == 0 && matches(stack) && !containsStack(next, stack)) {
                    next.add(new Entry(stack.copyWithCount(1), null));
                }
            }
        }
        next.sort((a, b) -> a.stack().getHoverName().getString().compareToIgnoreCase(b.stack().getHoverName().getString()));
        entries = next;
    }

    private boolean matches(ItemStack stack) {
        return query.isEmpty() || stack.getHoverName().getString().toLowerCase().contains(query);
    }

    private static boolean containsStack(List<Entry> list, ItemStack stack) {
        for (Entry entry : list) {
            if (ItemStack.isSameItemSameComponents(entry.stack(), stack)) {
                return true;
            }
        }
        return false;
    }

    private int maxScroll() {
        return Math.max(0, (entries.size() + COLS - 1) / COLS - rows);
    }

    private List<RequestRow> requestRows() {
        List<RequestRow> result = new ArrayList<>();
        for (TransitInfo transit : menu.requestTransits()) {
            Component status;
            if (transit.returning()) {
                status = Component.translatable("gui.logiflow.withdraw_pipe.status_returning");
            } else if (transit.progress() >= ARRIVING_PROGRESS) {
                status = Component.translatable("gui.logiflow.withdraw_pipe.status_arriving");
            } else {
                status = Component.translatable("gui.logiflow.withdraw_pipe.status_hops", transit.hopsDone(), transit.totalHops());
            }
            result.add(new RequestRow(transit.item(), transit.item().getCount(), transit.progress(), status, transit.id()));
        }
        for (PendingRequestInfo pending : menu.requestPending()) {
            Component status = Component.translatable(pending.crafting()
                    ? "gui.logiflow.withdraw_pipe.status_crafting" : "gui.logiflow.withdraw_pipe.status_waiting");
            result.add(new RequestRow(pending.wanted(), pending.outstanding(), null, status, WithdrawCancelPacket.PENDING_WANT));
        }
        return result;
    }

    private int requestCapacity() {
        return Math.max(1, rows * CELL / REQUEST_ROW_HEIGHT);
    }

    private int maxRequestScroll(int total) {
        return Math.max(0, total - requestCapacity());
    }

    // ---- rendering ----

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refreshEntries();
        withdrawButton.active = selected != null && amount > 0;
        scrollOffset = Math.min(scrollOffset, maxScroll());
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        TerminalPanel.panel(graphics, leftPos, topPos, MAIN_WIDTH, imageHeight);
        TerminalPanel.panel(graphics, leftPos + MAIN_WIDTH + SIDE_GAP, topPos, SIDE_WIDTH, SIDE_HEIGHT);

        TerminalPanel.slot(graphics, leftPos + UPGRADE_SLOT_X - 1, topPos + UPGRADE_SLOT_Y - 1);
        if (!menu.getSlot(WithdrawPipeMenu.UPGRADE_SLOT).hasItem()) {
            graphics.blit(UPGRADE_BOLT, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y, 0, 0, 16, 16, 16, 16);
        }

        int inventoryTop = inventoryLabelRowY() + 11;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                TerminalPanel.slot(graphics, leftPos + 7 + col * CELL, topPos + inventoryTop + row * CELL);
            }
        }
        for (int col = 0; col < 9; col++) {
            TerminalPanel.slot(graphics, leftPos + 7 + col * CELL, topPos + inventoryTop + 58);
        }

        if (tab == Tab.REQUESTS) {
            renderRequests(graphics, mouseX, mouseY);
        } else {
            renderGrid(graphics, mouseX, mouseY);
        }
    }

    private void renderGrid(GuiGraphics graphics, int mouseX, int mouseY) {
        int gridX = leftPos + GRID_X;
        int gridY = topPos + GRID_Y;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < COLS; col++) {
                int x = gridX + col * CELL;
                int y = gridY + row * CELL;
                TerminalPanel.slot(graphics, x - 1, y - 1);
                int index = (scrollOffset + row) * COLS + col;
                if (index >= entries.size()) {
                    continue;
                }
                ItemStack stack = entries.get(index).stack();
                graphics.renderItem(stack, x, y);
                if (tab == Tab.STORAGE) {
                    graphics.renderItemDecorations(font, stack, x, y, WithdrawCapableMenu.countLabel(stack.getCount()));
                }
                if (selected != null && ItemStack.isSameItemSameComponents(stack, selected)) {
                    graphics.fill(x, y, x + 16, y + 16, SELECTED_TINT);
                } else if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    graphics.fill(x, y, x + 16, y + 16, HOVER_TINT);
                }
            }
        }
        TerminalPanel.scrollbar(graphics, leftPos + SCROLLBAR_X, gridY, rows * CELL, scrollOffset, maxScroll());
        if (entries.isEmpty() && query.isEmpty()) {
            Component text = Component.translatable(tab == Tab.CRAFTING
                    ? "gui.logiflow.withdraw_pipe.nothing_craftable" : "gui.logiflow.withdraw_pipe.nothing_stored");
            graphics.drawString(font, fit(text.getString(), COLS * CELL), gridX + 2, gridY + 4, GREY_TEXT, false);
        }
    }

    private void renderRequests(GuiGraphics graphics, int mouseX, int mouseY) {
        List<RequestRow> rowsData = requestRows();
        requestScroll = Math.min(requestScroll, maxRequestScroll(rowsData.size()));
        long time = Util.getMillis();
        for (int i = 0; i < requestCapacity(); i++) {
            int index = requestScroll + i;
            if (index >= rowsData.size()) {
                break;
            }
            RequestRow row = rowsData.get(index);
            int y = topPos + GRID_Y + i * REQUEST_ROW_HEIGHT;
            TerminalPanel.slot(graphics, leftPos + 7, y - 1);
            graphics.renderItem(row.stack(), leftPos + 8, y);
            graphics.drawString(font, fit(row.stack().getHoverName().getString() + " x" + row.count(), CANCEL_X - 28 - 2),
                    leftPos + 28, y, LABEL_COLOR, false);
            if (row.progress() == null) {
                TerminalPanel.pendingBar(graphics, leftPos + 28, y + 11, REQUEST_BAR_WIDTH, time);
            } else {
                TerminalPanel.progressBar(graphics, leftPos + 28, y + 11, REQUEST_BAR_WIDTH, row.progress());
            }
            graphics.drawString(font, fit(row.status().getString(), CANCEL_X - REQUEST_STATUS_X - 2),
                    leftPos + REQUEST_STATUS_X, y + 10, GREY_TEXT, false);

            int cancelX = leftPos + CANCEL_X;
            int cancelY = y + 1;
            boolean hovered = isOverCancel(mouseX, mouseY, cancelX, cancelY);
            graphics.blitSprite(hovered ? BUTTON_HIGHLIGHTED_SPRITE : BUTTON_SPRITE, cancelX, cancelY, CANCEL_SIZE, CANCEL_SIZE);
            graphics.drawCenteredString(font, "x", cancelX + CANCEL_SIZE / 2, cancelY + 3, 0xFFFFFFFF);
        }
    }

    private static boolean isOverCancel(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + CANCEL_SIZE && mouseY >= y && mouseY < y + CANCEL_SIZE;
    }

    private String fit(String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, maxWidth - font.width("...")) + "...";
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelRowY(), LABEL_COLOR, false);

        int groupTop = groupTop();
        if (tab == Tab.REQUESTS) {
            int count = menu.requestTransits().size() + menu.requestPending().size();
            graphics.drawString(font, count == 0
                    ? Component.translatable("gui.logiflow.withdraw_pipe.requests_none")
                    : Component.translatable("gui.logiflow.withdraw_pipe.requests_count", count), 8, SEARCH_Y + 3, LABEL_COLOR, false);
            boolean overflow = count > requestCapacity();
            graphics.drawString(font, Component.translatable(overflow
                    ? "gui.logiflow.withdraw_pipe.requests_more" : "gui.logiflow.withdraw_pipe.requests_hint"), 8, groupTop, GREY_TEXT, false);
        } else {
            graphics.drawString(font, selectionLine(), 8, groupTop, selected == null ? GREY_TEXT : LABEL_COLOR, false);
        }

        int sideX = MAIN_WIDTH + SIDE_GAP;
        graphics.drawString(font, Component.translatable("gui.logiflow.pipe_routes.priority"), sideX + 8, 8, LABEL_COLOR, false);
        graphics.drawCenteredString(font, Integer.toString(menu.priority()), sideX + 29, 23, 0xFFFFFFFF);
        graphics.drawString(font, Component.translatable("gui.logiflow.pipe_routes.routed", menu.itemsRouted()),
                sideX + 8, 42, GREY_TEXT, false);
    }

    private String selectionLine() {
        if (selected == null) {
            return Component.translatable("gui.logiflow.withdraw_pipe.none_selected").getString();
        }
        String name = selected.getHoverName().getString();
        Component line;
        if (tab == Tab.CRAFTING) {
            line = Component.translatable("gui.logiflow.withdraw_pipe.craftable", name);
        } else {
            int available = 0;
            for (ItemStack stack : menu.networkInventory()) {
                if (ItemStack.isSameItemSameComponents(stack, selected)) {
                    available = stack.getCount();
                    break;
                }
            }
            line = Component.translatable("gui.logiflow.withdraw_pipe.available", name, WithdrawCapableMenu.countLabel(available));
        }
        return fit(line.getString(), 160);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (tab == Tab.REQUESTS) {
            List<RequestRow> rowsData = requestRows();
            for (int i = 0; i < requestCapacity() && requestScroll + i < rowsData.size(); i++) {
                int y = topPos + GRID_Y + i * REQUEST_ROW_HEIGHT;
                if (isOverCancel(mouseX, mouseY, leftPos + CANCEL_X, y + 1)) {
                    graphics.renderTooltip(font, Component.translatable("gui.logiflow.withdraw_pipe.requests_cancel"), mouseX, mouseY);
                    return;
                }
            }
        } else {
            Entry hovered = entryAt(mouseX, mouseY);
            if (hovered != null) {
                List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, hovered.stack()));
                if (hovered.ingredients() != null && !hovered.ingredients().isEmpty()) {
                    lines.add(Component.translatable("gui.logiflow.withdraw_pipe.ingredients").withStyle(ChatFormatting.GRAY));
                    List<ItemStack> seen = new ArrayList<>();
                    for (ItemStack ingredient : hovered.ingredients()) {
                        if (seen.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, ingredient))) {
                            seen.add(ingredient);
                            lines.add(Component.literal(" ").append(ingredient.getHoverName()).withStyle(ChatFormatting.GRAY));
                        }
                    }
                }
                graphics.renderTooltip(font, lines, hovered.stack().getTooltipImage(), mouseX, mouseY);
                return;
            }
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    // ---- input ----

    @Nullable
    private Entry entryAt(double mouseX, double mouseY) {
        double relX = mouseX - leftPos - GRID_X;
        double relY = mouseY - topPos - GRID_Y;
        if (relX < 0 || relY < 0 || relX >= COLS * CELL || relY >= rows * CELL) {
            return null;
        }
        int index = (scrollOffset + (int) (relY / CELL)) * COLS + (int) (relX / CELL);
        return index < entries.size() ? entries.get(index) : null;
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        return mouseX >= leftPos + SCROLLBAR_X && mouseX < leftPos + SCROLLBAR_X + TerminalPanel.SCROLLBAR_WIDTH
                && mouseY >= topPos + GRID_Y && mouseY < topPos + GRID_Y + rows * CELL;
    }

    /**
     * {@link net.minecraft.client.gui.screens.inventory.AbstractContainerScreen#mouseClicked}
     * always returns true once its own slot-click handling runs — even for a click that hit no
     * real {@code Slot} at all — so the grid, the scrollbar and the cancel buttons are hit-tested
     * first, and only a click outside all of them is passed on to {@code super} (widgets, real
     * slots, the player inventory).
     */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (tab == Tab.REQUESTS) {
                if (clickRequestCancel(mouseX, mouseY)) {
                    return true;
                }
            } else {
                Entry entry = entryAt(mouseX, mouseY);
                if (entry != null) {
                    selected = entry.stack().copy();
                    return true;
                }
                if (isOverScrollbar(mouseX, mouseY)) {
                    draggingScrollbar = true;
                    scrollOffset = TerminalPanel.scrollOffsetAt(mouseY, topPos + GRID_Y, rows * CELL, maxScroll());
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean clickRequestCancel(double mouseX, double mouseY) {
        List<RequestRow> rowsData = requestRows();
        for (int i = 0; i < requestCapacity() && requestScroll + i < rowsData.size(); i++) {
            int y = topPos + GRID_Y + i * REQUEST_ROW_HEIGHT;
            if (isOverCancel(mouseX, mouseY, leftPos + CANCEL_X, y + 1)) {
                PacketDistributor.sendToServer(new WithdrawCancelPacket(menu.pipePos(), rowsData.get(requestScroll + i).cancelTarget()));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            scrollOffset = TerminalPanel.scrollOffsetAt(mouseY, topPos + GRID_Y, rows * CELL, maxScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = (int) -Math.signum(scrollY);
        if (tab == Tab.REQUESTS) {
            requestScroll = Math.max(0, Math.min(maxRequestScroll(menu.requestTransits().size() + menu.requestPending().size()),
                    requestScroll + step));
        } else {
            scrollOffset = Math.max(0, Math.min(maxScroll(), scrollOffset + step));
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && amountBox.isFocused()) {
            doWithdraw();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void doWithdraw() {
        if (selected == null || amount <= 0) {
            return;
        }
        var itemId = BuiltInRegistries.ITEM.getKey(selected.getItem());
        if (itemId == null) {
            return;
        }
        var customData = selected.get(DataComponents.CUSTOM_DATA);
        PacketDistributor.sendToServer(
                new WithdrawRequestPacket(menu.pipePos(), itemId, customData == null ? null : customData.copyTag(), amount));
    }
}
