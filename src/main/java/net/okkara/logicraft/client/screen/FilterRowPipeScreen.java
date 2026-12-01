package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.FilterRowPipeMenu;

import javax.annotation.Nullable;
import java.util.function.BooleanSupplier;

/**
 * Shared screen for {@link BasicPipeScreen} and {@link RequestPipeScreen}: one vanilla-styled
 * 176x190 panel ({@code pipe_panel.png} holds the panel, the upgrade/inventory slot cells and one
 * spare slot cell at 176,0 that is stamped once per filter slot), a row of phantom filter slots
 * under the title, the Power Upgrade slot in the top-right corner (showing a ghosted bolt while
 * empty), then three rows: a compact priority stepper, the pipe's one toggle as a switch, and a
 * "Routed" counter with the "Routes" button beside it. A leaf only supplies the switch's label
 * and tooltip. Slot positions must match {@link FilterRowPipeMenu}.
 */
public abstract class FilterRowPipeScreen<T extends FilterRowPipeMenu> extends RoutingPipeScreen<T> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/pipe_panel.png");
    private static final ResourceLocation UPGRADE_BOLT =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/upgrade_bolt.png");
    private static final ResourceLocation BUTTON_SPRITE = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_SPRITE =
            ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    private static final int WIDTH = 176;
    private static final int HEIGHT = 190;
    private static final int UPGRADE_SLOT_X = 152;
    private static final int UPGRADE_SLOT_Y = 5;
    private static final int FILTER_CELL_Y = 24;
    private static final int PRIORITY_Y = 47;
    private static final int TOGGLE_Y = 63;
    private static final int ROUTED_Y = 79;
    private static final int LABEL_GAP = 4;
    private static final int SWITCH_WIDTH = 22;
    private static final int SWITCH_HEIGHT = 12;
    private static final int SWITCH_ON_COLOR = 0xFF3C9A3C;
    private static final int SWITCH_OFF_COLOR = 0xFF373737;

    protected FilterRowPipeScreen(T menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.inventoryLabelY = 95;
    }

    protected abstract Component toggleLabel();

    protected abstract Component toggleTooltip();

    /** A pipe with a second switch (shown on the priority row, left side) overrides these three. */
    @Nullable
    protected Component secondToggleLabel() {
        return null;
    }

    protected Component secondToggleTooltip() {
        return Component.empty();
    }

    /** A pipe with a third switch (shown on the toggle row, left side) overrides these three. */
    @Nullable
    protected Component thirdToggleLabel() {
        return null;
    }

    protected Component thirdToggleTooltip() {
        return Component.empty();
    }

    @Override
    protected void init() {
        super.init();

        addCompactRoutingControls(PRIORITY_Y, ROUTED_Y);

        int labelWidth = font.width(toggleLabel());
        int width = labelWidth + LABEL_GAP + SWITCH_WIDTH;
        ToggleSwitch toggle = addRenderableWidget(new ToggleSwitch(leftPos + RIGHT_EDGE - width, topPos + TOGGLE_Y, width, labelWidth,
                toggleLabel(), menu.toggleButtonId(), menu::toggleState));
        toggle.setTooltip(Tooltip.create(toggleTooltip()));

        Component second = secondToggleLabel();
        if (second != null) {
            int secondLabelWidth = font.width(second);
            ToggleSwitch secondToggle = addRenderableWidget(new ToggleSwitch(leftPos + LEFT_EDGE, topPos + PRIORITY_Y,
                    secondLabelWidth + LABEL_GAP + SWITCH_WIDTH, secondLabelWidth, second, menu.secondToggleButtonId(), menu::secondToggleState));
            secondToggle.setTooltip(Tooltip.create(secondToggleTooltip()));
        }

        Component third = thirdToggleLabel();
        if (third != null) {
            int thirdLabelWidth = font.width(third);
            ToggleSwitch thirdToggle = addRenderableWidget(new ToggleSwitch(leftPos + LEFT_EDGE, topPos + TOGGLE_Y,
                    thirdLabelWidth + LABEL_GAP + SWITCH_WIDTH, thirdLabelWidth, third, menu.thirdToggleButtonId(), menu::thirdToggleState));
            thirdToggle.setTooltip(Tooltip.create(thirdToggleTooltip()));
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
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, WIDTH, HEIGHT);
        for (int i = 0; i < menu.filterSlotCount(); i++) {
            graphics.blit(TEXTURE, leftPos + 7 + i * 18, topPos + FILTER_CELL_Y, 176, 0, 18, 18);
        }
        if (!menu.getSlot(FilterRowPipeMenu.UPGRADE_SLOT).hasItem()) {
            graphics.blit(UPGRADE_BOLT, leftPos + UPGRADE_SLOT_X, topPos + UPGRADE_SLOT_Y, 0, 0, 16, 16, 16, 16);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);

        renderCompactRoutingLabels(graphics, PRIORITY_Y, ROUTED_Y);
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
}
