package net.okkara.logicraft.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.blockentity.pipe.CraftingContents;
import net.okkara.logicraft.menu.CraftingContentsLink;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The Contents tab shared by the Crafting pipe and Crafting module screens: two tabs on the panel's
 * left edge ("Setup" and "Contents"), and while Contents is selected a list of what the crafter is
 * holding plus a "Send all to network" button, drawn over the recipe setup area (which the screen
 * hides, along with its phantom slots, while {@link #showing}).
 */
final class CraftingContentsView {

    private static final int LEFT_EDGE = 8;
    private static final int RIGHT_EDGE = 169;
    private static final int LIST_Y = 24;
    private static final int LIST_HEIGHT = 56;
    private static final int COLUMNS = 8;
    private static final int ROWS = 3;
    private static final int CELL = 18;
    private static final int TAB_WIDTH = 24;
    private static final int TAB_HEIGHT = 26;
    private static final int TAB_OVERLAP = 2;
    private static final int TAB_Y = 6;
    private static final int SEND_Y = 84;
    private static final int ROW_HEIGHT = 18;
    private static final int LIST_BG = 0xFF202020;
    private static final int HINT_COLOR = 0xFF909090;

    private final CraftingContentsLink link;
    private final int containerId;
    private final Font font;
    private Button sendButton;
    private int left;
    private int top;

    private final boolean withExtensions;
    private final List<Button> linkButtons = new ArrayList<>();

    CraftingContentsView(CraftingContentsLink link, int containerId, Font font, boolean withExtensions) {
        this.link = link;
        this.containerId = containerId;
        this.font = font;
        this.withExtensions = withExtensions;
    }

    boolean showing() {
        return link.showing();
    }

    /** The widgets to add to the screen: both tabs and the send button. */
    List<AbstractWidget> widgets(int leftPos, int topPos) {
        this.left = leftPos;
        this.top = topPos;
        List<AbstractWidget> widgets = new ArrayList<>();
        widgets.add(new TabButton(leftPos - TAB_WIDTH + TAB_OVERLAP, topPos + TAB_Y, Tab.SETUP, Items.CRAFTING_TABLE,
                Component.translatable("gui.logicraft.crafting_contents.tab_setup")));
        widgets.add(new TabButton(leftPos - TAB_WIDTH + TAB_OVERLAP, topPos + TAB_Y + TAB_HEIGHT + 2, Tab.CONTENTS, Items.CHEST,
                Component.translatable("gui.logicraft.crafting_contents.tab_contents")));
        if (withExtensions) {
            widgets.add(new TabButton(leftPos - TAB_WIDTH + TAB_OVERLAP, topPos + TAB_Y + 2 * (TAB_HEIGHT + 2), Tab.EXTENSIONS, Items.HOPPER,
                    Component.translatable("gui.logicraft.crafting_contents.tab_extensions")));
            for (int i = 0; i < CraftingContentsLink.MAX_EXTENSIONS; i++) {
                int index = i;
                Button button = Button.builder(Component.empty(), btn -> press(CraftingContentsLink.BUTTON_TOGGLE_BASE + index))
                        .bounds(leftPos + RIGHT_EDGE - 44, topPos + LIST_Y + 1 + i * ROW_HEIGHT, 44, ROW_HEIGHT - 2).build();
                button.visible = false;
                linkButtons.add(button);
                widgets.add(button);
            }
        }
        sendButton = Button.builder(Component.translatable("gui.logicraft.crafting_contents.send_all"), btn -> press(CraftingContentsLink.BUTTON_SEND_ALL))
                .bounds(leftPos + LEFT_EDGE, topPos + SEND_Y, RIGHT_EDGE - LEFT_EDGE, 14)
                .tooltip(Tooltip.create(Component.translatable("gui.logicraft.crafting_contents.send_all_tooltip")))
                .build();
        widgets.add(sendButton);
        return widgets;
    }

    /** Draws the list over the setup area; call after the screen's own background and only the send button's visibility is kept in step here. */
    void renderBg(GuiGraphics graphics) {
        sendButton.visible = link.contentsTab();
        renderExtensions(graphics);
        if (!link.contentsTab()) {
            return;
        }
        int x = left + LEFT_EDGE;
        int y = top + LIST_Y;
        VanillaPanel.panel(graphics, x - 3, y - 3, RIGHT_EDGE - LEFT_EDGE + 6, LIST_HEIGHT + 6);
        graphics.fill(x, y, x + RIGHT_EDGE - LEFT_EDGE, y + LIST_HEIGHT, LIST_BG);
        List<CraftingContents.Entry> entries = link.contents();
        if (entries.isEmpty()) {
            Component empty = Component.translatable("gui.logicraft.crafting_contents.empty");
            graphics.drawCenteredString(font, empty, x + (RIGHT_EDGE - LEFT_EDGE) / 2, y + (LIST_HEIGHT - 8) / 2, HINT_COLOR);
            return;
        }
        int shown = Math.min(entries.size(), COLUMNS * ROWS);
        for (int i = 0; i < shown; i++) {
            int cellX = cellX(i);
            int cellY = cellY(i);
            VanillaPanel.slot(graphics, cellX, cellY);
            ItemStack stack = entries.get(i).stack();
            graphics.fill(cellX + 1, cellY + CELL - 3, cellX + CELL - 1, cellY + CELL - 1, locationColor(entries.get(i).where()));
            graphics.renderItem(stack, cellX + 1, cellY + 1);
            graphics.renderItemDecorations(font, stack, cellX + 1, cellY + 1);
        }
        if (entries.size() > shown) {
            graphics.drawString(font, Component.translatable("gui.logicraft.crafting_contents.more", entries.size() - shown),
                    x + 2, y + LIST_HEIGHT - 9, HINT_COLOR, false);
        }
    }

    private void renderExtensions(GuiGraphics graphics) {
        List<CraftingContentsLink.ExtensionEntry> entries = link.extensionEntries();
        for (int i = 0; i < linkButtons.size(); i++) {
            boolean row = link.extensionsTab() && i < entries.size();
            linkButtons.get(i).visible = row;
            if (row) {
                linkButtons.get(i).setMessage(Component.translatable(entries.get(i).linked()
                        ? "gui.logicraft.extension.unlink" : "gui.logicraft.extension.link"));
            }
        }
        if (!link.extensionsTab()) {
            return;
        }
        int x = left + LEFT_EDGE;
        int y = top + LIST_Y;
        VanillaPanel.panel(graphics, x - 3, y - 3, RIGHT_EDGE - LEFT_EDGE + 6, LIST_HEIGHT + 6);
        graphics.fill(x, y, x + RIGHT_EDGE - LEFT_EDGE, y + LIST_HEIGHT, LIST_BG);
        if (entries.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("gui.logicraft.extension.none"), x + (RIGHT_EDGE - LEFT_EDGE) / 2, y + (LIST_HEIGHT - 8) / 2, HINT_COLOR);
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            CraftingContentsLink.ExtensionEntry entry = entries.get(i);
            int rowY = y + 1 + i * ROW_HEIGHT;
            graphics.fill(x, rowY + ROW_HEIGHT - 2, x + 3, rowY, entry.linked() ? 0xFF3C9A3C : 0xFF9A3C3C);
            for (int n = 0; n < Math.min(entry.items().size(), 4); n++) {
                ItemStack stack = entry.items().get(n);
                graphics.renderItem(stack, x + 5 + n * 17, rowY);
                graphics.renderItemDecorations(font, stack, x + 5 + n * 17, rowY);
            }
            if (entry.items().isEmpty()) {
                graphics.drawString(font, Component.translatable("gui.logicraft.extension.empty"), x + 6, rowY + 5, HINT_COLOR, false);
            }
        }
    }

    void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!link.contentsTab()) {
            return;
        }
        List<CraftingContents.Entry> entries = link.contents();
        int shown = Math.min(entries.size(), COLUMNS * ROWS);
        for (int i = 0; i < shown; i++) {
            int cellX = cellX(i);
            int cellY = cellY(i);
            if (mouseX >= cellX && mouseX < cellX + CELL && mouseY >= cellY && mouseY < cellY + CELL) {
                CraftingContents.Entry entry = entries.get(i);
                List<Component> lines = new ArrayList<>();
                lines.addAll(entry.stack().getTooltipLines(Item.TooltipContext.of(Minecraft.getInstance().level),
                        Minecraft.getInstance().player, TooltipFlag.NORMAL));
                lines.add(Component.translatable("gui.logicraft.crafting_contents.where." + entry.where().name().toLowerCase())
                        .withStyle(ChatFormatting.GRAY));
                graphics.renderTooltip(font, lines, Optional.empty(), mouseX, mouseY);
                return;
            }
        }
    }

    private int cellX(int index) {
        return left + LEFT_EDGE + 1 + (index % COLUMNS) * CELL;
    }

    private int cellY(int index) {
        return top + LIST_Y + 1 + (index / COLUMNS) * CELL;
    }

    private static int locationColor(CraftingContents.Where where) {
        return switch (where) {
            case GRID -> 0xFF4FA3D9;
            case BUFFER -> 0xFFD9A441;
            case TRANSIT -> 0xFF9B6BD9;
            case OUTPUT -> 0xFF3C9A3C;
        };
    }

    private void press(int buttonId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(containerId, buttonId);
        }
    }

    private enum Tab { SETUP, CONTENTS, EXTENSIONS }

    private boolean isSelected(Tab tab) {
        return switch (tab) {
            case SETUP -> !link.showing();
            case CONTENTS -> link.contentsTab();
            case EXTENSIONS -> link.extensionsTab();
        };
    }

    private void select(Tab tab) {
        if (isSelected(tab)) {
            return;
        }
        link.setTab(tab == Tab.CONTENTS, tab == Tab.EXTENSIONS);
        press(switch (tab) {
            case SETUP -> CraftingContentsLink.BUTTON_HIDE;
            case CONTENTS -> CraftingContentsLink.BUTTON_SHOW;
            case EXTENSIONS -> CraftingContentsLink.BUTTON_EXTENSIONS;
        });
    }

    private final class TabButton extends AbstractWidget {

        private final Tab tab;
        private final Item icon;

        TabButton(int x, int y, Tab tab, Item icon, Component label) {
            super(x, y, TAB_WIDTH, TAB_HEIGHT, label);
            this.tab = tab;
            this.icon = icon;
            setTooltip(Tooltip.create(label));
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            select(tab);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean selected = isSelected(tab);
            VanillaPanel.panel(graphics, getX(), getY(), width, height);
            if (!selected) {
                graphics.fill(getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 2, isHoveredOrFocused() ? 0x30000000 : 0x60000000);
            }
            graphics.renderItem(new ItemStack(icon), getX() + 3, getY() + 5);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
