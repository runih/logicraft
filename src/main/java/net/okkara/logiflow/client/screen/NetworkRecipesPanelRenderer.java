package net.okkara.logiflow.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.logistics.NetworkRecipe;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Draws the "if you put this in, this is what comes out" recipes list shared by {@link
 * WithdrawPipeScreen} and {@link ImprovedCraftingGridScreen} — one row per {@link NetworkRecipe},
 * each ingredient icon followed by an arrow then the result icon, no name text (same minimalist
 * convention the item grid already uses — hover for a tooltip instead). Kept as a static helper
 * rather than a common base screen class for the same reason {@link PipeInfoPanelRenderer} is:
 * the two screens it's shared across extend {@code AbstractContainerScreen} over unrelated menu
 * types, so there's no common superclass to hang this off of.
 */
final class NetworkRecipesPanelRenderer {

    static final int ROW_HEIGHT = 20;
    private static final int ICON_SPACING = 18;
    private static final int MAX_INGREDIENT_ICONS = 4;
    private static final int ARROW_GAP = 14;

    static int visibleRows(int areaHeight) {
        return Math.max(1, areaHeight / ROW_HEIGHT);
    }

    static int maxScroll(List<NetworkRecipe> recipes, int areaHeight) {
        return Math.max(0, recipes.size() - visibleRows(areaHeight));
    }

    /** Row index under the cursor, or -1 if the cursor isn't over any row (including past the list's end). */
    static int rowAt(int x, int y, int width, int height, int mouseX, int mouseY, int scrollOffset, List<NetworkRecipe> recipes) {
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + height) {
            return -1;
        }
        int row = scrollOffset + (mouseY - y) / ROW_HEIGHT;
        return row < recipes.size() ? row : -1;
    }

    /**
     * Renders every visible row and, if the cursor is over one, its tooltip (whichever icon —
     * ingredient or result — the cursor happens to be directly over).
     */
    static void render(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                        List<NetworkRecipe> recipes, int scrollOffset, int mouseX, int mouseY) {
        int rows = visibleRows(height);
        ItemStack hovered = null;
        for (int row = 0; row < rows; row++) {
            int index = scrollOffset + row;
            if (index >= recipes.size()) {
                break;
            }
            NetworkRecipe recipe = recipes.get(index);
            int rowY = y + row * ROW_HEIGHT;

            int iconX = x;
            int shown = Math.min(recipe.ingredients().size(), MAX_INGREDIENT_ICONS);
            for (int i = 0; i < shown; i++) {
                ItemStack ingredient = recipe.ingredients().get(i);
                graphics.renderItem(ingredient, iconX, rowY);
                if (isOver(iconX, rowY, mouseX, mouseY)) {
                    hovered = ingredient;
                }
                iconX += ICON_SPACING;
            }
            if (recipe.ingredients().size() > MAX_INGREDIENT_ICONS) {
                graphics.drawString(font, "+" + (recipe.ingredients().size() - MAX_INGREDIENT_ICONS), iconX, rowY + 4, 0xA0A0A0, false);
            }

            int arrowX = x + MAX_INGREDIENT_ICONS * ICON_SPACING;
            graphics.drawString(font, "→", arrowX, rowY + 4, 0xA0A0A0, false);

            int resultX = arrowX + ARROW_GAP;
            graphics.renderItem(recipe.result(), resultX, rowY);
            if (isOver(resultX, rowY, mouseX, mouseY)) {
                hovered = recipe.result();
            }
        }
        if (hovered != null) {
            graphics.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }

    private static boolean isOver(int iconX, int iconY, int mouseX, int mouseY) {
        return mouseX >= iconX && mouseX < iconX + 16 && mouseY >= iconY && mouseY < iconY + 16;
    }

    @Nullable
    static Component noRecipesLabel(List<NetworkRecipe> recipes) {
        return recipes.isEmpty() ? Component.translatable("gui.logiflow.withdraw_pipe.no_recipes") : null;
    }

    private NetworkRecipesPanelRenderer() {
    }
}
