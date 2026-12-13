package net.okkara.logicraft.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.MaskCardItem;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.item.module.LogicCardConfig;
import net.okkara.logicraft.menu.LogicCardMenu;

import java.util.UUID;

/**
 * The Redstone Logic Card: per row a key, a Mask Card and a strip of 16 cells (levels 0-15). A cell glows red when the mask
 * switches that level on, and is outlined while the key is at that level. Combine joins the rows with a gate into one
 * output; Split sorts the row 0 key into one output per row.
 */
public class LogicCardScreen extends AbstractContainerScreen<LogicCardMenu> {

    private static final int ROWS = LogicCardMenu.ROWS;
    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final int ROW_BG = 0xFF1C1C1C;
    private static final int DIM = 0xFFB0B0B0;
    private static final int CHANNEL_COLOR = 0xFFFF6A5E;
    private static final int CELLS_X = 54;
    private static final int CELL_PITCH = 7;
    private static final int LAMP_X = 170;
    private static final int BOTTOM_Y = 128;
    private static final int OUTPUT_Y = LogicCardMenu.COMBINE_OUT_Y;

    private final Button[] modeButtons = new Button[2];
    private final Button[] gateButtons = new Button[3];
    private Button notButton;

    public LogicCardScreen(LogicCardMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 224;
        this.imageHeight = 256;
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
        modeButtons[0] = add(8, 15, 50, 13, Component.translatable("gui.logicraft.logic_card.combine"), LogicCardMenu.BUTTON_MODE_BASE);
        modeButtons[1] = add(60, 15, 40, 13, Component.translatable("gui.logicraft.logic_card.split"), LogicCardMenu.BUTTON_MODE_BASE + 1);
        String[] gates = {"and", "or", "xor"};
        for (int i = 0; i < 3; i++) {
            gateButtons[i] = add(36 + i * 30, BOTTOM_Y, 28, 13, Component.translatable("gui.logicraft.redstone_module.gate_" + gates[i]),
                    LogicCardMenu.BUTTON_GATE_BASE + i);
        }
        notButton = add(130, BOTTOM_Y, 30, 13, Component.translatable("gui.logicraft.redstone_module.not"), LogicCardMenu.BUTTON_NOT);
        if (menu.inPipe()) {
            add(imageWidth - 40, 3, 34, 12, Component.translatable("gui.logicraft.module.back"), LogicCardMenu.BUTTON_BACK);
        }
        add(120, OUTPUT_Y + 3, 12, 11, Component.literal("-"), LogicCardMenu.BUTTON_LEVEL_DOWN);
        add(190, OUTPUT_Y + 3, 12, 11, Component.literal("+"), LogicCardMenu.BUTTON_LEVEL_UP);
    }

    private ItemStack maskCard(int row) {
        return menu.slots.get(LogicCardConfig.MASK_BASE + row).getItem();
    }

    private int maskOf(int row) {
        ItemStack card = maskCard(row);
        return card.getItem() instanceof MaskCardItem ? MaskCardItem.mask(card) : LogicCardConfig.NO_MASK;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        for (int i = 0; i < ROWS; i++) {
            int y = LogicCardMenu.ROW_Y + i * LogicCardMenu.ROW_PITCH;
            graphics.fill(leftPos + 6, topPos + y - 2, leftPos + imageWidth - 6, topPos + y + 20, ROW_BG);
        }
        graphics.fill(leftPos + 6, topPos + BOTTOM_Y - 3, leftPos + imageWidth - 6, topPos + imageHeight - 96, ROW_BG);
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

    private void strip(GuiGraphics graphics, int y, int mask, int level, boolean keyed) {
        for (int c = 0; c < MaskCardItem.LEVELS; c++) {
            int x = leftPos + CELLS_X + c * CELL_PITCH;
            boolean on = MaskCardItem.accepts(mask, c);
            graphics.fill(x, topPos + y + 1, x + 6, topPos + y + 15, on ? 0xFFC8322D : 0xFF2C1A1A);
            if (keyed && c == level) {
                graphics.renderOutline(x - 1, topPos + y, 8, 16, 0xFFFFFFFF);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean split = menu.isSplit();
        modeButtons[0].active = split;
        modeButtons[1].active = !split;
        for (int i = 0; i < 3; i++) {
            gateButtons[i].visible = !split;
            gateButtons[i].active = i != menu.gate();
        }
        notButton.visible = !split;
        notButton.setMessage(Component.translatable("gui.logicraft.redstone_module.not")
                .withStyle(menu.invertOutput() ? ChatFormatting.RED : ChatFormatting.WHITE));
        super.render(graphics, mouseX, mouseY, partialTick);

        graphics.drawString(font, "0", leftPos + CELLS_X, topPos + 22, DIM, false);
        graphics.drawString(font, "15", leftPos + CELLS_X + 15 * CELL_PITCH - 6, topPos + 22, DIM, false);
        if (split) {
            graphics.drawString(font, Component.translatable("gui.logicraft.logic_card.out"), leftPos + LogicCardMenu.SPLIT_OUT_X, topPos + 22, DIM, false);
        }
        for (int i = 0; i < ROWS; i++) {
            int y = LogicCardMenu.ROW_Y + i * LogicCardMenu.ROW_PITCH;
            int source = split ? 0 : i;
            boolean keyed = menu.slots.get(LogicCardConfig.KEY_BASE + source).hasItem();
            strip(graphics, y, maskOf(i), menu.inputLevel(source), keyed);
            lamp(graphics, LAMP_X, y + 4, keyed && menu.rowOn(i));
            if (split && i > 0) {
                graphics.drawString(font, "<", leftPos + LogicCardMenu.KEY_X + 6, topPos + y + 5, 0xFF6E6E6E, false);
            }
        }

        if (split) {
            graphics.drawString(font, Component.translatable("gui.logicraft.logic_card.split_hint"), leftPos + 10, topPos + BOTTOM_Y + 3, DIM, false);
        } else {
            graphics.drawString(font, Component.translatable("gui.logicraft.logic_card.join"), leftPos + 10, topPos + BOTTOM_Y + 3, DIM, false);
            Slot out = menu.slots.get(LogicCardConfig.COMBINE_OUT);
            UUID channel = SignalLink.get(out.getItem());
            Component text = !out.hasItem() ? Component.translatable("gui.logicraft.redstone_module.insert_blank") : Component.literal("#" + SignalLink.shortId(channel));
            graphics.drawString(font, text, leftPos + 30, topPos + OUTPUT_Y + 5, out.hasItem() ? CHANNEL_COLOR : 0xFF6E6E6E, false);
            lamp(graphics, 206, OUTPUT_Y + 5, menu.combinedOn());
        }
        graphics.drawString(font, Component.translatable("gui.logicraft.redstone_module.level", menu.outputLevel()), leftPos + 135, topPos + OUTPUT_Y + 5, 0xFFE0E0E0, false);

        renderTooltip(graphics, mouseX, mouseY);
    }
}
