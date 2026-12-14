package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.blockentity.fabricator.FabricatorCraftStatus;
import net.okkara.logicraft.menu.AbstractFabricatorMenu;
import net.okkara.logicraft.network.SelectFabricatorRecipePacket;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.recipe.FabricatorIngredient;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared chrome for both Fabricators: a scrollable build-list on the left (click an entry to pick
 * what to build — see {@code SelectFabricatorRecipePacket}), the 3-slot grid plus output on the
 * right (positions come from the menu, since the Pipe Fabricator lays them out horizontally and
 * the Module Fabricator vertically), and a translucent "ghost" icon in every grid slot still
 * missing one of the selected recipe's ingredients, so a player never has to leave this screen to
 * look the recipe up in JEI.
 */
public abstract class AbstractFabricatorScreen<R extends AbstractFabricatorRecipe, M extends AbstractFabricatorMenu<R>>
        extends AbstractContainerScreen<M> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int LIST_BG = 0xFF2A2A2A;
    private static final int ROW_HOVER = 0xFF3A3A3A;
    private static final int ROW_SELECTED = 0xFF4A6A3A;
    /** Dims the ghost icon just enough to read as a placeholder, not a real item — kept light so the item itself stays easy to identify. */
    private static final int GHOST_OVERLAY = 0x40000000;
    private static final int GAUGE_BG = 0xFF2A2A2A;
    private static final int GAUGE_BORDER = 0xFF8B8B8B;
    private static final int GAUGE_READY = 0xFF3A8B3A;
    private static final int GAUGE_NOT_READY = 0xFFB3401E;
    private static final int PROGRESS_FILL = 0xFFE0902A;
    private static final int COLOR_OK = 0xFF55DD55;
    private static final int COLOR_WAIT = 0xFFFFC040;
    private static final int COLOR_STOP = 0xFFFF5555;
    private static final int COLOR_IDLE = 0xFFA0A0A0;
    private static final int COLOR_WORK = 0xFFE0902A;
    private static final int MISSING_BACKGROUND = 0x80C03030;

    private static final int INFO_Y = 138;
    private static final int INFO_HEIGHT = 24;
    private static final int INFO_TEXT_WIDTH = 118;
    private static final int INFO_ICON_X = 134;
    private static final int INFO_ICON_PITCH = 20;

    private static final int LIST_X = 8;
    private static final int LIST_Y = 20;
    private static final int LIST_WIDTH = 86;
    private static final int ROW_HEIGHT = 16;
    private static final int VISIBLE_ROWS = 6;
    private static final int STATUS_X = 100;
    private static final int STATUS_Y = 107;
    private static final int GAUGE_Y = STATUS_Y + 20;
    private static final int GAUGE_WIDTH = 92;
    private static final int GAUGE_HEIGHT = 8;

    private int scrollOffset;
    private Button craftButton;
    private FabricatorCraftStatus shownStatus;

    protected AbstractFabricatorScreen(M menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 200;
        this.imageHeight = 260;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 164;
        craftButton = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.fabricator.create"),
                        button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, AbstractFabricatorMenu.CRAFT_BUTTON_ID))
                .bounds(leftPos + craftButtonX(), topPos + craftButtonY(), craftButtonWidth(), 20)
                .build());
        shownStatus = null;
        updateCraftButton();
    }

    /** Where the Create button sits inside the panel — the two Fabricators have free space in different places. */
    protected abstract int craftButtonX();

    protected abstract int craftButtonY();

    protected abstract int craftButtonWidth();

    @Override
    protected void containerTick() {
        super.containerTick();
        updateCraftButton();
    }

    /** Enables Create only when the selected item can be built right now; otherwise a tooltip says what's missing. */
    private void updateCraftButton() {
        FabricatorCraftStatus status = menu.craftStatus();
        if (status == shownStatus) {
            return;
        }
        shownStatus = status;
        craftButton.active = status == FabricatorCraftStatus.READY;
        craftButton.setMessage(Component.translatable(status == FabricatorCraftStatus.BUSY
                ? "gui.logicraft.fabricator.assembling" : "gui.logicraft.fabricator.create"));
        boolean hasHint = status != FabricatorCraftStatus.READY && status != FabricatorCraftStatus.BUSY;
        craftButton.setTooltip(hasHint
                ? Tooltip.create(Component.translatable("gui.logicraft.fabricator.status." + status.name().toLowerCase(Locale.ROOT)))
                : null);
    }

    /** A thin bar under the Create button that fills while the machine assembles. */
    private void renderCraftProgress(GuiGraphics graphics, float partialTick) {
        float progress = menu.craftProgress(partialTick);
        if (progress < 0F) {
            return;
        }
        int x = leftPos + craftButtonX();
        int y = topPos + craftButtonY() + 24;
        int width = craftButtonWidth();
        graphics.fill(x, y, x + width, y + 6, GAUGE_BG);
        graphics.fill(x, y, x + (int) (width * progress), y + 6, PROGRESS_FILL);
        graphics.fill(x, y, x + width, y + 1, GAUGE_BORDER);
        graphics.fill(x, y + 5, x + width, y + 6, GAUGE_BORDER);
        graphics.fill(x, y, x + 1, y + 6, GAUGE_BORDER);
        graphics.fill(x + width - 1, y, x + width, y + 6, GAUGE_BORDER);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            drawSlotCell(graphics, leftPos + slot.x, topPos + slot.y);
        }
        renderCraftAreaDecorations(graphics);
    }

    /** Arrow(s) between the grid and the output slot — drawn differently depending on grid orientation. */
    protected abstract void renderCraftAreaDecorations(GuiGraphics graphics);

    protected void drawSlotCell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
        graphics.fill(x, y, x + 16, y + 16, 0xFF373737);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderBuildList(graphics, mouseX, mouseY);
        renderGhosts(graphics, mouseX, mouseY);
        renderStatus(graphics);
        renderCraftProgress(graphics, partialTick);
        renderStateBox(graphics, mouseX, mouseY, partialTick);
    }

    /**
     * The wide box under the machine that says, in words, what it is doing — working, waiting for
     * something (and what), idle, or stopped — with the ingredients still missing drawn as red-backed
     * icons beside it. A stopped machine is red, a waiting one yellow, so the two are never confused.
     */
    private void renderStateBox(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = leftPos + 6;
        int y = topPos + INFO_Y;
        int right = leftPos + imageWidth - 6;
        graphics.fill(x, y, right, y + INFO_HEIGHT, LIST_BG);
        graphics.fill(x, y, right, y + 1, PANEL_BORDER);
        graphics.fill(x, y + INFO_HEIGHT - 1, right, y + INFO_HEIGHT, PANEL_BORDER);
        graphics.fill(x, y, x + 1, y + INFO_HEIGHT, PANEL_BORDER);
        graphics.fill(right - 1, y, right, y + INFO_HEIGHT, PANEL_BORDER);

        R recipe = menu.selectedRecipe();
        FabricatorCraftStatus status = menu.craftStatus();
        int ordered = menu.orderedUnits();
        Component order = ordered > 0 ? Component.translatable("gui.logicraft.fabricator.state.order", ordered) : Component.empty();
        Component headline;
        Component detail = order;
        int color;
        switch (status) {
            case NO_RECIPE -> {
                headline = Component.translatable("gui.logicraft.fabricator.state.idle");
                detail = Component.translatable("gui.logicraft.fabricator.status.no_recipe");
                color = COLOR_IDLE;
            }
            case BUSY -> {
                headline = Component.translatable("gui.logicraft.fabricator.state.busy", Math.round(Math.max(0F, menu.craftProgress(partialTick)) * 100));
                color = COLOR_WORK;
            }
            case MISSING_INGREDIENTS -> {
                boolean waiting = ordered > 0;
                headline = Component.translatable(waiting ? "gui.logicraft.fabricator.state.waiting_ingredients" : "gui.logicraft.fabricator.state.idle_ingredients");
                detail = waiting ? order : Component.translatable("gui.logicraft.fabricator.state.no_order");
                color = waiting ? COLOR_WAIT : COLOR_IDLE;
            }
            case NOT_ENOUGH_ENERGY -> {
                headline = Component.translatable("gui.logicraft.fabricator.state.waiting_power");
                detail = Component.translatable("gui.logicraft.fabricator.state.power", menu.bufferedEnergy(), recipe == null ? 0 : recipe.rfCost());
                color = COLOR_WAIT;
            }
            case OUTPUT_BLOCKED -> {
                headline = Component.translatable("gui.logicraft.fabricator.state.output_blocked");
                detail = Component.translatable("gui.logicraft.fabricator.status.output_blocked");
                color = COLOR_STOP;
            }
            default -> {
                headline = Component.translatable(ordered > 0 ? "gui.logicraft.fabricator.state.starting" : "gui.logicraft.fabricator.state.ready");
                detail = ordered > 0 ? order : Component.translatable("gui.logicraft.fabricator.state.press_create");
                color = COLOR_OK;
            }
        }
        graphics.drawString(font, font.plainSubstrByWidth(headline.getString(), INFO_TEXT_WIDTH), x + 4, y + 4, color, false);
        graphics.drawString(font, font.plainSubstrByWidth(detail.getString(), INFO_TEXT_WIDTH), x + 4, y + 14, COLOR_IDLE, false);

        if (status != FabricatorCraftStatus.MISSING_INGREDIENTS) {
            return;
        }
        int iconX = leftPos + INFO_ICON_X;
        int iconY = y + (INFO_HEIGHT - 16) / 2;
        List<Component> tooltip = null;
        for (Map.Entry<Item, Integer> missing : menu.missingIngredients().entrySet()) {
            ItemStack stack = new ItemStack(missing.getKey(), missing.getValue());
            graphics.fill(iconX - 1, iconY - 1, iconX + 17, iconY + 17, MISSING_BACKGROUND);
            graphics.renderItem(stack, iconX, iconY);
            graphics.renderItemDecorations(font, stack, iconX, iconY, String.valueOf(missing.getValue()));
            if (mouseX >= iconX && mouseX < iconX + 16 && mouseY >= iconY && mouseY < iconY + 16) {
                tooltip = List.of(stack.getHoverName(), Component.translatable("gui.logicraft.fabricator.state.missing", missing.getValue())
                        .withStyle(net.minecraft.ChatFormatting.RED));
            }
            iconX += INFO_ICON_PITCH;
        }
        if (tooltip != null) {
            graphics.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    private void renderBuildList(GuiGraphics graphics, int mouseX, int mouseY) {
        List<RecipeHolder<R>> recipes = menu.availableRecipes();
        int maxScroll = Math.max(0, recipes.size() - VISIBLE_ROWS);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }

        int x = leftPos + LIST_X;
        int y = topPos + LIST_Y;
        graphics.fill(x - 2, y - 2, x + LIST_WIDTH + 2, y + VISIBLE_ROWS * ROW_HEIGHT + 2, LIST_BG);

        R selected = menu.selectedRecipe();
        RecipeHolder<R> hovered = null;
        int maxTextWidth = LIST_WIDTH - 18;
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int index = scrollOffset + row;
            if (index >= recipes.size()) {
                break;
            }
            RecipeHolder<R> holder = recipes.get(index);
            int rowY = y + row * ROW_HEIGHT;
            boolean rowHover = mouseX >= x && mouseX < x + LIST_WIDTH && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
            if (selected == holder.value()) {
                graphics.fill(x, rowY, x + LIST_WIDTH, rowY + ROW_HEIGHT, ROW_SELECTED);
            } else if (rowHover) {
                graphics.fill(x, rowY, x + LIST_WIDTH, rowY + ROW_HEIGHT, ROW_HOVER);
            }
            ItemStack icon = holder.value().rawResult();
            graphics.renderItem(icon, x, rowY);
            String name = font.plainSubstrByWidth(icon.getHoverName().getString(), maxTextWidth);
            graphics.drawString(font, name, x + 18, rowY + 4, 0xE0E0E0, false);
            if (rowHover) {
                hovered = holder;
            }
        }

        if (hovered != null) {
            graphics.renderTooltip(font, hovered.value().rawResult(), mouseX, mouseY);
        }
    }

    /**
     * Greedily assigns each still-unmet {@link FabricatorIngredient} of the selected recipe to the
     * next empty grid slot, in declaration order — simple, and exact for every recipe this mod
     * ships, since none needs more distinct ingredients than the grid has slots.
     */
    private void renderGhosts(GuiGraphics graphics, int mouseX, int mouseY) {
        R recipe = menu.selectedRecipe();
        if (recipe == null) {
            return;
        }
        List<Slot> gridSlots = menu.slots.subList(0, AbstractFabricatorMenu.GRID_SLOT_COUNT);
        List<FabricatorIngredient> pending = new ArrayList<>(recipe.fabricatorIngredients());
        for (Slot slot : gridSlots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            for (int i = 0; i < pending.size(); i++) {
                if (pending.get(i).matches(stack)) {
                    pending.remove(i);
                    break;
                }
            }
        }
        ItemStack hovered = null;
        int pendingIndex = 0;
        for (Slot slot : gridSlots) {
            if (pendingIndex >= pending.size()) {
                break;
            }
            if (!slot.hasItem()) {
                int x = leftPos + slot.x;
                int y = topPos + slot.y;
                ItemStack display = renderGhostIcon(graphics, x, y, pending.get(pendingIndex++));
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    hovered = display;
                }
            }
        }
        if (hovered != null) {
            graphics.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }

    private ItemStack renderGhostIcon(GuiGraphics graphics, int x, int y, FabricatorIngredient requirement) {
        ItemStack[] options = requirement.ingredient().getItems();
        if (options.length == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack display = options[0].copy();
        display.setCount(requirement.count());
        graphics.renderItem(display, x, y);
        graphics.fill(x, y, x + 16, y + 16, GHOST_OVERLAY);
        if (requirement.count() > 1) {
            graphics.renderItemDecorations(font, display, x, y, String.valueOf(requirement.count()));
        }
        return display;
    }

    private void renderStatus(GuiGraphics graphics) {
        R recipe = menu.selectedRecipe();
        int x = leftPos + STATUS_X;
        int y = topPos + STATUS_Y;
        if (recipe == null) {
            graphics.drawString(font, Component.translatable("gui.logicraft.fabricator.none_selected"), x, y, 0xA0A0A0, false);
            return;
        }
        graphics.drawString(font, recipe.rawResult().getHoverName(), x, y, 0xE0E0E0, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.fabricator.rf_cost", recipe.rfCost()), x, y + 10, 0xA0A0A0, false);
        renderBufferGauge(graphics, recipe.rfCost());
    }

    /** A small bar showing how close the machine's stored RF is to affording the selected recipe — green once it's ready to work. */
    private void renderBufferGauge(GuiGraphics graphics, int rfCost) {
        int x = leftPos + STATUS_X;
        int y = topPos + GAUGE_Y;
        int buffered = menu.bufferedEnergy();
        boolean ready = buffered >= rfCost;
        int filled = rfCost <= 0 ? GAUGE_WIDTH : (int) ((long) GAUGE_WIDTH * Math.max(0, Math.min(buffered, rfCost)) / rfCost);

        graphics.fill(x, y, x + GAUGE_WIDTH, y + GAUGE_HEIGHT, GAUGE_BG);
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + GAUGE_HEIGHT, ready ? GAUGE_READY : GAUGE_NOT_READY);
        }
        graphics.fill(x, y, x + GAUGE_WIDTH, y + 1, GAUGE_BORDER);
        graphics.fill(x, y + GAUGE_HEIGHT - 1, x + GAUGE_WIDTH, y + GAUGE_HEIGHT, GAUGE_BORDER);
        graphics.fill(x, y, x + 1, y + GAUGE_HEIGHT, GAUGE_BORDER);
        graphics.fill(x + GAUGE_WIDTH - 1, y, x + GAUGE_WIDTH, y + GAUGE_HEIGHT, GAUGE_BORDER);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = leftPos + LIST_X;
        int y = topPos + LIST_Y;
        if (mouseX >= x && mouseX < x + LIST_WIDTH && mouseY >= y && mouseY < y + VISIBLE_ROWS * ROW_HEIGHT) {
            int row = (int) ((mouseY - y) / ROW_HEIGHT);
            int index = scrollOffset + row;
            List<RecipeHolder<R>> recipes = menu.availableRecipes();
            if (index >= 0 && index < recipes.size()) {
                ResourceLocation id = recipes.get(index).id();
                PacketDistributor.sendToServer(new SelectFabricatorRecipePacket(menu.fabricatorPos(), id));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = leftPos + LIST_X;
        int y = topPos + LIST_Y;
        if (mouseX >= x && mouseX < x + LIST_WIDTH && mouseY >= y && mouseY < y + VISIBLE_ROWS * ROW_HEIGHT) {
            int maxScroll = Math.max(0, menu.availableRecipes().size() - VISIBLE_ROWS);
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
