package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.CraftingPipeMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * The Crafting pipe's vanilla-styled 176x232 panel ({@code crafting_pipe_panel.png} holds the
 * panel, the upgrade/inventory slot cells and three spare sprites at 176,0 — a slot cell, the large
 * target cell and the arrow). A two-part mode selector (the selected part is pressed in) switches
 * between a 3x3 phantom recipe grid and a single phantom furnace input; either way the arrow leads
 * to a read-only target slot showing what that recipe produces, looked up client-side from the
 * recipe manager. Below it sit the compact priority/routes rows shared with the filter-row pipes.
 * Slot positions must match {@link CraftingPipeMenu}.
 */
public class CraftingPipeScreen extends RoutingPipeScreen<CraftingPipeMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/crafting_pipe_panel.png");
    private static final ResourceLocation UPGRADE_BOLT =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/upgrade_bolt.png");
    private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE =
            ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    private static final int WIDTH = 176;
    private static final int HEIGHT = 232;
    private static final int UPGRADE_SLOT_X = 152;
    private static final int UPGRADE_SLOT_Y = 5;
    private static final int MODE_Y = 25;
    private static final int GRID_X = 7;
    private static final int GRID_Y = 43;
    private static final int FURNACE_CELL_X = 25;
    private static final int FURNACE_CELL_Y = 61;
    private static final int ARROW_X = 75;
    private static final int ARROW_Y = 62;
    private static final int TARGET_X = 105;
    private static final int TARGET_Y = 57;
    private static final int PRIORITY_Y = 103;
    private static final int ROUTED_Y = 119;
    private static final int SELECTED_COLOR = 0xFF373737;

    private ItemStack previewResult = ItemStack.EMPTY;
    private final List<ItemStack> previewKey = new ArrayList<>();
    private boolean previewFurnace;
    private CraftingContentsView contentsView;
    private final List<AbstractWidget> setupWidgets = new ArrayList<>();

    public CraftingPipeScreen(CraftingPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.inventoryLabelY = 138;
    }

    @Override
    protected void init() {
        super.init();
        setupWidgets.clear();

        int half = (RIGHT_EDGE - LEFT_EDGE) / 2;
        setupWidgets.add(addRenderableWidget(new ModeButton(leftPos + LEFT_EDGE, topPos + MODE_Y, half, Component.translatable("gui.logicraft.crafting_pipe.mode_crafting"), false)));
        setupWidgets.add(addRenderableWidget(new ModeButton(leftPos + LEFT_EDGE + half, topPos + MODE_Y, RIGHT_EDGE - LEFT_EDGE - half, Component.translatable("gui.logicraft.crafting_pipe.mode_furnace"), true)));
        setupWidgets.get(0).setTooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_pipe.mode_crafting_tooltip")));
        setupWidgets.get(1).setTooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_pipe.mode_furnace_tooltip")));
        contentsView = new CraftingContentsView(menu.contentsLink(), menu.containerId, font, false, () -> ItemStack.EMPTY);
        contentsView.widgets(leftPos, topPos).forEach(this::addRenderableWidget);
        addCompactRoutingControls(PRIORITY_Y, ROUTED_Y);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, WIDTH, HEIGHT);
        boolean showingContents = contentsView.showing();
        setupWidgets.forEach(widget -> widget.visible = !showingContents);
        if (!menu.getSlot(CraftingPipeMenu.UPGRADE_SLOT).hasItem()) {
            graphics.blit(UPGRADE_BOLT, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y, 0, 0, 16, 16, 16, 16);
        }
        contentsView.renderBg(graphics);
        if (showingContents) {
            return;
        }
        if (menu.furnaceMode()) {
            graphics.blit(TEXTURE, leftPos + FURNACE_CELL_X, topPos + FURNACE_CELL_Y, 176, 0, 18, 18);
        } else {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    graphics.blit(TEXTURE, leftPos + GRID_X + col * 18, topPos + GRID_Y + row * 18, 176, 0, 18, 18);
                }
            }
        }
        graphics.blit(TEXTURE, leftPos + ARROW_X, topPos + ARROW_Y, 176, 48, 22, 15);
        graphics.blit(TEXTURE, leftPos + TARGET_X, topPos + TARGET_Y, 176, 20, 26, 26);

        ItemStack result = menu.furnaceMode() || menu.targetStack().isEmpty() ? previewResult() : ItemStack.EMPTY;
        if (!result.isEmpty()) {
            graphics.renderItem(result, leftPos + TARGET_X + 5, topPos + TARGET_Y + 5);
            graphics.renderItemDecorations(font, result, leftPos + TARGET_X + 5, topPos + TARGET_Y + 5);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);
        renderCompactRoutingLabels(graphics, PRIORITY_Y, ROUTED_Y);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        contentsView.renderTooltip(graphics, mouseX, mouseY);
        if (!contentsView.showing() && (menu.furnaceMode() || menu.targetStack().isEmpty())
                && isHovering(TARGET_X + 5, TARGET_Y + 5, 16, 16, mouseX, mouseY)) {
            renderTargetTooltip(graphics, font, previewResult(), menu.furnaceMode(), mouseX, mouseY);
        }
    }

    /** The recipe's result (when there is one) plus, in crafting mode, how to mark what an attached machine should make instead. */
    static void renderTargetTooltip(GuiGraphics graphics, net.minecraft.client.gui.Font font, ItemStack preview, boolean furnaceMode, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (!preview.isEmpty()) {
            lines.addAll(net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(), preview));
        }
        if (!furnaceMode) {
            lines.add(Component.translatable("gui.logicraft.crafting.target_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        if (!lines.isEmpty()) {
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    /** What the current phantom recipe produces — recomputed only when the markers (or the mode) change, since recipe matching scans every recipe. */
    private ItemStack previewResult() {
        boolean furnace = menu.furnaceMode();
        List<ItemStack> key = furnace ? List.of(menu.furnaceInput()) : menu.patternStacks();
        boolean unchanged = furnace == previewFurnace && key.size() == previewKey.size();
        for (int i = 0; unchanged && i < key.size(); i++) {
            unchanged = ItemStack.matches(key.get(i), previewKey.get(i));
        }
        if (unchanged) {
            return previewResult;
        }
        previewFurnace = furnace;
        previewKey.clear();
        for (ItemStack stack : key) {
            previewKey.add(stack.copy());
        }
        previewResult = furnace ? furnaceResult(key.get(0)) : craftingResult(key);
        return previewResult;
    }

    static ItemStack craftingResult(List<ItemStack> grid) {
        Level level = Minecraft.getInstance().level;
        if (level == null || grid.stream().allMatch(ItemStack::isEmpty)) {
            return ItemStack.EMPTY;
        }
        CraftingInput input = CraftingInput.of(3, 3, grid);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    /** The attached furnace type isn't known client-side, so the first of smelting/blasting/smoking that accepts the item decides. */
    static ItemStack furnaceResult(ItemStack ingredient) {
        Level level = Minecraft.getInstance().level;
        if (level == null || ingredient.isEmpty()) {
            return ItemStack.EMPTY;
        }
        SingleRecipeInput input = new SingleRecipeInput(ingredient);
        for (var type : List.of(RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING)) {
            var match = level.getRecipeManager().getRecipeFor(type, input, level);
            if (match.isPresent()) {
                return match.get().value().assemble(input, level.registryAccess());
            }
        }
        return ItemStack.EMPTY;
    }

    private void selectMode(boolean furnace) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                    furnace ? CraftingPipeMenu.BUTTON_FURNACE_MODE : CraftingPipeMenu.BUTTON_CRAFTING_MODE);
        }
    }

    /** One half of the mode selector: pressed in (dark, white text) while selected, a raised button otherwise. */
    private final class ModeButton extends AbstractWidget {

        private final boolean furnace;

        ModeButton(int x, int y, int width, Component label, boolean furnace) {
            super(x, y, width, 14, label);
            this.furnace = furnace;
        }

        private boolean selected() {
            return menu.furnaceMode() == furnace;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (!selected()) {
                selectMode(furnace);
            }
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (selected()) {
                graphics.fill(getX(), getY(), getX() + width, getY() + height, 0xFF000000);
                graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, SELECTED_COLOR);
            } else {
                graphics.blitSprite(isHoveredOrFocused() ? BUTTON_HIGHLIGHTED_SPRITE : BUTTON_SPRITE, getX(), getY(), width, height);
            }
            graphics.drawCenteredString(font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2, 0xFFFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
