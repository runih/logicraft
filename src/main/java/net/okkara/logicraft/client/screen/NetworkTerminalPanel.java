package net.okkara.logicraft.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.blockentity.CraftActivity;
import net.okkara.logicraft.config.LogiCraftClientConfig;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.menu.RequestCapableMenu;
import net.okkara.logicraft.network.RequestCancelPacket;
import net.okkara.logicraft.network.RequestPacket;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The network browser shared by the Request pipe's terminal and the Improved Crafting Grid: a
 * 160-wide column with three tabs under the title — <b>Storage</b> (everything the network
 * holds), <b>Crafting</b> (everything it can make, ingredients in the tooltip) and
 * <b>Requests</b> (what has been asked for and how far along it is, crafting included) — plus the
 * search box, the scrollable grid, the amount controls and the Request button.
 *
 * <p>Everything is laid out relative to the origin handed to {@link #init}, which the owning
 * screen must also use as its own {@code leftPos/topPos} for {@link #renderLabels} (the labels
 * are drawn in the screen's translated, panel-relative coordinate space). The panel draws no
 * background of its own — the screen draws one panel behind it.
 */
final class NetworkTerminalPanel {

    private enum Tab { STORAGE, CRAFTING, REQUESTS }

    private enum Sort { NAME, MOD, AMOUNT }

    private record Entry(ItemStack stack, @Nullable List<ItemStack> ingredients) {
    }

    private record RequestRow(ItemStack stack, int count, @Nullable Float progress, boolean crafting, Component status,
                              long cancelTarget, int statusColor, @Nullable CraftActivity activity, List<Component> hint) {
    }

    /** One ingredient line in the recipe window: what the crafts need, what the network holds, and whether it can make more itself. */
    /** {@code depth} is how many crafts down the ingredient sits under the requested item: 0 for its own ingredients. */
    private record Need(ItemStack stack, int need, int have, boolean craftable, int depth) {
        Need(ItemStack stack, int need, int have, boolean craftable) {
            this(stack, need, have, craftable, 0);
        }

        boolean missing() {
            return have < need;
        }
    }

    private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE =
            ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    static final int WIDTH = 176;
    static final int MIN_ROWS = 3;
    /** Space kept free above and below a height-fitted panel, so it never covers the game's own hotbar at the bottom of the window. */
    static final int HUD_CLEARANCE = 26;
    /** Where the grid starts, panel-relative. */
    static final int GRID_Y = 56;

    private static final int TAB_Y = 21;
    private static final int SEARCH_Y = 38;
    private static final int GRID_X = 8;
    private static final int COLS = 8;
    private static final int CELL = 18;
    private static final int SCROLLBAR_X = 156;
    /** From the group top (just below the grid) to the bottom of the Request row. */
    private static final int CONTROLS_END = 44;
    private static final int SORT_X = 128;
    private static final int SORT_WIDTH = 40;

    private static final int[] PRESETS = {1, 5, 10, 32, 64};
    private static final int MAX_AMOUNT = 99999;

    private static final int REQUEST_ROW_HEIGHT = 22;
    private static final int REQUEST_BAR_WIDTH = 62;
    private static final int REQUEST_STATUS_X = 94;
    private static final int CANCEL_X = 154;
    private static final int CANCEL_SIZE = 14;
    private static final float ARRIVING_PROGRESS = 0.9f;

    private static final int LABEL_COLOR = 0xFF404040;
    private boolean themed;
    private static final int DIALOG_X = 6;
    private static final int DIALOG_Y = 44;
    private static final int DIALOG_WIDTH = WIDTH - 12;
    private static final int DIALOG_HEIGHT = 70;
    private static final int DIALOG_BUTTON_Y = 46;
    private static final int DIALOG_BUTTON_WIDTH = 70;
    private static final int DIALOG_BUTTON_HEIGHT = 16;
    private static final int GREY_TEXT = 0xFF707070;
    private static final int SELECTED_TINT = 0x8080FF80;
    private static final int HOVER_TINT = 0x80FFFFFF;
    private static final int CRAFTING_BAR = 0xFF3A7BD5;
    private static final int BUSY_HIGHLIGHT = 0xFFFFAA00;
    private static final int STALE_HIGHLIGHT = 0xFFFF3030;
    private static final int WAITING_BAR = 0xFFC8962A;
    private static final int STALLED_BAR = 0xFFB02020;
    private static final int DETAIL_HEADER = 38;
    private static final int DETAIL_ROW = 18;
    private static final int DETAIL_FOOTER = 26;
    private static final int DETAIL_NOTE = 11;
    private static final int DETAIL_MAX_DEPTH = 4;
    private static final int DETAIL_MAX_ROWS = 12;
    private static final int OK_TEXT = 0xFF2E7D32;
    private static final int MISSING_TEXT = 0xFFB02020;
    private static final int CRAFTABLE_TEXT = 0xFFB8741A;

    private final Font font;
    private final RequestCapableMenu menu;
    private final boolean sortable;
    private final Function<ItemStack, List<Component>> tooltipLines;
    private final Consumer<GuiEventListener> setFocus;
    private final Runnable relayout;

    private Tab tab = Tab.STORAGE;
    private Sort sort = Sort.NAME;
    private String query = "";
    private int amount = 1;
    private int rows = MIN_ROWS;
    private int scrollOffset;
    private int requestScroll;
    private boolean draggingScrollbar;
    @Nullable
    private ItemStack selected;

    private int left;
    private int top;

    private EditBox searchBox;
    private EditBox amountBox;
    private Button requestButton;
    /** The "are you sure" dialog shown over the panel after pressing Craft; null while closed. */
    @Nullable
    private ItemStack confirmStack;
    private int confirmAmount;
    private int confirmTypes;
    /** The crafting request whose recipe window is open over the panel; null while closed. */
    @Nullable
    private ItemStack detailStack;
    /** Set by screens that can craft by hand; clicking a missing ingredient in the recipe window hands it to this. */
    @Nullable
    private java.util.function.Predicate<ItemStack> craftByHand;
    private int detailWanted;
    private final List<AbstractWidget> gridWidgets = new ArrayList<>();
    private final List<AbstractWidget> requestWidgets = new ArrayList<>();

    private List<Entry> entries = List.of();
    private List<ItemStack> entriesInventory;
    private List<NetworkRecipe> entriesRecipes;
    private String entriesQuery;
    private Tab entriesTab;
    private Sort entriesSort;

    NetworkTerminalPanel(Font font, RequestCapableMenu menu, boolean sortable,
                         Function<ItemStack, List<Component>> tooltipLines, Consumer<GuiEventListener> setFocus,
                         Runnable relayout) {
        this.font = font;
        this.menu = menu;
        this.sortable = sortable;
        this.tooltipLines = tooltipLines;
        this.setFocus = setFocus;
        this.relayout = relayout;
    }

    /** Draws everything in the Logistics Tablet's glass style instead of the vanilla one. Call before {@link #init}. */
    NetworkTerminalPanel themed(boolean themed) {
        this.themed = themed;
        return this;
    }

    private int label() {
        return themed ? TabletTheme.TEXT : LABEL_COLOR;
    }

    private int grey() {
        return themed ? TabletTheme.DIM : GREY_TEXT;
    }

    private int ok() {
        return themed ? TabletTheme.EMERALD : OK_TEXT;
    }

    private int missing() {
        return themed ? TabletTheme.RED : MISSING_TEXT;
    }

    private int craftable() {
        return themed ? TabletTheme.AMBER : CRAFTABLE_TEXT;
    }

    private Button button(Component label, Button.OnPress press, int x, int y, int width, int height) {
        return themed ? new TabletButton(font, x, y, width, height, label, press)
                : Button.builder(label, press).bounds(x, y, width, height).build();
    }

    private EditBox editBox(int x, int y, int width, int height, Component label) {
        return themed ? new ThemedEditBox(font, x, y, width, height, label) : new EditBox(font, x, y, width, height, label);
    }

    private void cell(GuiGraphics graphics, int x, int y) {
        if (themed) {
            TabletTheme.cell(graphics, x + 1, y + 1);
        } else {
            TerminalPanel.slot(graphics, x, y);
        }
    }

    private void drawButton(GuiGraphics graphics, int x, int y, int width, int height, Component label, boolean hovered) {
        if (themed) {
            TabletTheme.button(graphics, font, x, y, width, height, label, hovered, true, false);
        } else {
            graphics.blitSprite(hovered ? BUTTON_HIGHLIGHTED_SPRITE : BUTTON_SPRITE, x, y, width, height);
            graphics.drawCenteredString(font, label, x + width / 2, y + (height - 8) / 2, 0xFFFFFFFF);
        }
    }

    private void drawDialog(GuiGraphics graphics, int x, int y, int width, int height) {
        if (themed) {
            TabletTheme.dialog(graphics, x, y, width, height);
        } else {
            VanillaPanel.panel(graphics, x, y, width, height);
        }
    }

    // ---- layout ----

    /**
     * How many grid rows a window of {@code windowHeight} gets: every row that fits (given the
     * {@code baseHeight} the rest of the window takes) while auto height is on, otherwise just
     * {@code minRows}.
     */
    static int rowsFor(int windowHeight, int margin, int baseHeight, int minRows) {
        if (!LogiCraftClientConfig.autoTerminalHeight()) {
            return minRows;
        }
        return Math.max(minRows, (windowHeight - 2 * margin - baseHeight) / CELL);
    }

    /** The y (panel-relative) of the line just below the grid: the selection line. */
    int groupTop() {
        return GRID_Y + rows * CELL + 4;
    }

    int amountRowY() {
        return groupTop() + 28;
    }

    /** The y (panel-relative) just below the Request row. */
    int controlsBottom() {
        return groupTop() + CONTROLS_END;
    }

    void init(int left, int top, int rows, Consumer<AbstractWidget> add) {
        this.left = left;
        this.top = top;
        this.rows = Math.max(MIN_ROWS, rows);
        gridWidgets.clear();
        requestWidgets.clear();

        int fitX = WIDTH - 8 - 18;
        TabButton fit = new TabButton(font, left + fitX, top + 4, 18, Component.literal("\u2195"),
                LogiCraftClientConfig::autoTerminalHeight, () -> {
                    LogiCraftClientConfig.setAutoTerminalHeight(!LogiCraftClientConfig.autoTerminalHeight());
                    relayout.run();
                });
        fit.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.network.fit_height_tooltip")));
        add.accept(fit.themed(themed));

        add.accept(new TabButton(font, left + 8, top + TAB_Y, 48,
                Component.translatable("gui.logicraft.request_pipe.tab_storage"), () -> tab == Tab.STORAGE, () -> selectTab(Tab.STORAGE)).themed(themed));
        add.accept(new TabButton(font, left + 58, top + TAB_Y, 52,
                Component.translatable("gui.logicraft.request_pipe.tab_crafting"), () -> tab == Tab.CRAFTING, () -> selectTab(Tab.CRAFTING)).themed(themed));
        add.accept(new TabButton(font, left + 112, top + TAB_Y, 56,
                Component.translatable("gui.logicraft.request_pipe.tab_requests"), () -> tab == Tab.REQUESTS, () -> selectTab(Tab.REQUESTS))
                .highlightWith(this::requestHighlight).themed(themed));

        searchBox = editBox(left + 8, top + SEARCH_Y, sortable ? SORT_X - 12 : 160, 14,
                Component.translatable("gui.logicraft.request_pipe.search"));
        searchBox.setMaxLength(50);
        searchBox.setHint(Component.translatable("gui.logicraft.request_pipe.search_hint"));
        searchBox.setValue(query);
        searchBox.setResponder(text -> {
            query = text.trim().toLowerCase();
            scrollOffset = 0;
        });
        add.accept(searchBox);
        gridWidgets.add(searchBox);

        if (sortable) {
            Button sortButton = button(sortLabel(), btn -> {
                        sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
                        btn.setMessage(sortLabel());
                        scrollOffset = 0;
                    }, left + SORT_X, top + SEARCH_Y, SORT_WIDTH, 14);
            sortButton.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.network.sort_tooltip")));
            add.accept(sortButton);
            gridWidgets.add(sortButton);
        }

        int presetsY = top + groupTop() + 11;
        for (int i = 0; i < PRESETS.length; i++) {
            int preset = PRESETS[i];
            TabButton button = new TabButton(font, left + 8 + i * 32, presetsY, 30,
                    Component.literal(Integer.toString(preset)), () -> amount == preset, () -> setAmount(preset));
            add.accept(button.themed(themed));
            gridWidgets.add(button);
        }

        int rowY = top + amountRowY();
        Button minus = button(Component.literal("-"), btn -> setAmount(amount - 1), left + 8, rowY, 14, 16);
        add.accept(minus);
        gridWidgets.add(minus);
        amountBox = editBox(left + 24, rowY, 34, 16, Component.translatable("gui.logicraft.request_pipe.quantity"));
        amountBox.setMaxLength(5);
        amountBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        amountBox.setValue(Integer.toString(amount));
        amountBox.setResponder(text -> amount = text.isEmpty() ? 0 : Integer.parseInt(text));
        add.accept(amountBox);
        gridWidgets.add(amountBox);
        Button plus = button(Component.literal("+"), btn -> setAmount(amount + 1), left + 60, rowY, 14, 16);
        add.accept(plus);
        gridWidgets.add(plus);
        requestButton = button(Component.translatable("gui.logicraft.request_pipe.request"), btn -> doRequest(), left + 78, rowY, 90, 16);
        add.accept(requestButton);
        gridWidgets.add(requestButton);

        Button clear = button(Component.translatable("gui.logicraft.request_pipe.requests_clear"),
                btn -> cancel(RequestCancelPacket.EVERYTHING), left + SORT_X, top + SEARCH_Y, SORT_WIDTH, 14);
        clear.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.request_pipe.requests_clear_tooltip")));
        add.accept(clear);
        requestWidgets.add(clear);

        applyTab();
    }

    private Component sortLabel() {
        return Component.translatable("gui.logicraft.network.sort_" + sort.name().toLowerCase());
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
        setFocus.accept(requests ? null : searchBox);
    }

    private void setAmount(int value) {
        amount = Math.max(1, Math.min(MAX_AMOUNT, value));
        amountBox.setValue(Integer.toString(amount));
    }

    private void cancel(long target) {
        BlockPos pipePos = menu.requestPipePos();
        if (pipePos != null) {
            PacketDistributor.sendToServer(new RequestCancelPacket(pipePos, target));
        }
    }

    // ---- data ----

    /** Call once per frame before drawing. */
    void update() {
        refreshEntries();
        requestButton.active = selected != null && amount > 0 && confirmStack == null;
        requestButton.setMessage(Component.translatable(tab == Tab.CRAFTING
                ? "gui.logicraft.request_pipe.craft" : "gui.logicraft.request_pipe.request"));
        scrollOffset = Math.min(scrollOffset, maxScroll());
    }

    private void refreshEntries() {
        List<ItemStack> inventory = menu.networkInventory();
        List<NetworkRecipe> recipes = menu.networkRecipes();
        if (inventory == entriesInventory && recipes == entriesRecipes && query.equals(entriesQuery) && tab == entriesTab
                && sort == entriesSort) {
            return;
        }
        entriesInventory = inventory;
        entriesRecipes = recipes;
        entriesQuery = query;
        entriesTab = tab;
        entriesSort = sort;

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
        }
        Comparator<Entry> byName = Comparator.comparing(e -> e.stack().getHoverName().getString(), String::compareToIgnoreCase);
        next.sort(switch (sort) {
            case MOD -> Comparator.comparing((Entry e) -> BuiltInRegistries.ITEM.getKey(e.stack().getItem()).getNamespace()).thenComparing(byName);
            case AMOUNT -> Comparator.comparingInt((Entry e) -> e.stack().getCount()).reversed().thenComparing(byName);
            default -> byName;
        });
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
                status = Component.translatable("gui.logicraft.request_pipe.status_returning");
            } else if (transit.progress() >= ARRIVING_PROGRESS) {
                status = Component.translatable("gui.logicraft.request_pipe.status_arriving");
            } else {
                status = Component.translatable("gui.logicraft.request_pipe.status_hops", transit.hopsDone(), transit.totalHops());
            }
            result.add(new RequestRow(transit.item(), transit.item().getCount(), transit.progress(), false, status, transit.id(),
                    grey(), null, List.of()));
        }
        for (PendingRequestInfo pending : menu.requestPending()) {
            Component status = Component.translatable(pending.crafting()
                    ? "gui.logicraft.request_pipe.status_crafting" : "gui.logicraft.request_pipe.status_waiting");
            int color = grey();
            CraftActivity activity = null;
            List<Component> hint = List.of();
            NetworkRecipe recipe = pending.crafting() ? recipeFor(pending.wanted()) : null;
            if (recipe != null) {
                activity = recipe.activity();
                String key = switch (activity) {
                    case WAITING_INGREDIENTS -> "waiting_ingredients";
                    case WAITING_POWER -> "waiting_power";
                    case OUTPUT_BLOCKED -> "output_blocked";
                    case IDLE -> "queued";
                    default -> null;
                };
                if (key != null) {
                    status = Component.translatable("gui.logicraft.request_pipe.craft_" + key);
                    hint = List.of(Component.translatable("gui.logicraft.request_pipe.craft_" + key + "_hint"));
                    if (activity == CraftActivity.WAITING_INGREDIENTS) {
                        List<Need> lacking = needs(recipe, pending.outstanding()).stream().filter(Need::missing).toList();
                        if (!lacking.isEmpty()) {
                            status = Component.translatable("gui.logicraft.request_pipe.craft_missing", lacking.get(0).stack().getHoverName());
                            List<Component> lines = new ArrayList<>(hint);
                            for (Need need : lacking) {
                                lines.add(Component.translatable("gui.logicraft.request_pipe.craft_missing_line",
                                        need.stack().getHoverName(), need.need() - need.have()).withStyle(ChatFormatting.RED));
                            }
                            hint = lines;
                        }
                    }
                    color = activity == CraftActivity.OUTPUT_BLOCKED ? missing() : activity.isStalled() ? craftable() : grey();
                }
            }
            if (pending.stale()) {
                color = missing();
                List<Component> lines = new ArrayList<>(hint);
                lines.add(0, Component.translatable("gui.logicraft.request_pipe.stale", pending.ageTicks() / 1200).withStyle(ChatFormatting.RED));
                hint = lines;
            }
            result.add(new RequestRow(pending.wanted(), pending.outstanding(), null, pending.crafting(), status,
                    RequestCancelPacket.PENDING_WANT, color, activity, hint));
        }
        // Crafting first, then deliveries, so what is still being made stays at the top.
        result.sort(Comparator.comparing((RequestRow row) -> !row.crafting() && row.progress() != null));
        return result;
    }

    private int requestHighlight() {
        if (menu.requestPending().stream().anyMatch(PendingRequestInfo::stale)) {
            return STALE_HIGHLIGHT;
        }
        return requestCount() > 0 ? BUSY_HIGHLIGHT : 0;
    }

    private int requestCount() {
        return menu.requestTransits().size() + menu.requestPending().size();
    }

    private int requestCapacity() {
        return Math.max(1, rows * CELL / REQUEST_ROW_HEIGHT);
    }

    private int maxRequestScroll(int total) {
        return Math.max(0, total - requestCapacity());
    }

    // ---- rendering ----

    /** Draws the grid (or the request rows) in screen coordinates; call from {@code renderBg}. */
    void renderBg(GuiGraphics graphics, int mouseX, int mouseY) {
        if (tab == Tab.REQUESTS) {
            renderRequests(graphics, mouseX, mouseY);
        } else {
            renderGrid(graphics, mouseX, mouseY);
        }
    }

    private void renderGrid(GuiGraphics graphics, int mouseX, int mouseY) {
        int gridX = left + GRID_X;
        int gridY = top + GRID_Y;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < COLS; col++) {
                int x = gridX + col * CELL;
                int y = gridY + row * CELL;
                cell(graphics, x - 1, y - 1);
                int index = (scrollOffset + row) * COLS + col;
                if (index >= entries.size()) {
                    continue;
                }
                ItemStack stack = entries.get(index).stack();
                graphics.renderItem(stack, x, y);
                if (tab == Tab.STORAGE) {
                    graphics.renderItemDecorations(font, stack, x, y, RequestCapableMenu.compactCountLabel(stack.getCount()));
                }
                if (selected != null && ItemStack.isSameItemSameComponents(stack, selected)) {
                    graphics.fill(x, y, x + 16, y + 16, SELECTED_TINT);
                } else if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    graphics.fill(x, y, x + 16, y + 16, HOVER_TINT);
                }
            }
        }
        if (themed) {
            TabletTheme.scrollbar(graphics, left + SCROLLBAR_X, gridY, rows * CELL, scrollOffset, maxScroll());
        } else {
            TerminalPanel.scrollbar(graphics, left + SCROLLBAR_X, gridY, rows * CELL, scrollOffset, maxScroll());
        }
        if (entries.isEmpty() && query.isEmpty()) {
            Component text = Component.translatable(tab == Tab.CRAFTING
                    ? "gui.logicraft.request_pipe.nothing_craftable" : "gui.logicraft.request_pipe.nothing_stored");
            graphics.drawString(font, fit(text.getString(), COLS * CELL), gridX + 2, gridY + 4, grey(), false);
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
            int y = top + GRID_Y + i * REQUEST_ROW_HEIGHT;
            if (row.crafting() && isOverRow(mouseX, mouseY, y)) {
                graphics.fill(left + 6, y - 2, left + CANCEL_X - 1, y + REQUEST_ROW_HEIGHT - 2, 0x30FFFFFF);
            }
            cell(graphics, left + 7, y - 1);
            graphics.renderItem(row.stack(), left + 8, y);
            if (row.crafting()) {
                TerminalPanel.craftingBadge(graphics, left + 16, y + 8);
            }
            graphics.drawString(font, fit(row.stack().getHoverName().getString() + " x" + row.count(), CANCEL_X - 28 - 2),
                    left + 28, y, label(), false);
            if (row.progress() != null) {
                TerminalPanel.progressBar(graphics, left + 28, y + 11, REQUEST_BAR_WIDTH, row.progress());
            } else if (row.activity() != null && row.activity().isStalled()) {
                TerminalPanel.stalledBar(graphics, left + 28, y + 11, REQUEST_BAR_WIDTH,
                        row.activity() == CraftActivity.OUTPUT_BLOCKED ? STALLED_BAR : WAITING_BAR);
            } else if (row.crafting()) {
                TerminalPanel.pendingBar(graphics, left + 28, y + 11, REQUEST_BAR_WIDTH, time, CRAFTING_BAR);
            } else {
                TerminalPanel.pendingBar(graphics, left + 28, y + 11, REQUEST_BAR_WIDTH, time, TerminalPanel.BAR_PENDING);
            }
            graphics.drawString(font, fit(row.status().getString(), CANCEL_X - REQUEST_STATUS_X - 2),
                    left + REQUEST_STATUS_X, y + 10, row.statusColor(), false);

            int cancelX = left + CANCEL_X;
            int cancelY = y + 1;
            boolean hovered = isOverCancel(mouseX, mouseY, cancelX, cancelY);
            drawButton(graphics, cancelX, cancelY, CANCEL_SIZE, CANCEL_SIZE, Component.literal("x"), hovered);
        }
    }

    private static boolean isOverCancel(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + CANCEL_SIZE && mouseY >= y && mouseY < y + CANCEL_SIZE;
    }

    /** The clickable part of a request row: everything but the cancel button. */
    private boolean isOverRow(double mouseX, double mouseY, int rowY) {
        return mouseX >= left + 6 && mouseX < left + CANCEL_X - 1 && mouseY >= rowY - 2 && mouseY < rowY + REQUEST_ROW_HEIGHT - 2;
    }

    private String fit(String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, maxWidth - font.width("...")) + "...";
    }

    /** Draws the text lines; call from {@code renderLabels} (panel-relative coordinates, the panel origin being the screen's). */
    void renderLabels(GuiGraphics graphics) {
        int groupTop = groupTop();
        if (tab == Tab.REQUESTS) {
            int count = requestCount();
            graphics.drawString(font, count == 0
                    ? Component.translatable("gui.logicraft.request_pipe.requests_none")
                    : Component.translatable("gui.logicraft.request_pipe.requests_count", count), 8, SEARCH_Y + 3, label(), false);
            boolean overflow = count > requestCapacity();
            graphics.drawString(font, Component.translatable(overflow
                    ? "gui.logicraft.request_pipe.requests_more" : "gui.logicraft.request_pipe.requests_hint"), 8, groupTop, grey(), false);
        } else {
            graphics.drawString(font, selectionLine(), 8, groupTop, selected == null ? grey() : label(), false);
        }
    }

    private String selectionLine() {
        if (selected == null) {
            return Component.translatable("gui.logicraft.request_pipe.none_selected").getString();
        }
        String name = selected.getHoverName().getString();
        Component line;
        if (tab == Tab.CRAFTING) {
            line = Component.translatable("gui.logicraft.request_pipe.craftable", name);
        } else {
            int available = 0;
            for (ItemStack stack : menu.networkInventory()) {
                if (ItemStack.isSameItemSameComponents(stack, selected)) {
                    available = stack.getCount();
                    break;
                }
            }
            line = Component.translatable("gui.logicraft.request_pipe.available", name, RequestCapableMenu.countLabel(available));
        }
        return fit(line.getString(), 160);
    }

    /** Draws the tooltip for whatever the mouse is over; returns false when there is none, so the screen can draw its own. */
    boolean renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (confirmStack != null) {
            renderConfirmDialog(graphics, mouseX, mouseY);
            return true;
        }
        if (detailStack != null) {
            renderDetailDialog(graphics, mouseX, mouseY);
            return true;
        }
        if (tab == Tab.REQUESTS) {
            List<RequestRow> rowsData = requestRows();
            for (int i = 0; i < requestCapacity() && requestScroll + i < rowsData.size(); i++) {
                int y = top + GRID_Y + i * REQUEST_ROW_HEIGHT;
                if (isOverCancel(mouseX, mouseY, left + CANCEL_X, y + 1)) {
                    graphics.renderTooltip(font, Component.translatable("gui.logicraft.request_pipe.requests_cancel"), mouseX, mouseY);
                    return true;
                }
                RequestRow hoveredRow = rowsData.get(requestScroll + i);
                if ((hoveredRow.crafting() || !hoveredRow.hint().isEmpty()) && isOverRow(mouseX, mouseY, y)) {
                    List<Component> lines = new ArrayList<>(hoveredRow.hint());
                    if (hoveredRow.crafting()) {
                        lines.add(Component.translatable("gui.logicraft.request_pipe.requests_recipe").withStyle(ChatFormatting.GRAY));
                    }
                    graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                    return true;
                }
            }
            return false;
        }
        Entry hovered = entryAt(mouseX, mouseY);
        if (hovered == null) {
            return false;
        }
        List<Component> lines = new ArrayList<>(tooltipLines.apply(hovered.stack()));
        if (tab == Tab.STORAGE && hovered.stack().getCount() >= 1000) {
            lines.add(Component.translatable("gui.logicraft.request_pipe.exact_count", String.format("%,d", hovered.stack().getCount())).withStyle(ChatFormatting.GRAY));
        }
        if (hovered.ingredients() != null && !hovered.ingredients().isEmpty()) {
            lines.add(Component.translatable("gui.logicraft.request_pipe.ingredients").withStyle(ChatFormatting.GRAY));
            List<ItemStack> seen = new ArrayList<>();
            for (ItemStack ingredient : hovered.ingredients()) {
                if (seen.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, ingredient))) {
                    seen.add(ingredient);
                    lines.add(Component.literal(" ").append(ingredient.getHoverName()).withStyle(ChatFormatting.GRAY));
                }
            }
        }
        graphics.renderTooltip(font, lines, hovered.stack().getTooltipImage(), mouseX, mouseY);
        return true;
    }

    // ---- input ----

    @Nullable
    private Entry entryAt(double mouseX, double mouseY) {
        if (tab == Tab.REQUESTS) {
            return null;
        }
        double relX = mouseX - left - GRID_X;
        double relY = mouseY - top - GRID_Y;
        if (relX < 0 || relY < 0 || relX >= COLS * CELL || relY >= rows * CELL) {
            return null;
        }
        int index = (scrollOffset + (int) (relY / CELL)) * COLS + (int) (relX / CELL);
        return index < entries.size() ? entries.get(index) : null;
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        return mouseX >= left + SCROLLBAR_X && mouseX < left + SCROLLBAR_X + TerminalPanel.SCROLLBAR_WIDTH
                && mouseY >= top + GRID_Y && mouseY < top + GRID_Y + rows * CELL;
    }

    /**
     * Hit-tests the grid, the scrollbar and the cancel buttons. Must run before the screen's
     * {@code super.mouseClicked}, which always reports a click as handled once its own slot
     * handling has run.
     */
    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (confirmStack != null) {
            if (button == 0) {
                if (isOverDialogButton(mouseX, mouseY, true)) {
                    confirmCraft();
                } else if (isOverDialogButton(mouseX, mouseY, false)) {
                    closeConfirm();
                }
            }
            return true;
        }
        if (detailStack != null) {
            if (button == 0 && isOverDetailClose(mouseX, mouseY)) {
                closeDetail();
            } else if (button == 0) {
                ItemStack missingStack = missingNeedAt(mouseX, mouseY);
                if (missingStack != null && craftByHand.test(missingStack)) {
                    closeDetail();
                }
            }
            return true;
        }
        if (button == 1) {
            for (EditBox box : new EditBox[]{searchBox, amountBox}) {
                if (box != null && box.visible && box.active && box.isMouseOver(mouseX, mouseY)) {
                    box.setValue("");
                    return true;
                }
            }
        }
        if (button != 0) {
            return false;
        }
        if (tab == Tab.REQUESTS) {
            List<RequestRow> rowsData = requestRows();
            for (int i = 0; i < requestCapacity() && requestScroll + i < rowsData.size(); i++) {
                int y = top + GRID_Y + i * REQUEST_ROW_HEIGHT;
                if (isOverCancel(mouseX, mouseY, left + CANCEL_X, y + 1)) {
                    cancel(rowsData.get(requestScroll + i).cancelTarget());
                    return true;
                }
                RequestRow row = rowsData.get(requestScroll + i);
                if (row.crafting() && isOverRow(mouseX, mouseY, y)) {
                    detailStack = row.stack().copyWithCount(1);
                    detailWanted = row.count();
                    setFocus.accept(null);
                    return true;
                }
            }
            return false;
        }
        Entry entry = entryAt(mouseX, mouseY);
        if (entry != null) {
            selected = entry.stack().copy();
            return true;
        }
        if (isOverScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollOffset = TerminalPanel.scrollOffsetAt(mouseY, top + GRID_Y, rows * CELL, maxScroll());
            return true;
        }
        return false;
    }

    boolean mouseDragged(double mouseY) {
        if (!draggingScrollbar) {
            return false;
        }
        scrollOffset = TerminalPanel.scrollOffsetAt(mouseY, top + GRID_Y, rows * CELL, maxScroll());
        return true;
    }

    void mouseReleased() {
        draggingScrollbar = false;
    }

    /** True if the wheel moved the panel's list, i.e. the mouse was over the panel's own column. */
    boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (confirmStack != null || detailStack != null) {
            return true;
        }
        if (mouseX < left || mouseX >= left + WIDTH || mouseY < top || mouseY >= top + controlsBottom()) {
            return false;
        }
        int step = (int) -Math.signum(scrollY);
        if (tab == Tab.REQUESTS) {
            requestScroll = Math.max(0, Math.min(maxRequestScroll(requestCount()), requestScroll + step));
        } else {
            scrollOffset = Math.max(0, Math.min(maxScroll(), scrollOffset + step));
        }
        return true;
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (confirmStack != null) {
            if (keyCode == 257 || keyCode == 335) {
                confirmCraft();
            } else if (keyCode == 256) {
                closeConfirm();
            }
            return true;
        }
        if (detailStack != null) {
            if (keyCode == 256 || keyCode == 257 || keyCode == 335) {
                closeDetail();
            }
            return true;
        }
        if ((keyCode == 257 || keyCode == 335) && amountBox.isFocused()) {
            doRequest();
            return true;
        }
        // A focused text box must keep every key except Escape, or the inventory key (E) closes the screen.
        for (EditBox box : new EditBox[]{searchBox, amountBox}) {
            if (box != null && box.isFocused() && keyCode != 256) {
                return box.keyPressed(keyCode, scanCode, modifiers) || box.canConsumeInput();
            }
        }
        return false;
    }

    private void doRequest() {
        if (selected == null || amount <= 0 || menu.requestPipePos() == null) {
            return;
        }
        if (tab == Tab.CRAFTING) {
            confirmStack = selected.copy();
            confirmAmount = amount;
            confirmTypes = ingredientTypes(selected);
            setFocus.accept(null);
            return;
        }
        sendRequest(selected, amount);
    }

    /** How many different items the recipe for {@code result} uses. */
    private int ingredientTypes(ItemStack result) {
        for (NetworkRecipe recipe : menu.networkRecipes()) {
            if (ItemStack.isSameItemSameComponents(recipe.result(), result)) {
                List<ItemStack> distinct = new ArrayList<>();
                for (ItemStack ingredient : recipe.ingredients()) {
                    if (!ingredient.isEmpty() && distinct.stream().noneMatch(other -> ItemStack.isSameItemSameComponents(other, ingredient))) {
                        distinct.add(ingredient);
                    }
                }
                return distinct.size();
            }
        }
        return 0;
    }

    private void confirmCraft() {
        if (confirmStack != null) {
            sendRequest(confirmStack, confirmAmount);
        }
        closeConfirm();
    }

    private void closeConfirm() {
        confirmStack = null;
        if (tab != Tab.REQUESTS) {
            setFocus.accept(searchBox);
        }
    }

    private void closeDetail() {
        detailStack = null;
    }

    @Nullable
    private NetworkRecipe recipeFor(ItemStack result) {
        for (NetworkRecipe recipe : menu.networkRecipes()) {
            if (ItemStack.isSameItemSameComponents(recipe.result(), result)) {
                return recipe;
            }
        }
        return null;
    }

    /** What the crafts still to do need of each ingredient, against what the network holds right now. */
    private List<Need> needs(@Nullable NetworkRecipe recipe) {
        return needs(recipe, detailWanted);
    }

    private List<Need> needs(@Nullable NetworkRecipe recipe, int wanted) {
        List<Need> result = new ArrayList<>();
        if (recipe == null) {
            return result;
        }
        int crafts = (wanted + Math.max(1, recipe.result().getCount()) - 1) / Math.max(1, recipe.result().getCount());
        for (ItemStack ingredient : recipe.ingredients()) {
            if (ingredient.isEmpty()) {
                continue;
            }
            int have = 0;
            for (ItemStack stock : menu.networkInventory()) {
                if (ItemStack.isSameItemSameComponents(stock, ingredient)) {
                    have = stock.getCount();
                    break;
                }
            }
            boolean craftable = menu.networkRecipes().stream().anyMatch(other -> ItemStack.isSameItemSameComponents(other.result(), ingredient));
            result.add(new Need(ingredient, ingredient.getCount() * crafts, have, craftable));
        }
        return result;
    }

    /**
     * The needs plus, under every short ingredient the network can craft, what that craft needs in turn, so a
     * missing raw item shows up under the chain it holds up. Stock is handed out once down the tree, so an
     * item shared by several recipes isn't counted as available to each of them.
     */
    private List<Need> needTree(@Nullable NetworkRecipe recipe) {
        List<Need> top = needs(recipe);
        List<Need> rows = new ArrayList<>();
        java.util.Map<net.minecraft.world.item.Item, Integer> pool = new java.util.HashMap<>();
        for (ItemStack stock : menu.networkInventory()) {
            pool.merge(stock.getItem(), stock.getCount(), Integer::sum);
        }
        for (Need need : top) {
            pool.merge(need.stack().getItem(), -Math.min(pool.getOrDefault(need.stack().getItem(), 0), need.need()), Integer::sum);
        }
        java.util.Set<net.minecraft.world.item.Item> path = new java.util.HashSet<>();
        if (recipe != null) {
            path.add(recipe.result().getItem());
        }
        for (Need need : top) {
            rows.add(need);
            if (need.missing() && need.craftable()) {
                expandNeed(need, pool, rows, path);
            }
        }
        return rows;
    }

    private void expandNeed(Need parent, java.util.Map<net.minecraft.world.item.Item, Integer> pool, List<Need> rows,
                            java.util.Set<net.minecraft.world.item.Item> path) {
        NetworkRecipe sub = recipeFor(parent.stack());
        if (sub == null || parent.depth() >= DETAIL_MAX_DEPTH || rows.size() >= DETAIL_MAX_ROWS || !path.add(parent.stack().getItem())) {
            return;
        }
        int crafts = (parent.need() - parent.have() + Math.max(1, sub.result().getCount()) - 1) / Math.max(1, sub.result().getCount());
        for (ItemStack ingredient : sub.ingredients()) {
            if (ingredient.isEmpty() || rows.size() >= DETAIL_MAX_ROWS) {
                continue;
            }
            int available = pool.getOrDefault(ingredient.getItem(), 0);
            int required = ingredient.getCount() * crafts;
            pool.merge(ingredient.getItem(), -Math.min(available, required), Integer::sum);
            boolean craftable = menu.networkRecipes().stream().anyMatch(other -> ItemStack.isSameItemSameComponents(other.result(), ingredient));
            Need child = new Need(ingredient, required, available, craftable, parent.depth() + 1);
            rows.add(child);
            if (child.missing() && craftable) {
                expandNeed(child, pool, rows, path);
            }
        }
        path.remove(parent.stack().getItem());
    }

    private int detailHeight() {
        List<Need> needs = needTree(recipeFor(detailStack));
        boolean note = needs.stream().anyMatch(need -> need.missing() && need.craftable());
        return DETAIL_HEADER + Math.max(1, needs.size()) * DETAIL_ROW + (note ? DETAIL_NOTE : 0) + DETAIL_FOOTER;
    }

    private int detailTop(int height) {
        int guiHeight = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return Math.max(4, (guiHeight - height) / 2);
    }

    void setCraftByHand(java.util.function.Predicate<ItemStack> craftByHand) {
        this.craftByHand = craftByHand;
    }

    /** The missing ingredient line under the mouse in the recipe window, or null. */
    @Nullable
    private ItemStack missingNeedAt(double mouseX, double mouseY) {
        if (craftByHand == null || detailStack == null) {
            return null;
        }
        int x = dialogLeft();
        int rowY = detailTop(detailHeight()) + DETAIL_HEADER;
        for (Need need : needTree(recipeFor(detailStack))) {
            if (need.missing() && mouseX >= x + 4 && mouseX < x + DIALOG_WIDTH - 4 && mouseY >= rowY && mouseY < rowY + DETAIL_ROW) {
                return need.stack();
            }
            rowY += DETAIL_ROW;
        }
        return null;
    }

    private boolean isOverDetailClose(double mouseX, double mouseY) {
        int height = detailHeight();
        int x = dialogLeft() + (DIALOG_WIDTH - DIALOG_BUTTON_WIDTH) / 2;
        int y = detailTop(height) + height - DETAIL_FOOTER + 6;
        return mouseX >= x && mouseX < x + DIALOG_BUTTON_WIDTH && mouseY >= y && mouseY < y + DIALOG_BUTTON_HEIGHT;
    }

    private void renderDetailDialog(GuiGraphics graphics, int mouseX, int mouseY) {
        NetworkRecipe recipe = recipeFor(detailStack);
        List<Need> needs = needTree(recipe);
        boolean note = needs.stream().anyMatch(need -> need.missing() && need.craftable());
        int height = detailHeight();
        int x = dialogLeft();
        int y = detailTop(height);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xA0000000);
        drawDialog(graphics, x, y, DIALOG_WIDTH, height);

        graphics.renderItem(detailStack, x + 8, y + 8);
        Component title = Component.translatable("gui.logicraft.request_pipe.detail_title", detailWanted, detailStack.getHoverName());
        graphics.drawString(font, fit(title.getString(), DIALOG_WIDTH - 36), x + 28, y + 8, label(), false);
        long missing = needs.stream().filter(need -> need.depth() == 0 && need.missing()).count();
        Component summary;
        int summaryColor;
        if (recipe == null) {
            summary = Component.translatable("gui.logicraft.request_pipe.detail_unknown");
            summaryColor = grey();
        } else if (missing == 0) {
            summary = Component.translatable("gui.logicraft.request_pipe.detail_all_there");
            summaryColor = ok();
        } else {
            summary = Component.translatable("gui.logicraft.request_pipe.detail_missing", missing);
            summaryColor = missing();
        }
        graphics.drawString(font, fit(summary.getString(), DIALOG_WIDTH - 36), x + 28, y + 20, summaryColor, false);

        int rowY = y + DETAIL_HEADER;
        for (Need need : needs) {
            if (need.missing() && craftByHand != null && need.stack().equals(missingNeedAt(mouseX, mouseY))) {
                graphics.fill(x + 4, rowY - 1, x + DIALOG_WIDTH - 4, rowY + DETAIL_ROW - 1, 0x40FFFFFF);
            }
            int indent = need.depth() * 8;
            if (need.depth() > 0) {
                graphics.drawString(font, "\u2514", x + 8 + indent - 7, rowY + 4, grey(), false);
            }
            graphics.renderItem(need.stack(), x + 8 + indent, rowY);
            int color = !need.missing() ? ok() : need.craftable() ? craftable() : missing();
            String amounts = RequestCapableMenu.compactCountLabel(need.have()) + "/" + RequestCapableMenu.compactCountLabel(need.need());
            int amountsWidth = font.width(amounts);
            graphics.drawString(font, fit(need.stack().getHoverName().getString(), DIALOG_WIDTH - 36 - indent - amountsWidth - 4),
                    x + 28 + indent, rowY + 4, label(), false);
            graphics.drawString(font, amounts, x + DIALOG_WIDTH - 8 - amountsWidth, rowY + 4, color, false);
            rowY += DETAIL_ROW;
        }
        if (needs.isEmpty()) {
            rowY += DETAIL_ROW;
        }
        if (craftByHand != null && missing > 0) {
            graphics.drawString(font, fit(Component.translatable("gui.logicraft.request_pipe.detail_click_to_craft").getString(), DIALOG_WIDTH - 16),
                    x + 8, rowY + (note ? DETAIL_NOTE : 0) - 2, grey(), false);
        }
        if (note) {
            graphics.drawString(font, fit(Component.translatable("gui.logicraft.request_pipe.detail_craftable").getString(), DIALOG_WIDTH - 16),
                    x + 8, rowY, craftable(), false);
        }

        int buttonX = x + (DIALOG_WIDTH - DIALOG_BUTTON_WIDTH) / 2;
        int buttonY = y + height - DETAIL_FOOTER + 6;
        drawButton(graphics, buttonX, buttonY, DIALOG_BUTTON_WIDTH, DIALOG_BUTTON_HEIGHT,
                Component.translatable("gui.logicraft.request_pipe.detail_close"), isOverDetailClose(mouseX, mouseY));
        graphics.pose().popPose();
    }

    private int dialogLeft() {
        return left + DIALOG_X;
    }

    private int dialogTop() {
        return top + DIALOG_Y;
    }

    private int dialogButtonX(boolean confirm) {
        int gap = DIALOG_WIDTH - 2 * DIALOG_BUTTON_WIDTH;
        return dialogLeft() + (confirm ? gap / 3 : DIALOG_WIDTH - DIALOG_BUTTON_WIDTH - gap / 3);
    }

    private boolean isOverDialogButton(double mouseX, double mouseY, boolean confirm) {
        int x = dialogButtonX(confirm);
        int y = dialogTop() + DIALOG_BUTTON_Y;
        return mouseX >= x && mouseX < x + DIALOG_BUTTON_WIDTH && mouseY >= y && mouseY < y + DIALOG_BUTTON_HEIGHT;
    }

    private void renderConfirmDialog(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xA0000000);
        drawDialog(graphics, dialogLeft(), dialogTop(), DIALOG_WIDTH, DIALOG_HEIGHT);
        int x = dialogLeft() + 8;
        int y = dialogTop() + 8;
        graphics.renderItem(confirmStack, x, y);
        Component title = Component.translatable("gui.logicraft.request_pipe.confirm_title", confirmAmount, confirmStack.getHoverName());
        graphics.drawString(font, fit(title.getString(), DIALOG_WIDTH - 36), x + 22, y + 4, label(), false);
        Component types = Component.translatable(confirmTypes == 1
                ? "gui.logicraft.request_pipe.confirm_types_one" : "gui.logicraft.request_pipe.confirm_types", confirmTypes);
        graphics.drawString(font, fit(types.getString(), DIALOG_WIDTH - 16), x, y + 24, label(), false);
        for (boolean confirm : new boolean[]{true, false}) {
            int buttonX = dialogButtonX(confirm);
            int buttonY = dialogTop() + DIALOG_BUTTON_Y;
            drawButton(graphics, buttonX, buttonY, DIALOG_BUTTON_WIDTH, DIALOG_BUTTON_HEIGHT, Component.translatable(confirm
                    ? "gui.logicraft.request_pipe.confirm_yes" : "gui.logicraft.request_pipe.confirm_no"), isOverDialogButton(mouseX, mouseY, confirm));
        }
        graphics.pose().popPose();
    }

    private void sendRequest(ItemStack stack, int count) {
        BlockPos pipePos = menu.requestPipePos();
        if (pipePos == null) {
            return;
        }
        PacketDistributor.sendToServer(new RequestPacket(pipePos, stack, count));
    }
}
