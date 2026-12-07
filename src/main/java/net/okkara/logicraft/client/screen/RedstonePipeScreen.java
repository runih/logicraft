package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.okkara.logicraft.blockentity.pipe.RedstonePipeBlockEntity;
import net.okkara.logicraft.menu.RedstonePipeMenu;

/** Flat-fill GUI like the Redstone Link's, with one row per side of the pipe. */
public class RedstonePipeScreen extends AbstractContainerScreen<RedstonePipeMenu> {

    private static final int PANEL_BG = 0xC0101010;
    private static final int PANEL_BORDER = 0xFF3A3A3A;
    private static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};

    private final Button[] modeButtons = new Button[6];

    public RedstonePipeScreen(RedstonePipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 234;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 141;
        for (int side = 0; side < 6; side++) {
            int index = side;
            modeButtons[side] = addRenderableWidget(Button.builder(Component.empty(),
                            button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index))
                    .bounds(leftPos + 44, topPos + RedstonePipeMenu.ROW_Y + side * RedstonePipeMenu.ROW_STEP - 1, 50, 18)
                    .build());
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BG);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + 1, PANEL_BORDER);
        graphics.fill(leftPos, topPos + imageHeight - 1, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos, topPos, leftPos + 1, topPos + imageHeight, PANEL_BORDER);
        graphics.fill(leftPos + imageWidth - 1, topPos, leftPos + imageWidth, topPos + imageHeight, PANEL_BORDER);

        for (Slot slot : menu.slots) {
            if (!slot.isActive()) {
                continue;
            }
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF8B8B8B);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF373737);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (int side = 0; side < 6; side++) {
            int mode = menu.mode(side);
            int y = topPos + RedstonePipeMenu.ROW_Y + side * RedstonePipeMenu.ROW_STEP;
            modeButtons[side].setMessage(Component.translatable("gui.logicraft.redstone_pipe.mode_" + mode));
            modeButtons[side].active = !menu.slots.get(side).hasItem();
            graphics.drawString(font, Component.translatable("gui.logicraft.redstone_pipe.side_" + SIDES[side]), leftPos + 8, y + 4, 0xFFB0B0B0, false);
            if (mode != RedstonePipeBlockEntity.OFF) {
                int level = menu.level(side);
                int lamp = level > 0 ? 0xFF000000 | (0x80 + level * 8) << 16 | (0x10 + level * 2) << 8 | 0x10 : 0xFF3A1A1A;
                graphics.fill(leftPos + 118, y + 1, leftPos + 129, y + 15, 0xFF8B8B8B);
                graphics.fill(leftPos + 119, y + 2, leftPos + 128, y + 14, lamp);
                graphics.drawString(font, Integer.toString(level), leftPos + 133, y + 4, 0xFFE0E0E0, false);
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
