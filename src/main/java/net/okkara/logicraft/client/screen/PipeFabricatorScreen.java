package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.menu.AbstractFabricatorMenu;
import net.okkara.logicraft.menu.PipeFabricatorMenu;
import net.okkara.logicraft.recipe.PipeFabricatorRecipe;

/** GUI for the Pipe Fabricator; all shared behaviour lives in {@link AbstractFabricatorScreen}. */
public class PipeFabricatorScreen extends AbstractFabricatorScreen<PipeFabricatorRecipe, PipeFabricatorMenu> {

    public PipeFabricatorScreen(PipeFabricatorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected int craftButtonX() {
        return 100;
    }

    @Override
    protected int craftButtonY() {
        return 46;
    }

    @Override
    protected int craftButtonWidth() {
        return 92;
    }

    @Override
    protected void renderCraftAreaDecorations(GuiGraphics graphics) {
        int centerX = leftPos + AbstractFabricatorMenu.RIGHT_SHIFT + 163;
        int centerY = topPos + 28;
        graphics.drawCenteredString(font, "=>", centerX, centerY, 0xFFFFFFFF);
    }
}
