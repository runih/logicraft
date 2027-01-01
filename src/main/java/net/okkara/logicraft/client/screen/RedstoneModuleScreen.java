package net.okkara.logicraft.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.item.module.RedstoneModuleConfig;
import net.okkara.logicraft.menu.RedstoneModuleMenu;

import java.util.UUID;

/** The Redstone module's settings: gate selector, one row per input (key, live level, NOT and threshold) and the output key with its fixed level. */
public class RedstoneModuleScreen extends AbstractContainerScreen<RedstoneModuleMenu> {

    private static final int INPUTS = RedstoneModuleMenu.INPUTS;
    private static final String[] LETTERS = {"A", "B", "C", "D"};

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int ROW_BG = 0xFF1C1C1C;
    private static final int CELL_OFF = 0xFF3A1A1A;
    private static final int CHANNEL_COLOR = 0xFFFF6A5E;
    private static final int DIM = 0xFFB0B0B0;

    private static final int ROW_X = 6;
    private static final int GAUGE_X = 30;
    private static final int NOT_X = 130;
    private static final int LOWER_X = 158;
    private static final int RAISE_X = 198;
    private static final int OUTPUT_PANEL_Y = 152;

    private final Button[] gateButtons = new Button[3];
    private Button notOutButton;
    private final Button[] notButtons = new Button[INPUTS];
    private final Button[] lowerButtons = new Button[INPUTS];
    private final Button[] raiseButtons = new Button[INPUTS];
    private final Button[] sideButtons = new Button[RedstoneModuleConfig.SIDES];
    private Button simpleTab;
    private Button advancedTab;
    private Button levelDown;
    private Button levelUp;
    private boolean tabChosen;

    public RedstoneModuleScreen(RedstoneModuleMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 224;
        this.imageHeight = 278;
    }

    private void press(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    private Button add(int x, int y, int w, int h, Component label, int id) {
        return addRenderableWidget(Button.builder(label, button -> press(id)).bounds(leftPos + x, topPos + y, w, h).build());
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelY = 9999;
        String[] gates = {"and", "or", "xor"};
        for (int i = 0; i < 3; i++) {
            gateButtons[i] = add(56 + i * 30, 15, 28, 13, Component.translatable("gui.logicraft.redstone_module.gate_" + gates[i]),
                    RedstoneModuleMenu.BUTTON_GATE_BASE + i);
        }
        notOutButton = add(152, 15, 40, 13, Component.translatable("gui.logicraft.redstone_module.not_out"), RedstoneModuleMenu.BUTTON_NOT_OUT);
        for (int i = 0; i < INPUTS; i++) {
            int y = RedstoneModuleMenu.INPUT_SLOT_Y + i * RedstoneModuleMenu.INPUT_ROW_PITCH;
            int base = RedstoneModuleMenu.BUTTON_INPUT_BASE + i * RedstoneModuleMenu.INPUT_BUTTONS;
            notButtons[i] = add(NOT_X, y + 1, 24, 14, Component.translatable("gui.logicraft.redstone_module.not"), base + RedstoneModuleMenu.INPUT_INVERT);
            lowerButtons[i] = add(LOWER_X, y + 1, 12, 14, Component.literal("<"), base + RedstoneModuleMenu.INPUT_LOWER);
            raiseButtons[i] = add(RAISE_X, y + 1, 12, 14, Component.literal(">"), base + RedstoneModuleMenu.INPUT_RAISE);
        }
        if (menu.inPipe()) {
            add(imageWidth - 40, 3, 34, 12, Component.translatable("gui.logicraft.module.back"), RedstoneModuleMenu.BUTTON_BACK);
        }
        levelDown = add(30, OUTPUT_PANEL_Y + 24, 12, 11, Component.literal("-"), RedstoneModuleMenu.BUTTON_LEVEL_DOWN);
        levelUp = add(100, OUTPUT_PANEL_Y + 24, 12, 11, Component.literal("+"), RedstoneModuleMenu.BUTTON_LEVEL_UP);
        for (int side = 0; side < sideButtons.length; side++) {
            sideButtons[side] = add(8 + side % 3 * 70, 88 + side / 3 * 20, 66, 16, Component.empty(), RedstoneModuleMenu.BUTTON_SIDE_BASE + side);
        }
        simpleTab = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.redstone_module.tab_simple"), b -> selectTab(false))
                .bounds(leftPos, topPos - 15, 60, 14).build());
        advancedTab = addRenderableWidget(Button.builder(Component.translatable("gui.logicraft.redstone_module.tab_advanced"), b -> selectTab(true))
                .bounds(leftPos + 62, topPos - 15, 60, 14).build());
    }

    private void selectTab(boolean advanced) {
        menu.showAdvanced(advanced);
        press(advanced ? RedstoneModuleMenu.BUTTON_TAB_ADVANCED : RedstoneModuleMenu.BUTTON_TAB_SIMPLE);
    }

    private Slot inputSlot(int index) {
        return menu.slots.get(index);
    }

    private boolean keyed(int index) {
        return inputSlot(index).hasItem();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

        if (menu.advanced()) {
            for (int i = 0; i < INPUTS; i++) {
                int y = RedstoneModuleMenu.INPUT_SLOT_Y + i * RedstoneModuleMenu.INPUT_ROW_PITCH;
                graphics.fill(leftPos + ROW_X, topPos + y - 2, leftPos + imageWidth - ROW_X, topPos + y + 18, ROW_BG);
            }
            graphics.fill(leftPos + ROW_X, topPos + OUTPUT_PANEL_Y, leftPos + imageWidth - ROW_X, topPos + OUTPUT_PANEL_Y + 38, ROW_BG);
        } else {
            graphics.fill(leftPos + ROW_X, topPos + RedstoneModuleMenu.PASS_SLOT_Y - 3, leftPos + imageWidth - ROW_X, topPos + RedstoneModuleMenu.PASS_SLOT_Y + 19, ROW_BG);
        }

        for (Slot slot : menu.slots) {
            if (!slot.isActive()) {
                continue;
            }
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF8B8B8B);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF373737);
        }
    }

    private void lamp(GuiGraphics graphics, int x, int y, boolean on) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + 8, topPos + y + 8, 0xFF141414);
        graphics.fill(leftPos + x + 1, topPos + y + 1, leftPos + x + 7, topPos + y + 7, on ? 0xFFFF463C : 0xFF461414);
        if (on) {
            graphics.fill(leftPos + x + 2, topPos + y + 2, leftPos + x + 4, topPos + y + 4, 0xFFFFD2C8);
        }
    }

    private Component channelText(UUID channel, String prefix) {
        return channel == null
                ? Component.translatable("gui.logicraft.redstone_module.no_key").withColor(0xFF6E6E6E)
                : Component.literal(prefix + "#" + SignalLink.shortId(channel));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!tabChosen) {
            tabChosen = true;
            boolean configured = false;
            for (int i = 0; i < INPUTS; i++) {
                configured |= keyed(i);
            }
            selectTab(configured);
        }
        boolean advanced = menu.advanced();
        simpleTab.active = advanced;
        advancedTab.active = !advanced;
        for (Button button : gateButtons) {
            button.visible = advanced;
        }
        notOutButton.visible = advanced;
        levelDown.visible = advanced;
        levelUp.visible = advanced;
        for (int side = 0; side < sideButtons.length; side++) {
            sideButtons[side].visible = !advanced;
            sideButtons[side].setMessage(Component.translatable("gui.logicraft.redstone_module.side_" + side)
                    .withStyle(menu.passesTo(side) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        if (!advanced) {
            for (int i = 0; i < INPUTS; i++) {
                notButtons[i].visible = false;
                lowerButtons[i].visible = false;
                raiseButtons[i].visible = false;
            }
            super.render(graphics, mouseX, mouseY, partialTick);
            renderSimple(graphics);
            renderTooltip(graphics, mouseX, mouseY);
            return;
        }
        int gate = menu.gate();
        for (int i = 0; i < 3; i++) {
            gateButtons[i].active = i != gate;
        }
        notOutButton.active = true;
        notOutButton.setMessage(Component.translatable("gui.logicraft.redstone_module.not_out")
                .withStyle(menu.invertOutput() ? ChatFormatting.RED : ChatFormatting.WHITE));
        for (int i = 0; i < INPUTS; i++) {
            boolean keyed = keyed(i);
            notButtons[i].visible = keyed;
            lowerButtons[i].visible = keyed;
            raiseButtons[i].visible = keyed;
            notButtons[i].setMessage(Component.translatable("gui.logicraft.redstone_module.not")
                    .withStyle(menu.isInverted(i) ? ChatFormatting.RED : ChatFormatting.GRAY));
        }
        super.render(graphics, mouseX, mouseY, partialTick);

        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.combine"), leftPos + 8, topPos + 18, DIM, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.inputs"), leftPos + 8, topPos + 31, DIM, false);

        for (int i = 0; i < INPUTS; i++) {
            int y = RedstoneModuleMenu.INPUT_SLOT_Y + i * RedstoneModuleMenu.INPUT_ROW_PITCH;
            if (!keyed(i)) {
                graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.insert_key"), leftPos + GAUGE_X, topPos + y + 4, 0xFF6E6E6E, false);
                continue;
            }
            UUID channel = SignalLink.get(inputSlot(i).getItem());
            graphics.drawString(font, channelText(channel, LETTERS[i] + "  "), leftPos + GAUGE_X, topPos + y, CHANNEL_COLOR, false);
            int level = menu.inputLevel(i);
            for (int c = 0; c < 15; c++) {
                int x = leftPos + GAUGE_X + c * 4;
                int color = c < level ? 0xFF000000 | 0xFF << 16 | (0x40 + c * 4) << 8 | 0x30 : CELL_OFF;
                graphics.fill(x, topPos + y + 10, x + 3, topPos + y + 17, color);
            }
            lamp(graphics, 96, y + 8, menu.isSatisfied(i));
            graphics.drawString(font, Component.literal(">= " + menu.threshold(i)), leftPos + LOWER_X + 15, topPos + y + 5, 0xFFE0E0E0, false);
        }

        int formulaY = RedstoneModuleMenu.INPUT_SLOT_Y + INPUTS * RedstoneModuleMenu.INPUT_ROW_PITCH + 3;
        graphics.drawString(font, formula(), leftPos + 8, topPos + formulaY, 0xFFE0E0E0, false);
        graphics.drawString(font, result(), leftPos + 8, topPos + formulaY + 10, DIM, false);

        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.output"), leftPos + 10, topPos + OUTPUT_PANEL_Y + 3, DIM, false);
        UUID outChannel = SignalLink.get(inputSlot(INPUTS).getItem());
        Component outText = inputSlot(INPUTS).hasItem() ? channelText(outChannel, "") : Component.translatable("gui.logicraft.redstone_module.insert_blank");
        graphics.drawString(font, outText, leftPos + GAUGE_X, topPos + OUTPUT_PANEL_Y + 14, inputSlot(INPUTS).hasItem() ? CHANNEL_COLOR : 0xFF6E6E6E, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.level", menu.outputLevel()),
                leftPos + 45, topPos + OUTPUT_PANEL_Y + 26, 0xFFE0E0E0, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.output_lamp"), leftPos + imageWidth - 80, topPos + OUTPUT_PANEL_Y + 14, DIM, false);
        lamp(graphics, imageWidth - 24, OUTPUT_PANEL_Y + 13, menu.isOn());

        renderTooltip(graphics, mouseX, mouseY);
    }

    private void renderSimple(GuiGraphics graphics) {
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.simple_title"), leftPos + 8, topPos + 22, DIM, false);
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.simple_key"), leftPos + 8, topPos + 33, DIM, false);
        Slot passSlot = menu.slots.get(RedstoneModuleConfig.PASS_SLOT);
        if (passSlot.hasItem()) {
            graphics.drawString(font, channelText(SignalLink.get(passSlot.getItem()), ""), leftPos + GAUGE_X, topPos + RedstoneModuleMenu.PASS_SLOT_Y - 1, CHANNEL_COLOR, false);
            int level = menu.passLevel();
            for (int c = 0; c < 15; c++) {
                int x = leftPos + GAUGE_X + c * 4;
                int color = c < level ? 0xFF000000 | 0xFF << 16 | (0x40 + c * 4) << 8 | 0x30 : CELL_OFF;
                graphics.fill(x, topPos + RedstoneModuleMenu.PASS_SLOT_Y + 9, x + 3, topPos + RedstoneModuleMenu.PASS_SLOT_Y + 16, color);
            }
            graphics.drawString(font, Component.literal(String.valueOf(level)), leftPos + GAUGE_X + 64, topPos + RedstoneModuleMenu.PASS_SLOT_Y + 8, 0xFFE0E0E0, false);
        } else {
            graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.insert_key"), leftPos + GAUGE_X, topPos + RedstoneModuleMenu.PASS_SLOT_Y + 4, 0xFF6E6E6E, false);
        }
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.simple_sides"), leftPos + 8, topPos + 76, DIM, false);
        graphics.drawWordWrap(font, Component.translatable("gui.logicraft.redstone_module.simple_hint"), leftPos + 8, topPos + 130, imageWidth - 16, 0xFF8A8A8A);
    }

    /** "A AND (NOT B) AND C", with a threshold shown when it is above 1 and the whole thing wrapped when the output is inverted. */
    private Component formula() {
        String word = Component.translatable("gui.logicraft.redstone_module.gate_" + new String[]{"and", "or", "xor"}[menu.gate()]).getString();
        String not = Component.translatable("gui.logicraft.redstone_module.not").getString();
        StringBuilder text = new StringBuilder();
        int terms = 0;
        for (int i = 0; i < INPUTS; i++) {
            if (!keyed(i)) {
                continue;
            }
            String term = LETTERS[i] + (menu.threshold(i) > 1 ? " >= " + menu.threshold(i) : "");
            if (menu.isInverted(i)) {
                term = "(" + not + " " + term + ")";
            }
            text.append(terms++ > 0 ? " " + word + " " : "").append(term);
        }
        if (terms == 0) {
            return Component.translatable("gui.logicraft.redstone_module.no_inputs");
        }
        return Component.literal(menu.invertOutput() ? not + " (" + text + ")" : text.toString());
    }

    private Component result() {
        int active = 0;
        int satisfied = 0;
        for (int i = 0; i < INPUTS; i++) {
            if (keyed(i)) {
                active++;
                if (menu.isSatisfied(i)) {
                    satisfied++;
                }
            }
        }
        MutableComponent state = Component.translatable(menu.isOn() ? "gui.logicraft.redstone_module.result_on" : "gui.logicraft.redstone_module.result_off");
        return Component.literal("= ").append(state).append(Component.translatable("gui.logicraft.redstone_module.satisfied", satisfied, active));
    }
}
