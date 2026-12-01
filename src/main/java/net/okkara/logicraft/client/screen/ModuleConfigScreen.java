package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.module.ModuleConfig;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.menu.ModuleConfigMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The settings screen of one module. Filter modules (Request, Extractor, Basic) show a row of nine
 * phantom filter slots and one toggle switch; the Crafting module shows the Crafting/Furnace mode
 * selector over a 3x3 recipe or a single furnace ingredient, with the product previewed beside
 * it, like the Crafting pipe. Opened from a Modular Pipe it also has a Back button. Slot
 * positions must match {@link ModuleConfigMenu}.
 */
public class ModuleConfigScreen extends AbstractContainerScreen<ModuleConfigMenu> {

    private static final ResourceLocation CRAFTING_SPRITES =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/crafting_pipe_panel.png");
    private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE =
            ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    private static final int WIDTH = 176;
    private static final int LEFT_EDGE = 8;
    private static final int RIGHT_EDGE = 169;
    private static final int LABEL_COLOR = 0xFF404040;
    private static final int BACK_WIDTH = 34;
    private static final int TOGGLE_Y = 48;
    private static final int MODE_Y = 25;
    private static final int ARROW_X = 75;
    private static final int ARROW_Y = 62;
    private static final int TARGET_X = 105;
    private static final int TARGET_Y = 57;
    private static final int LABEL_GAP = 4;
    private static final int SWITCH_WIDTH = 22;
    private static final int SWITCH_HEIGHT = 12;
    private static final int SWITCH_ON_COLOR = 0xFF3C9A3C;
    private static final int SWITCH_OFF_COLOR = 0xFF373737;
    private static final int SELECTED_COLOR = 0xFF373737;

    private ItemStack previewResult = ItemStack.EMPTY;
    private final List<ItemStack> previewKey = new ArrayList<>();
    private boolean previewFurnace;

    public ModuleConfigScreen(ModuleConfigMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = menu.inventoryTop() + 83;
        this.inventoryLabelY = menu.inventoryTop() - 12;
    }

    @Override
    protected void init() {
        super.init();
        if (menu.inPipe()) {
            addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.module.back"), btn -> press(ModuleConfigMenu.BUTTON_BACK))
                    .bounds(leftPos + RIGHT_EDGE - BACK_WIDTH, topPos + 4, BACK_WIDTH, 14)
                    .tooltip(Tooltip.create(Component.translatable("gui.logicraft.module.back_tooltip")))
                    .build());
        }
        if (menu.craftingLayout()) {
            int half = (RIGHT_EDGE - LEFT_EDGE) / 2;
            addRenderableWidget(new ModeButton(leftPos + LEFT_EDGE, topPos + MODE_Y, half, Component.translatable("gui.logicraft.crafting_pipe.mode_crafting"), false))
                    .setTooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_pipe.mode_crafting_tooltip")));
            addRenderableWidget(new ModeButton(leftPos + LEFT_EDGE + half, topPos + MODE_Y, RIGHT_EDGE - LEFT_EDGE - half, Component.translatable("gui.logicraft.crafting_pipe.mode_furnace"), true))
                    .setTooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_pipe.mode_furnace_tooltip")));
        } else if (!menu.powerLayout()) {
            Component label = toggleLabel();
            int labelWidth = font.width(label);
            int width = labelWidth + LABEL_GAP + SWITCH_WIDTH;
            addRenderableWidget(new ToggleSwitch(leftPos + RIGHT_EDGE - width, topPos + (menu.toggleOnly() ? MODE_Y : TOGGLE_Y), width, labelWidth, label,
                    ModuleConfigMenu.BUTTON_TOGGLE, menu::toggleState))
                    .setTooltip(Tooltip.create(toggleTooltip()));
            if (menu.type() == ModuleType.REQUEST) {
                Component partial = Component.translatable("gui.logicraft.request.partial");
                int partialLabelWidth = font.width(partial);
                int partialWidth = partialLabelWidth + LABEL_GAP + SWITCH_WIDTH;
                addRenderableWidget(new ToggleSwitch(leftPos + RIGHT_EDGE - partialWidth, topPos + TOGGLE_Y + 14, partialWidth, partialLabelWidth,
                        partial, ModuleConfigMenu.BUTTON_PARTIAL, menu::partialState))
                        .setTooltip(Tooltip.create(Component.translatable("gui.logicraft.request.partial_tooltip")));
                Component perSlot = Component.translatable("gui.logicraft.request.per_slot");
                int perSlotLabelWidth = font.width(perSlot);
                int perSlotWidth = perSlotLabelWidth + LABEL_GAP + SWITCH_WIDTH;
                addRenderableWidget(new ToggleSwitch(leftPos + RIGHT_EDGE - perSlotWidth, topPos + TOGGLE_Y + 28, perSlotWidth, perSlotLabelWidth,
                        perSlot, ModuleConfigMenu.BUTTON_PER_SLOT, menu::perSlotState))
                        .setTooltip(Tooltip.create(Component.translatable("gui.logicraft.request.per_slot_tooltip")));
            }
        }
    }

    private Component toggleLabel() {
        return Component.translatable(switch (menu.type()) {
            case REQUEST -> "gui.logicraft.request_pipe.drops_to_world";
            case EXTRACTOR -> "gui.logicraft.extractor_pipe.blacklist";
            case POLYMORPH -> "gui.logicraft.polymorph.allow_last";
            case SORTER -> "gui.logicraft.sorter.exact";
            default -> "gui.logicraft.basic_pipe.default";
        });
    }

    private Component toggleTooltip() {
        return Component.translatable(switch (menu.type()) {
            case REQUEST -> "gui.logicraft.request_pipe.drops_to_world_tooltip";
            case EXTRACTOR -> "gui.logicraft.extractor_pipe.blacklist_tooltip";
            case POLYMORPH -> "gui.logicraft.polymorph.allow_last_tooltip";
            case SORTER -> "gui.logicraft.sorter.exact_tooltip";
            default -> "gui.logicraft.basic_pipe.accept_everything_tooltip";
        });
    }

    private void press(int buttonId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, buttonId);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        VanillaPanel.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                VanillaPanel.slot(graphics, leftPos + slot.x - 1, topPos + slot.y - 1);
            }
        }
        if (menu.craftingLayout()) {
            graphics.blit(CRAFTING_SPRITES, leftPos + ARROW_X, topPos + ARROW_Y, 176, 48, 22, 15);
            graphics.blit(CRAFTING_SPRITES, leftPos + TARGET_X, topPos + TARGET_Y, 176, 20, 26, 26);
            ItemStack result = previewResult();
            if (!result.isEmpty()) {
                graphics.renderItem(result, leftPos + TARGET_X + 5, topPos + TARGET_Y + 5);
                graphics.renderItemDecorations(font, result, leftPos + TARGET_X + 5, topPos + TARGET_Y + 5);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        int titleWidth = menu.inPipe() ? RIGHT_EDGE - BACK_WIDTH - 4 - titleLabelX : RIGHT_EDGE - titleLabelX;
        graphics.drawString(font, font.substrByWidth(title, titleWidth).getString(), titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);
        if (menu.powerLayout()) {
            graphics.drawString(font, Component.translatable("gui.logicraft.power_module.rate", menu.powerRate()),
                    ModuleConfigMenu.POWER_SLOT_X, ModuleConfigMenu.POWER_SLOT_Y + 24, LABEL_COLOR, false);
            graphics.drawString(font, Component.translatable("gui.logicraft.power_module.upgrades_hint"),
                    ModuleConfigMenu.POWER_SLOT_X + 4 * 18 + 4, ModuleConfigMenu.POWER_SLOT_Y + 5, 0xFF707070, false);
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (menu.craftingLayout()) {
            ItemStack result = previewResult();
            if (!result.isEmpty() && isHovering(TARGET_X + 5, TARGET_Y + 5, 16, 16, mouseX, mouseY)) {
                graphics.renderTooltip(font, result, mouseX, mouseY);
            }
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
        previewResult = furnace ? CraftingPipeScreen.furnaceResult(key.get(0)) : CraftingPipeScreen.craftingResult(key);
        return previewResult;
    }

    /** The label plus a switch: dark track with the knob on the left when off, green with the knob on the right when on. */
    private final class ToggleSwitch extends AbstractWidget {

        private final int labelWidth;

        private final int buttonId;
        private final BooleanSupplier state;

        ToggleSwitch(int x, int y, int width, int labelWidth, Component label, int buttonId, BooleanSupplier state) {
            super(x, y, width, 14, label);
            this.labelWidth = labelWidth;
            this.buttonId = buttonId;
            this.state = state;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            press(buttonId);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.drawString(font, getMessage(), getX(), getY() + 3, LABEL_COLOR, false);

            int switchX = getX() + labelWidth + LABEL_GAP;
            int switchY = getY() + 1;
            boolean on = state.getAsBoolean();
            graphics.fill(switchX, switchY, switchX + SWITCH_WIDTH, switchY + SWITCH_HEIGHT, 0xFF000000);
            graphics.fill(switchX + 1, switchY + 1, switchX + SWITCH_WIDTH - 1, switchY + SWITCH_HEIGHT - 1,
                    on ? SWITCH_ON_COLOR : SWITCH_OFF_COLOR);
            int knobX = on ? switchX + SWITCH_WIDTH - 11 : switchX + 1;
            graphics.blitSprite(isHoveredOrFocused() ? BUTTON_HIGHLIGHTED_SPRITE : BUTTON_SPRITE,
                    knobX, switchY + 1, 10, SWITCH_HEIGHT - 2);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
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
                press(furnace ? ModuleConfigMenu.BUTTON_FURNACE_MODE : ModuleConfigMenu.BUTTON_CRAFTING_MODE);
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
