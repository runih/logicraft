package net.okkara.logicraft.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.resources.ResourceLocation;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.MobileCraftingGridMenu;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** The Mobile Crafting Grid window: a crafting grid with three buffer slots beneath it. */
public class MobileCraftingGridScreen extends AbstractContainerScreen<MobileCraftingGridMenu> {

    private static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_crafting_grid.png");
    private static final ResourceLocation SLOT = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_crafting_grid_slot.png");
    private static final ResourceLocation DRAWER = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_crafting_grid_drawer.png");
    private static final int DRAWER_X = 168;
    private static final int DRAWER_Y = 9;
    private static final int DRAWER_WIDTH = 42;
    private static final int DRAWER_HEIGHT = 90;
    private static final int ARROW_COLOR = 0xFF5C4122;
    private static final int LABEL_COLOR = 0xFF3B2810;

    private final DrawerSlide drawer;
    private Button lockButton;

    public MobileCraftingGridScreen(MobileCraftingGridMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 194;
        this.drawer = new DrawerSlide(menu, MobileCraftingGridMenu.BUTTON_TOGGLE_DRAWER, DRAWER, DRAWER_X, DRAWER_Y, DRAWER_WIDTH, DRAWER_HEIGHT, 34, 40);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        drawer.tick();
        if (lockButton != null) {
            lockButton.visible = drawer.isSettledOpen();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return drawer.click(minecraft, leftPos, topPos, mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        inventoryLabelX = 8;
        inventoryLabelY = 100;
        addLockButton();
    }

    /** Padlock under the recipe slots: unlock to save into a slot or delete from it, lock to protect them. */
    private void addLockButton() {
        Button button = new PadlockButton(leftPos + MobileCraftingGridMenu.SAVE_X, topPos + MobileCraftingGridMenu.SAVE_Y,
                Component.translatable("gui.logicraft.mobile_crafting_grid.lock"), menu::isUnlocked,
                btn -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MobileCraftingGridMenu.BUTTON_TOGGLE_LOCK));
        button.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.mobile_crafting_grid.lock")
                .append("\n")
                .append(Component.translatable("gui.logicraft.mobile_crafting_grid.lock_tooltip").withStyle(ChatFormatting.GRAY))));
        lockButton = button;
        addRenderableWidget(button);
    }

    private int recipeIndex(@Nullable Slot slot) {
        return slot != null && slot.index >= MobileCraftingGridMenu.RECIPE_SLOT_START
                ? slot.index - MobileCraftingGridMenu.RECIPE_SLOT_START : -1;
    }

    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int mouseButton, ClickType type) {
        int recipe = recipeIndex(slot);
        if (recipe < 0) {
            super.slotClicked(slot, slotId, mouseButton, type);
        } else if (menu.isUnlocked()) {
            int button = mouseButton == 1 ? MobileCraftingGridMenu.BUTTON_DELETE_RECIPE : MobileCraftingGridMenu.BUTTON_SAVE_RECIPE;
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button + recipe);
        } else if (slot.hasItem() && mouseButton == 0) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MobileCraftingGridMenu.BUTTON_LOAD_RECIPE + recipe);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        Component hint = drawer.hint(leftPos, topPos, mouseX, mouseY);
        if (hint != null) {
            graphics.renderTooltip(font, hint, mouseX, mouseY);
        } else if (recipeIndex(hoveredSlot) >= 0) {
            renderRecipeTooltip(graphics, mouseX, mouseY);
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private void renderRecipeTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        boolean filled = hoveredSlot.hasItem();
        if (filled) {
            lines.addAll(getTooltipFromContainerItem(hoveredSlot.getItem()));
        } else {
            lines.add(Component.translatable("gui.logicraft.mobile_crafting_grid.recipe_empty").withStyle(ChatFormatting.GRAY));
        }
        if (menu.isUnlocked()) {
            lines.add(Component.translatable("gui.logicraft.mobile_crafting_grid.recipe_save").withStyle(ChatFormatting.GRAY));
            if (filled) {
                lines.add(Component.translatable("gui.logicraft.mobile_crafting_grid.recipe_delete").withStyle(ChatFormatting.GRAY));
            }
        } else if (filled) {
            lines.add(Component.translatable("gui.logicraft.mobile_crafting_grid.recipe_load").withStyle(ChatFormatting.GRAY));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        drawer.render(graphics, leftPos, topPos, partialTick);
        graphics.blit(PANEL, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            if (slot.index != 0 && slot.isActive()) {
                graphics.blit(SLOT, leftPos + slot.x - 1, topPos + slot.y - 1, 0, 0, 18, 18, 18, 18);
            }
        }

        int arrowX = leftPos + MobileCraftingGridMenu.GRID_X + 60;
        int arrowY = topPos + MobileCraftingGridMenu.GRID_Y + 26;
        graphics.fill(arrowX, arrowY, arrowX + 14, arrowY + 5, ARROW_COLOR);
        for (int k = 0; k < 6; k++) {
            graphics.fill(arrowX + 14 + k, arrowY - (5 - k), arrowX + 15 + k, arrowY + 5 + (5 - k), ARROW_COLOR);
        }

        int x = leftPos + MobileCraftingGridMenu.RESULT_X - 5;
        int y = topPos + MobileCraftingGridMenu.RESULT_Y - 5;
        graphics.fill(x, y, x + 26, y + 26, 0xFF5C4122);
        graphics.fill(x + 1, y + 1, x + 25, y + 25, 0xFF8A6A3E);
        graphics.fill(x + 25, y + 1, x + 26, y + 26, 0xFFD2AE78);
        graphics.fill(x, y + 25, x + 26, y + 26, 0xFFD2AE78);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);
    }
}
