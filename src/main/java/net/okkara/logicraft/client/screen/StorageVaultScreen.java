package net.okkara.logicraft.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.blockentity.storage.VaultSort;
import net.okkara.logicraft.menu.StorageVaultMenu;
import net.okkara.logicraft.network.VaultSearchPacket;

import javax.annotation.Nullable;

/** Flat-fill window in the Controller's style: a 9x6 scrolling window onto the vault, plus the card slot and a fill gauge. */
public class StorageVaultScreen extends AbstractContainerScreen<StorageVaultMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    protected static final int SLOT_BORDER = 0xFF8B8B8B;
    protected static final int SLOT_BG = 0xFF373737;
    protected static final int BAR_BG = 0xFF2A2A2A;
    protected static final int[] TIER_COLORS = {0xFF5A5A5A, 0xFF96A5B4, 0xFFD6803C, 0xFFFFCD3C, 0xFF46E1FF, 0xFFBE6EFF, 0xFFFF5FD2};

    protected static final int TRACK_X = 8 + StorageVaultMenu.COLUMNS * 18 + 4;
    protected static final int TRACK_WIDTH = 8;
    protected static final int TRACK_Y = StorageVaultMenu.VIEW_Y;
    protected static final int TRACK_HEIGHT = StorageVaultMenu.VISIBLE_ROWS * 18;
    protected static final int BAR_X = 30;
    protected static final int BAR_Y = 148;
    protected static final int BAR_WIDTH = 8 + StorageVaultMenu.COLUMNS * 18 - BAR_X;

    private static final int SEARCH_X = 76;
    private static final int SEARCH_WIDTH = 68;
    private static final int SORT_X = 146;
    private static final int SORT_WIDTH = 36;
    private static final int TOOLBAR_Y = 4;
    private static final int TOOLBAR_HEIGHT = 12;

    private boolean draggingScrollbar;
    private EditBox searchBox;
    private Button sortButton;
    /** The order last applied, or -1 before the first sort. */
    private int currentSort = -1;

    public StorageVaultScreen(StorageVaultMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 190;
        this.imageHeight = 240;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        inventoryLabelY = 10_000;

        searchBox = new EditBox(font, leftPos + SEARCH_X, topPos + TOOLBAR_Y, SEARCH_WIDTH, TOOLBAR_HEIGHT, Component.translatable("gui.logicraft.storage_vault.search"));
        searchBox.setMaxLength(StorageVaultMenu.MAX_QUERY_LENGTH);
        searchBox.setHint(Component.translatable("gui.logicraft.storage_vault.search"));
        searchBox.setResponder(this::onSearchChanged);
        addRenderableWidget(searchBox);

        sortButton = addRenderableWidget(new SortButton(leftPos + SORT_X, topPos + TOOLBAR_Y, SORT_WIDTH, TOOLBAR_HEIGHT));
        updateSortButton();
    }

    private void onSearchChanged(String query) {
        menu.setScroll(0);
        PacketDistributor.sendToServer(new VaultSearchPacket(query));
    }

    /** Sorts by the next order (left click) or the previous one (right click). */
    private void sort(int step) {
        int modes = VaultSort.values().length;
        currentSort = Math.floorMod(currentSort + step, modes);
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, StorageVaultMenu.SORT_BUTTON_BASE + currentSort);
        }
        updateSortButton();
    }

    /** The button's label and tooltip name the order a left click applies next. */
    private void updateSortButton() {
        String mode = VaultSort.byIndex(Math.floorMod(currentSort + 1, VaultSort.values().length)).name().toLowerCase(java.util.Locale.ROOT);
        sortButton.setMessage(Component.translatable("gui.logicraft.storage_vault.sort." + mode));
        sortButton.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.storage_vault.sort_tooltip",
                Component.translatable("gui.logicraft.storage_vault.sort_by." + mode))));
    }

    private final class SortButton extends Button {

        private int step = 1;

        SortButton(int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty(), button -> {
            }, DEFAULT_NARRATION);
        }

        @Override
        protected boolean isValidClickButton(int button) {
            return button == 0 || button == 1;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            step = button == 1 ? -1 : 1;
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void onPress() {
            sort(step);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox.isFocused() && keyCode != InputConstants.KEY_ESCAPE) {
            searchBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, SLOT_BORDER);
                graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, SLOT_BG);
            }
        }

        int tier = menu.tier();
        int color = TIER_COLORS[Math.max(0, Math.min(tier, TIER_COLORS.length - 1))];
        graphics.fill(leftPos + StorageVaultMenu.CARD_X - 2, topPos + StorageVaultMenu.CARD_Y - 2,
                leftPos + StorageVaultMenu.CARD_X + 18, topPos + StorageVaultMenu.CARD_Y + 18, color);
        graphics.fill(leftPos + StorageVaultMenu.CARD_X - 1, topPos + StorageVaultMenu.CARD_Y - 1,
                leftPos + StorageVaultMenu.CARD_X + 17, topPos + StorageVaultMenu.CARD_Y + 17, SLOT_BORDER);
        graphics.fill(leftPos + StorageVaultMenu.CARD_X, topPos + StorageVaultMenu.CARD_Y,
                leftPos + StorageVaultMenu.CARD_X + 16, topPos + StorageVaultMenu.CARD_Y + 16, SLOT_BG);

        renderScrollbar(graphics);
        renderGauge(graphics, color);
    }

    private void renderScrollbar(GuiGraphics graphics) {
        int x = leftPos + TRACK_X;
        int y = topPos + TRACK_Y;
        graphics.fill(x, y, x + TRACK_WIDTH, y + TRACK_HEIGHT, BAR_BG);
        graphics.renderOutline(x - 1, y - 1, TRACK_WIDTH + 2, TRACK_HEIGHT + 2, SLOT_BORDER);
        int max = menu.maxScroll();
        int thumbHeight = max == 0 ? TRACK_HEIGHT : Math.max(14, TRACK_HEIGHT * StorageVaultMenu.VISIBLE_ROWS / menu.totalRows());
        int thumbY = max == 0 ? 0 : (TRACK_HEIGHT - thumbHeight) * menu.scrollRow() / max;
        graphics.fill(x + 1, y + thumbY, x + TRACK_WIDTH - 1, y + thumbY + thumbHeight, max == 0 ? 0xFF555555 : 0xFFB0B8C0);
    }

    private void renderGauge(GuiGraphics graphics, int tierColor) {
        int capacity = menu.capacity();
        int x = leftPos + BAR_X;
        int y = topPos + BAR_Y;
        graphics.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y + 7, SLOT_BORDER);
        graphics.fill(x, y, x + BAR_WIDTH, y + 6, BAR_BG);
        if (capacity > 0) {
            float fraction = menu.used() / (float) capacity;
            int fillColor = fraction >= 1F ? 0xFFFF4A4A : fraction > 0.75F ? 0xFFFFB02E : 0xFF46E1FF;
            graphics.fill(x, y, x + Math.round(BAR_WIDTH * fraction), y + 6, fillColor);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (menu.scrollRow() > menu.maxScroll()) {
            scrollTo(menu.maxScroll());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        int capacity = menu.capacity();
        if (!menu.online()) {
            renderTooltip(graphics, mouseX, mouseY);
            return;
        }
        Component header = capacity <= 0
                ? Component.translatable("gui.logicraft.storage_vault.no_card")
                : menu.creative()
                        ? Component.translatable("gui.logicraft.storage_vault.card_creative", capacity)
                        : Component.translatable("gui.logicraft.storage_vault.card", romanTier(menu.tier()), capacity);
        graphics.drawString(font, header, leftPos + BAR_X, topPos + 129, 0xFFE0E0E0, false);
        if (capacity > 0) {
            graphics.drawString(font, Component.translatable("gui.logicraft.storage_vault.used", menu.used(), capacity, menu.used() * 100 / capacity),
                    leftPos + BAR_X, topPos + 138, 0xFFB0B0B0, false);
        } else {
            graphics.drawString(font, Component.translatable("gui.logicraft.storage_vault.insert_hint"), leftPos + BAR_X, topPos + 138, 0xFF808080, false);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }

    /** Slots of a Creative Card hold an endless supply, which the huge stored count would otherwise show as a long number. */
    @Override
    protected void renderSlotContents(GuiGraphics graphics, ItemStack stack, Slot slot, @Nullable String countString) {
        boolean infinite = menu.creative() && slot.index < StorageVaultMenu.COLUMNS * StorageVaultMenu.VISIBLE_ROWS;
        super.renderSlotContents(graphics, stack, slot, infinite ? "\u221E" : countString);
    }

    private static String romanTier(int tier) {
        return switch (tier) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> "-";
        };
    }

    private void scrollTo(int row) {
        if (menu.setScroll(row) && minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.scrollRow());
        }
    }

    private void scrollFromMouse(double mouseY) {
        int max = menu.maxScroll();
        if (max > 0) {
            double fraction = (mouseY - topPos - TRACK_Y) / TRACK_HEIGHT;
            scrollTo((int) Math.round(fraction * max));
        }
    }

    private boolean overTrack(double mouseX, double mouseY) {
        return mouseX >= leftPos + TRACK_X - 1 && mouseX < leftPos + TRACK_X + TRACK_WIDTH + 1
                && mouseY >= topPos + TRACK_Y && mouseY < topPos + TRACK_Y + TRACK_HEIGHT;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && overTrack(mouseX, mouseY)) {
            draggingScrollbar = true;
            scrollFromMouse(mouseY);
            return true;
        }
        if (!searchBox.isMouseOver(mouseX, mouseY)) {
            searchBox.setFocused(false);
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            scrollFromMouse(mouseY);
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
        if (menu.maxScroll() > 0 && mouseX >= leftPos && mouseX < leftPos + TRACK_X + TRACK_WIDTH
                && mouseY >= topPos + TRACK_Y && mouseY < topPos + TRACK_Y + TRACK_HEIGHT) {
            scrollTo(menu.scrollRow() - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
