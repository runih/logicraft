package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.menu.AbstractFabricatorMenu;
import net.okkara.logicraft.menu.ModuleFabricatorMenu;
import net.okkara.logicraft.recipe.ModuleFabricatorRecipe;

/** GUI for the Module Fabricator; all shared behaviour lives in {@link AbstractFabricatorScreen}. */
public class ModuleFabricatorScreen extends AbstractFabricatorScreen<ModuleFabricatorRecipe, ModuleFabricatorMenu> {

    public ModuleFabricatorScreen(ModuleFabricatorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected int craftButtonX() {
        return 146;
    }

    @Override
    protected int craftButtonY() {
        return 46;
    }

    @Override
    protected int craftButtonWidth() {
        return 46;
    }

    @Override
    protected void renderCraftAreaDecorations(GuiGraphics graphics) {
        drawDownArrow(graphics, leftPos + AbstractFabricatorMenu.RIGHT_SHIFT + 128, topPos + 74, 0xFFC0C0C0);
    }

    private void drawDownArrow(GuiGraphics graphics, int centerX, int topY, int color) {
        for (int row = 0; row < 5; row++) {
            int halfWidth = 4 - row;
            int y = topY + row * 2;
            graphics.fill(centerX - halfWidth, y, centerX + halfWidth + 1, y + 2, color);
        }
    }
}
