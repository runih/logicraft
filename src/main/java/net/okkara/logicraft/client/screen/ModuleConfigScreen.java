package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.module.FluidFilterEntries;
import net.okkara.logicraft.item.module.ModuleConfig;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.menu.ModuleConfigMenu;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The settings screen of one module. Filter modules (Request, Extractor, Basic) show a row of nine
 * phantom filter slots and one toggle switch; the Crafting module shows the Crafting/Furnace mode
 * selector over a 3x3 recipe or a single furnace ingredient, with the product previewed beside
 * it, like the Crafting pipe; the Supply Mod module shows its Active toggle, a mod picker with an
 * Add button and a scrollable list of mods with remove buttons. Opened from a Modular Pipe it also has a Back button. Slot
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
    private static final int MARKER_SIZE = 7;
    private static final String[] FACE_LETTERS = {"A", "D", "U", "N", "S", "W", "E"};
    private static final String[] FACE_KEYS = {"auto", "down", "up", "north", "south", "west", "east"};
    private static final int SWITCH_WIDTH = 22;
    private static final int SWITCH_HEIGHT = 12;
    private static final int SWITCH_ON_COLOR = 0xFF3C9A3C;
    private static final int SWITCH_OFF_COLOR = 0xFF373737;
    private static final int SELECTED_COLOR = 0xFF373737;
    private static final int MOD_TOGGLE_Y = 20;
    private static final int MOD_NAME_X = 30;
    private static final int ADD_WIDTH = 41;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 70;
    private static final int LIST_WIDTH = RIGHT_EDGE - LEFT_EDGE;
    private static final int ROW_HEIGHT = 13;
    private static final int LIST_ROWS = 4;
    private static final int SCROLLBAR_WIDTH = 7;
    private static final int REMOVE_SIZE = 9;
    private static final int LIST_BG = 0xFF202020;
    private static final int LIST_ROW_BG = 0xFF2C2C2C;
    private static final int REMOVE_BG = 0xFF962828;
    private static final int HINT_COLOR = 0xFF707070;

    private static final int FACE_X = 8;
    private static final int FACE_Y = 100;
    private static final int FLUID_LIST_Y = 38;
    private static final int FLUID_ROWS = 4;
    private static final int FACE_CELL = 14;
    // Cells by face value: Auto, Down, Up, North, South, West, East; laid out as an unfolded cube around Auto.
    private static final int[] FACE_COLUMNS = {1, 1, 1, 0, 2, 0, 2};
    private static final int[] FACE_ROWS = {1, 2, 0, 0, 2, 1, 1};

    private int listScroll;
    private int fluidScroll;
    private EditBox searchBox;
    private List<Integer> fluidRows = List.of();
    private Button addButton;

    private ItemStack previewResult = ItemStack.EMPTY;
    private final List<ItemStack> previewKey = new ArrayList<>();
    private boolean previewFurnace;
    private CraftingContentsView contentsView;
    private final List<AbstractWidget> setupWidgets = new ArrayList<>();

    public ModuleConfigScreen(ModuleConfigMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = menu.inventoryTop() + 83;
        this.inventoryLabelY = menu.inventoryTop() - 12;
    }

    @Override
    protected void init() {
        super.init();
        setupWidgets.clear();
        String previousSearch = searchBox == null ? "" : searchBox.getValue();
        searchBox = null;
        if (menu.inPipe()) {
            addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.module.back"), btn -> press(ModuleConfigMenu.BUTTON_BACK))
                    .bounds(leftPos + RIGHT_EDGE - BACK_WIDTH, topPos + 4, BACK_WIDTH, 14)
                    .tooltip(Tooltip.create(Component.translatable("gui.logicraft.module.back_tooltip")))
                    .build());
        }
        if (menu.craftingLayout()) {
            int half = (RIGHT_EDGE - LEFT_EDGE) / 2;
            setupWidgets.add(addRenderableWidget(new ModeButton(leftPos + LEFT_EDGE, topPos + MODE_Y, half, Component.translatable("gui.logicraft.crafting_pipe.mode_crafting"), false)));
            setupWidgets.add(addRenderableWidget(new ModeButton(leftPos + LEFT_EDGE + half, topPos + MODE_Y, RIGHT_EDGE - LEFT_EDGE - half, Component.translatable("gui.logicraft.crafting_pipe.mode_furnace"), true)));
            setupWidgets.get(0).setTooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_pipe.mode_crafting_tooltip")));
            setupWidgets.get(1).setTooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_pipe.mode_furnace_tooltip")));
            if (menu.inPipe()) {
                setupWidgets.add(addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.crafting_contents.reset_button"),
                                btn -> press(ModuleConfigMenu.BUTTON_RESET_CRAFTING))
                        .bounds(leftPos + RIGHT_EDGE - 40, topPos + 88, 40, 14)
                        .tooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_contents.reset_tooltip")))
                        .build()));
                contentsView = new CraftingContentsView(menu.contentsLink(), menu.containerId, font);
                contentsView.widgets(leftPos, topPos).forEach(this::addRenderableWidget);
            }
        } else if (menu.levelLayout()) {
            int[] deltas = menu.levelDeltas();
            int gap = 2;
            int width = (RIGHT_EDGE - LEFT_EDGE - gap * (deltas.length - 1)) / deltas.length;
            for (int k = 0; k < deltas.length; k++) {
                int id = ModuleConfigMenu.BUTTON_LEVEL + k;
                addRenderableWidget(Button.builder(Component.literal((deltas[k] > 0 ? "+" : "") + deltas[k]), btn -> press(id))
                        .bounds(leftPos + LEFT_EDGE + k * (width + gap), topPos + 34, width, 14)
                        .build());
            }
        } else if (!menu.powerLayout()) {
            Component label = toggleLabel();
            int labelWidth = font.width(label);
            int width = labelWidth + LABEL_GAP + SWITCH_WIDTH;
            if (!menu.faceLayout()) {
                addRenderableWidget(new ToggleSwitch(leftPos + RIGHT_EDGE - width, topPos + (menu.toggleOnly() ? MODE_Y : menu.modLayout() ? MOD_TOGGLE_Y : TOGGLE_Y), width, labelWidth, label,
                        ModuleConfigMenu.BUTTON_TOGGLE, menu::toggleState))
                        .setTooltip(Tooltip.create(toggleTooltip()));
            }
            if (menu.faceLayout()) {
                searchBox = new EditBox(font, leftPos + LEFT_EDGE, topPos + 20, RIGHT_EDGE - LEFT_EDGE, 14, Component.translatable("gui.logicraft.fluid_filter.search"));
                searchBox.setHint(Component.translatable("gui.logicraft.fluid_filter.search"));
                searchBox.setMaxLength(40);
                searchBox.setValue(previousSearch);
                searchBox.setResponder(value -> {
                    fluidScroll = 0;
                    refreshFluidRows();
                });
                addRenderableWidget(searchBox);
                refreshFluidRows();
                for (int value = 0; value <= 6; value++) {
                    addRenderableWidget(new FaceCell(value));
                }
            }
            if (menu.modLayout()) {
                addButton = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.supply_mod.add"), btn -> press(ModuleConfigMenu.BUTTON_ADD_MOD))
                        .bounds(leftPos + RIGHT_EDGE - ADD_WIDTH, topPos + ModuleConfigMenu.MOD_SLOT_Y, ADD_WIDTH, 16)
                        .build());
            }
            if (menu.type() == ModuleType.SUPPLY) {
                Component partial = Component.translatable("supply.partial");
                int partialLabelWidth = font.width(partial);
                int partialWidth = partialLabelWidth + LABEL_GAP + SWITCH_WIDTH;
                addRenderableWidget(new ToggleSwitch(leftPos + RIGHT_EDGE - partialWidth, topPos + TOGGLE_Y + 14, partialWidth, partialLabelWidth,
                        partial, ModuleConfigMenu.BUTTON_PARTIAL, menu::partialState))
                        .setTooltip(Tooltip.create(Component.translatable("supply.partial_tooltip")));
                Component perSlot = Component.translatable("supply.per_slot");
                int perSlotLabelWidth = font.width(perSlot);
                int perSlotWidth = perSlotLabelWidth + LABEL_GAP + SWITCH_WIDTH;
                addRenderableWidget(new ToggleSwitch(leftPos + RIGHT_EDGE - perSlotWidth, topPos + TOGGLE_Y + 28, perSlotWidth, perSlotLabelWidth,
                        perSlot, ModuleConfigMenu.BUTTON_PER_SLOT, menu::perSlotState))
                        .setTooltip(Tooltip.create(Component.translatable("supply.per_slot_tooltip")));
            }
        }
    }

    private Component toggleLabel() {
        return Component.translatable(switch (menu.type()) {
            case SUPPLY -> "gui.logicraft.supply_pipe.drops_to_world";
            case EXTRACTOR -> "gui.logicraft.extractor_pipe.blacklist";
            case POLYMORPH -> "gui.logicraft.polymorph.allow_last";
            case SUPPLY_MOD -> "gui.logicraft.supply_mod.active";
            default -> "gui.logicraft.basic_pipe.default";
        });
    }

    private Component toggleTooltip() {
        return Component.translatable(switch (menu.type()) {
            case SUPPLY -> "gui.logicraft.supply_pipe.drops_to_world_tooltip";
            case EXTRACTOR -> "gui.logicraft.extractor_pipe.blacklist_tooltip";
            case POLYMORPH -> "gui.logicraft.polymorph.allow_last_tooltip";
            case SUPPLY_MOD -> "gui.logicraft.supply_mod.active_tooltip";
            default -> "gui.logicraft.basic_pipe.accept_everything_tooltip";
        });
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (menu.faceLayout()) {
            refreshFluidRows();
        }
        if (addButton != null) {
            boolean canAdd = menu.canAddMod();
            addButton.active = canAdd;
            addButton.setTooltip(Tooltip.create(Component.translatable(canAdd || menu.pickedMod() == null
                    ? "gui.logicraft.supply_mod.add_tooltip" : "gui.logicraft.supply_mod.already_added")));
        }
    }

    /** The entries matching the search box, as indexes into {@link FluidFilterEntries#all()}: selected ones first, then alphabetical. */
    private void refreshFluidRows() {
        List<FluidFilterEntries.Entry> all = FluidFilterEntries.all();
        String query = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        List<Integer> rows = new ArrayList<>();
        Set<String> available = menu.supplyAmounts() ? menu.availableFluids() : null;
        Set<String> listed = new HashSet<>(menu.fluidFilter());
        for (int i = 0; i < all.size(); i++) {
            FluidFilterEntries.Entry entry = all.get(i);
            if ((available == null || available.contains(entry.id()) || listed.contains(entry.id()))
                    && (query.isEmpty() || entry.name().getString().toLowerCase(Locale.ROOT).contains(query) || entry.id().contains(query))) {
                rows.add(i);
            }
        }
        Set<String> selected = new HashSet<>(menu.fluidFilter());
        rows.sort(java.util.Comparator.comparing((Integer i) -> !selected.contains(all.get(i).id())).thenComparing(i -> all.get(i).name().getString()));
        fluidRows = rows;
    }

    private int maxFluidScroll() {
        return Math.max(0, fluidRows.size() - FLUID_ROWS);
    }

    private boolean overFluidList(double mouseX, double mouseY) {
        return menu.faceLayout() && mouseX >= leftPos + LIST_X && mouseX < leftPos + LIST_X + LIST_WIDTH
                && mouseY >= topPos + FLUID_LIST_Y && mouseY < topPos + FLUID_LIST_Y + FLUID_ROWS * ROW_HEIGHT + 2;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox != null && searchBox.isFocused() && keyCode != 256) {
            return searchBox.keyPressed(keyCode, scanCode, modifiers) || searchBox.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static final int AMOUNT_BTN = 9;
    private static final int AMOUNT_TEXT_WIDTH = 44;

    /** Left edge of the "-" button of a row's amount controls; the amount text follows, then "+". */
    private int amountMinusX(int rowRight) {
        return rowRight - 2 - AMOUNT_BTN - AMOUNT_TEXT_WIDTH - AMOUNT_BTN;
    }

    private void renderAmountControls(GuiGraphics graphics, FluidFilterEntries.Entry entry, int rowRight, int rowY) {
        int minusX = amountMinusX(rowRight);
        int plusX = rowRight - 2 - AMOUNT_BTN;
        for (int x : new int[] {minusX, plusX}) {
            graphics.fill(x, rowY + 2, x + AMOUNT_BTN, rowY + 2 + AMOUNT_BTN, 0xFF000000);
            graphics.fill(x + 1, rowY + 3, x + AMOUNT_BTN - 1, rowY + 1 + AMOUNT_BTN, 0xFF5A5A5A);
        }
        graphics.drawCenteredString(font, "-", minusX + AMOUNT_BTN / 2 + 1, rowY + 3, 0xFFFFFFFF);
        graphics.drawCenteredString(font, "+", plusX + AMOUNT_BTN / 2 + 1, rowY + 3, 0xFFFFFFFF);
        graphics.drawCenteredString(font, menu.fluidTarget(entry.id()) + " mB", minusX + AMOUNT_BTN + AMOUNT_TEXT_WIDTH / 2, rowY + 3, 0xFFFFFFFF);
    }

    private void renderFluidList(GuiGraphics graphics) {
        List<FluidFilterEntries.Entry> all = FluidFilterEntries.all();
        Set<String> selected = new HashSet<>(menu.fluidFilter());
        fluidScroll = Math.max(0, Math.min(maxFluidScroll(), fluidScroll));
        boolean scrollbar = fluidRows.size() > FLUID_ROWS;
        int x = leftPos + LIST_X;
        int y = topPos + FLUID_LIST_Y;
        int height = FLUID_ROWS * ROW_HEIGHT;
        graphics.fill(x, y, x + LIST_WIDTH, y + height + 2, 0xFF373737);
        graphics.fill(x + LIST_WIDTH - 1, y + 1, x + LIST_WIDTH, y + height + 2, 0xFFFFFFFF);
        graphics.fill(x, y + height + 1, x + LIST_WIDTH, y + height + 2, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + LIST_WIDTH - 1, y + 1 + height, LIST_BG);
        int rowRight = x + LIST_WIDTH - 1 - (scrollbar ? SCROLLBAR_WIDTH : 0);
        for (int row = 0; row < FLUID_ROWS && fluidScroll + row < fluidRows.size(); row++) {
            FluidFilterEntries.Entry entry = all.get(fluidRows.get(fluidScroll + row));
            boolean on = selected.contains(entry.id());
            int rowY = y + 1 + row * ROW_HEIGHT;
            graphics.fill(x + 1, rowY, rowRight, rowY + ROW_HEIGHT, on ? 0xFF2E7D4F : row % 2 == 0 ? LIST_ROW_BG : LIST_BG);
            if (on) {
                graphics.fill(x + 1, rowY, x + 3, rowY + ROW_HEIGHT, 0xFF7CFFB0);
                graphics.fill(x + 6, rowY + 3, x + 12, rowY + 10, 0xFFFFFFFF);
                graphics.fill(x + 8, rowY + 5, x + 10, rowY + 8, 0xFF2E7D4F);
            }
            if (on && menu.supplyAmounts()) {
                renderAmountControls(graphics, entry, rowRight, rowY);
                graphics.drawString(font, font.plainSubstrByWidth(entry.name().getString(), amountMinusX(rowRight) - (x + 16) - 2), x + 16, rowY + 3, 0xFFFFFFFF, false);
                continue;
            }
            String hint = entry.gas() ? Component.translatable("gui.logicraft.fluid_filter.gas").getString() : entry.id().substring(0, entry.id().indexOf(':'));
            int hintWidth = font.width(hint);
            graphics.drawString(font, font.plainSubstrByWidth(entry.name().getString(), rowRight - x - hintWidth - 22), x + (on ? 16 : 4), rowY + 3, 0xFFFFFFFF, false);
            graphics.drawString(font, hint, rowRight - hintWidth - 3, rowY + 3, on ? 0xFFC8F0D8 : HINT_COLOR, false);
        }
        if (fluidRows.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("gui.logicraft.fluid_filter.none"), x + LIST_WIDTH / 2, y + height / 2 - 3, HINT_COLOR);
        }
        if (scrollbar) {
            int barX = x + LIST_WIDTH - 1 - SCROLLBAR_WIDTH;
            graphics.fill(barX, y + 1, barX + SCROLLBAR_WIDTH, y + 1 + height, 0xFF141414);
            int thumb = Math.max(8, height * FLUID_ROWS / fluidRows.size());
            int thumbY = y + 1 + (height - thumb) * fluidScroll / maxFluidScroll();
            graphics.fill(barX + 1, thumbY, barX + SCROLLBAR_WIDTH - 1, thumbY + thumb, 0xFF8B8B8B);
        }
    }

    private int maxScroll() {
        return Math.max(0, menu.mods().size() - LIST_ROWS);
    }

    private boolean overList(double mouseX, double mouseY) {
        return menu.modLayout() && mouseX >= leftPos + LIST_X && mouseX < leftPos + LIST_X + LIST_WIDTH
                && mouseY >= topPos + LIST_Y && mouseY < topPos + LIST_Y + LIST_ROWS * ROW_HEIGHT + 2;
    }

    /** Where a row's remove button sits, as {@code {x, y}} in screen coordinates. */
    private int[] removeButtonAt(int row, boolean scrollbar) {
        int x = leftPos + LIST_X + LIST_WIDTH - 1 - (scrollbar ? SCROLLBAR_WIDTH : 0) - REMOVE_SIZE - 2;
        return new int[] {x, topPos + LIST_Y + 1 + row * ROW_HEIGHT + 2};
    }

    /** The visible row whose remove button is under the mouse, or -1. */
    private int removeRowAt(double mouseX, double mouseY) {
        int size = menu.mods().size();
        for (int row = 0; row < LIST_ROWS && listScroll + row < size; row++) {
            int[] at = removeButtonAt(row, size > LIST_ROWS);
            if (mouseX >= at[0] && mouseX < at[0] + REMOVE_SIZE && mouseY >= at[1] && mouseY < at[1] + REMOVE_SIZE) {
                return row;
            }
        }
        return -1;
    }

    private boolean showFaceMarkers() {
        return menu.craftingLayout() && !menu.furnaceMode() && (contentsView == null || !contentsView.showing());
    }

    private int markerX(int slot) {
        return ModuleConfigMenu.CRAFT_GRID_X + (slot % 3) * 18 + 10;
    }

    private int markerY(int slot) {
        return ModuleConfigMenu.CRAFT_GRID_Y + (slot / 3) * 18 + 10;
    }

    /** The pattern slot whose small face marker is under the mouse, or -1. */
    private int markerAt(double mouseX, double mouseY) {
        if (!showFaceMarkers()) {
            return -1;
        }
        for (int i = 0; i < ModuleConfig.PATTERN_SLOTS; i++) {
            if (!menu.getSlot(i).getItem().isEmpty() && isHovering(markerX(i), markerY(i), MARKER_SIZE, MARKER_SIZE, mouseX, mouseY)) {
                return i;
            }
        }
        return -1;
    }

    private void drawFaceMarkers(GuiGraphics graphics) {
        if (!showFaceMarkers()) {
            return;
        }
        for (int i = 0; i < ModuleConfig.PATTERN_SLOTS; i++) {
            if (menu.getSlot(i).getItem().isEmpty()) {
                continue;
            }
            int face = menu.patternFace(i);
            int x = markerX(i);
            int y = markerY(i);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            graphics.fill(x, y, x + MARKER_SIZE, y + MARKER_SIZE, face == 0 ? 0xC0373737 : 0xFFB36B00);
            graphics.drawString(font, FACE_LETTERS[face], x + 1, y, face == 0 ? 0xFFA0A0A0 : 0xFFFFFFFF, false);
            graphics.pose().popPose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int marker = button <= 1 ? markerAt(mouseX, mouseY) : -1;
        if (marker >= 0) {
            press(ModuleConfigMenu.BUTTON_PATTERN_FACE + marker + (button == 1 ? 10 : 0));
            return true;
        }
        if (button == 0 && overFluidList(mouseX, mouseY)) {
            int row = ((int) mouseY - (topPos + FLUID_LIST_Y + 1)) / ROW_HEIGHT;
            int rowRight = leftPos + LIST_X + LIST_WIDTH - 1 - (fluidRows.size() > FLUID_ROWS ? SCROLLBAR_WIDTH : 0);
            if (mouseX < rowRight && row >= 0 && fluidScroll + row < fluidRows.size()) {
                int index = fluidRows.get(fluidScroll + row);
                String id = FluidFilterEntries.all().get(index).id();
                if (menu.supplyAmounts() && menu.fluidFilter().contains(id)) {
                    int minusX = amountMinusX(rowRight);
                    int plusX = rowRight - 2 - AMOUNT_BTN;
                    int kind = mouseX >= plusX && mouseX < plusX + AMOUNT_BTN ? 0 : mouseX >= minusX && mouseX < minusX + AMOUNT_BTN ? 1 : -1;
                    if (kind >= 0) {
                        press(ModuleConfigMenu.BUTTON_AMOUNT + index * 4 + kind + (hasShiftDown() ? 2 : 0));
                        return true;
                    }
                }
                press(ModuleConfigMenu.BUTTON_FILTER + index);
                return true;
            }
        }
        if (button == 0 && overList(mouseX, mouseY)) {
            int row = removeRowAt(mouseX, mouseY);
            if (row >= 0) {
                press(ModuleConfigMenu.BUTTON_REMOVE_MOD + listScroll + row);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (overFluidList(mouseX, mouseY) && maxFluidScroll() > 0) {
            fluidScroll = Math.max(0, Math.min(maxFluidScroll(), fluidScroll - (int) Math.signum(scrollY)));
            return true;
        }
        if (overList(mouseX, mouseY) && maxScroll() > 0) {
            listScroll = Math.max(0, Math.min(maxScroll(), listScroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void renderModList(GuiGraphics graphics) {
        List<String> mods = menu.mods();
        listScroll = Math.max(0, Math.min(maxScroll(), listScroll));
        boolean scrollbar = mods.size() > LIST_ROWS;
        int x = leftPos + LIST_X;
        int y = topPos + LIST_Y;
        int height = LIST_ROWS * ROW_HEIGHT;
        graphics.fill(x, y, x + LIST_WIDTH, y + height + 2, 0xFF373737);
        graphics.fill(x + LIST_WIDTH - 1, y + 1, x + LIST_WIDTH, y + height + 2, 0xFFFFFFFF);
        graphics.fill(x, y + height + 1, x + LIST_WIDTH, y + height + 2, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + LIST_WIDTH - 1, y + 1 + height, LIST_BG);
        int textRight = x + LIST_WIDTH - 1 - (scrollbar ? SCROLLBAR_WIDTH : 0) - REMOVE_SIZE - 6;
        for (int row = 0; row < LIST_ROWS && listScroll + row < mods.size(); row++) {
            String namespace = mods.get(listScroll + row);
            int rowY = y + 1 + row * ROW_HEIGHT;
            if (row % 2 == 0) {
                graphics.fill(x + 1, rowY, x + LIST_WIDTH - 1 - (scrollbar ? SCROLLBAR_WIDTH : 0), rowY + ROW_HEIGHT, LIST_ROW_BG);
            }
            String name = ModuleConfig.modDisplayName(namespace);
            int nameWidth = font.width(name);
            graphics.drawString(font, font.plainSubstrByWidth(name, textRight - (x + 4)), x + 4, rowY + 3, 0xFFFFFFFF, false);
            int idX = x + 4 + nameWidth + 5;
            if (!name.equals(namespace) && idX < textRight - 10) {
                graphics.drawString(font, font.plainSubstrByWidth(namespace, textRight - idX), idX, rowY + 3, HINT_COLOR, false);
            }
            int[] at = removeButtonAt(row, scrollbar);
            graphics.fill(at[0] - 1, at[1] - 1, at[0] + REMOVE_SIZE + 1, at[1] + REMOVE_SIZE + 1, 0xFF000000);
            graphics.fill(at[0], at[1], at[0] + REMOVE_SIZE, at[1] + REMOVE_SIZE, REMOVE_BG);
            graphics.drawCenteredString(font, "x", at[0] + REMOVE_SIZE / 2 + 1, at[1] + 1, 0xFFFFFFFF);
        }
        if (mods.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("gui.logicraft.supply_mod.empty"), x + LIST_WIDTH / 2, y + height / 2 - 3, HINT_COLOR);
        }
        if (scrollbar) {
            int barX = x + LIST_WIDTH - 1 - SCROLLBAR_WIDTH;
            graphics.fill(barX, y + 1, barX + SCROLLBAR_WIDTH, y + 1 + height, 0xFF141414);
            int thumb = Math.max(8, height * LIST_ROWS / mods.size());
            int thumbY = y + 1 + (height - thumb) * listScroll / maxScroll();
            graphics.fill(barX + 1, thumbY, barX + SCROLLBAR_WIDTH - 1, thumbY + thumb, 0xFF8B8B8B);
            graphics.fill(barX + 1, thumbY, barX + SCROLLBAR_WIDTH - 2, thumbY + 1, 0xFFDDDDDD);
        }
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
        if (menu.modLayout()) {
            renderModList(graphics);
        }
        if (menu.faceLayout()) {
            renderFluidList(graphics);
        }
        if (contentsView != null) {
            boolean showingContents = contentsView.showing();
            setupWidgets.forEach(widget -> widget.visible = !showingContents);
            contentsView.renderBg(graphics);
            if (showingContents) {
                return;
            }
        }
        if (menu.craftingLayout()) {
            graphics.blit(CRAFTING_SPRITES, leftPos + ARROW_X, topPos + ARROW_Y, 176, 48, 22, 15);
            graphics.blit(CRAFTING_SPRITES, leftPos + TARGET_X, topPos + TARGET_Y, 176, 20, 26, 26);
            ItemStack result = menu.furnaceMode() || menu.targetStack().isEmpty() ? previewResult() : ItemStack.EMPTY;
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
        drawFaceMarkers(graphics);
        if (menu.modLayout()) {
            graphics.drawString(font, Component.translatable(menu.toggleState() ? "gui.logicraft.supply_mod.mode_active" : "gui.logicraft.supply_mod.mode_passive"),
                    LEFT_EDGE, MOD_TOGGLE_Y + 3, HINT_COLOR, false);
            String picked = menu.pickedMod();
            Component slotText = picked == null
                    ? Component.translatable("gui.logicraft.supply_mod.drop_hint").withStyle(style -> style.withColor(HINT_COLOR))
                    : Component.literal(ModuleConfig.modDisplayName(picked));
            graphics.drawString(font, font.substrByWidth(slotText, RIGHT_EDGE - ADD_WIDTH - 4 - MOD_NAME_X).getString(),
                    MOD_NAME_X, ModuleConfigMenu.MOD_SLOT_Y + 5, picked == null ? HINT_COLOR : LABEL_COLOR, false);
            graphics.drawString(font, Component.translatable("gui.logicraft.supply_mod.list"), LEFT_EDGE, LIST_Y - 10, LABEL_COLOR, false);
        }
        if (menu.levelLayout()) {
            int level = menu.level();
            boolean supply = menu.type() == ModuleType.ENERGY_SUPPLY;
            Component value = level == 0
                    ? Component.translatable(supply ? "gui.logicraft.energy_level.supply_off" : "gui.logicraft.energy_level.charger_off")
                    : supply ? Component.translatable("gui.logicraft.energy_level.supply", String.format(Locale.ROOT, "%,d", level * ModuleConfig.SUPPLY_LEVEL_UNIT_RF))
                    : Component.translatable("gui.logicraft.energy_level.charger", level);
            graphics.drawString(font, value, LEFT_EDGE, 22, LABEL_COLOR, false);
        }
        if (menu.faceLayout()) {
            graphics.drawString(font, Component.translatable("gui.logicraft.fluid_filter.selected", menu.fluidFilter().size()),
                    FACE_X + 3 * FACE_CELL + 6, FACE_Y + 2, 0xFF2E7D4F, false);
            graphics.drawString(font, Component.translatable("gui.logicraft.fluid_face.title"), FACE_X + 3 * FACE_CELL + 6, FACE_Y + 18, LABEL_COLOR, false);
            graphics.drawString(font, faceName(menu.faceState()).copy().withStyle(style -> style.withColor(0x2E9C8A)), FACE_X + 3 * FACE_CELL + 6, FACE_Y + 30, LABEL_COLOR, false);
        }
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
        if (menu.modLayout() && overList(mouseX, mouseY) && removeRowAt(mouseX, mouseY) >= 0) {
            graphics.renderTooltip(font, Component.translatable("gui.logicraft.supply_mod.remove"), mouseX, mouseY);
        }
        if (contentsView != null) {
            contentsView.renderTooltip(graphics, mouseX, mouseY);
        }
        int marker = markerAt(mouseX, mouseY);
        if (marker >= 0) {
            graphics.renderComponentTooltip(font, List.of(
                    Component.translatable("gui.logicraft.crafting.pattern_face", Component.translatable("gui.logicraft.fluid_face." + FACE_KEYS[menu.patternFace(marker)])),
                    Component.translatable("gui.logicraft.crafting.pattern_face_hint").withStyle(net.minecraft.ChatFormatting.GRAY)), mouseX, mouseY);
        }
        if (menu.craftingLayout() && (contentsView == null || !contentsView.showing())) {
            if ((menu.furnaceMode() || menu.targetStack().isEmpty()) && isHovering(TARGET_X + 5, TARGET_Y + 5, 16, 16, mouseX, mouseY)) {
                CraftingPipeScreen.renderTargetTooltip(graphics, font, previewResult(), menu.furnaceMode(), mouseX, mouseY);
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
    private static Component faceName(int value) {
        return Component.translatable(value == 0 ? "gui.logicraft.fluid_face.auto" : "gui.logicraft.fluid_face." + net.minecraft.core.Direction.from3DDataValue(value - 1).getName());
    }

    /** One square of the unfolded-cube picker: Auto in the middle, the six faces around it. */
    private final class FaceCell extends AbstractWidget {
        private final int value;

        FaceCell(int value) {
            super(leftPos + FACE_X + FACE_COLUMNS[value] * FACE_CELL, topPos + FACE_Y + FACE_ROWS[value] * FACE_CELL, FACE_CELL, FACE_CELL, faceName(value));
            this.value = value;
            setTooltip(Tooltip.create(Component.translatable(value == 0 ? "gui.logicraft.fluid_face.auto_tooltip" : "gui.logicraft.fluid_face.tooltip", faceName(value))));
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            press(ModuleConfigMenu.BUTTON_FACE + value);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean selected = menu.faceState() == value;
            graphics.fill(getX(), getY(), getX() + width, getY() + height, 0xFF000000);
            graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1,
                    selected ? 0xFF2E9C8A : isHoveredOrFocused() ? 0xFF5A5A5A : SELECTED_COLOR);
            String letter = value == 0 ? "A" : faceName(value).getString().substring(0, 1);
            graphics.drawCenteredString(font, letter, getX() + width / 2, getY() + (height - 8) / 2 + 1, 0xFFFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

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
