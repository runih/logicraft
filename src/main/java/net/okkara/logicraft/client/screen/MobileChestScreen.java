package net.okkara.logicraft.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.logistics.MobileChestFilters;
import net.okkara.logicraft.menu.MobileChestMenu;

import java.util.ArrayList;
import java.util.List;

/** The Mobile Chest window: a vanilla single chest layout in the oak style of the Mobile Crafting Grid. */
public class MobileChestScreen extends AbstractContainerScreen<MobileChestMenu> {

    private static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_chest.png");
    private static final ResourceLocation PANEL_LARGE = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_chest_large.png");
    private static final ResourceLocation SLOT = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_crafting_grid_slot.png");
    private static final ResourceLocation DRAWER = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_chest_drawer.png");
    private static final ResourceLocation DRAWER_LARGE = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/container/mobile_chest_drawer_large.png");
    private static final int DRAWER_X = 168;
    private static final int DRAWER_Y = 10;
    private static final int DRAWER_WIDTH = 44;
    private static final int DRAWER_HEIGHT = 96;
    private static final int LABEL_COLOR = 0xFF3B2810;

    private final DrawerSlide drawer;
    private Button lockButton;
    private Button powerButton;

    public MobileChestScreen(MobileChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166 + (menu.rows() - 3) * 18;
        this.inventoryLabelY = 18 + menu.rows() * 18;
        boolean large = menu.rows() > 3;
        this.drawer = new DrawerSlide(menu, MobileChestMenu.BUTTON_TOGGLE_DRAWER, large ? DRAWER_LARGE : DRAWER, DRAWER_X, DRAWER_Y, DRAWER_WIDTH,
                large ? DRAWER_HEIGHT + 36 : DRAWER_HEIGHT, 36, 37);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        drawer.tick();
        if (lockButton != null) {
            lockButton.visible = drawer.isSettledOpen();
        }
        if (powerButton != null) {
            powerButton.visible = drawer.isSettledOpen();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return drawer.click(minecraft, leftPos, topPos, mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        titleLabelY = 6;
        Button lock = new PadlockButton(leftPos + MobileChestMenu.LOCK_X, topPos + menu.lockY(),
                Component.translatable("gui.logicraft.mobile_chest.lock"), menu::isUnlocked,
                btn -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MobileChestMenu.BUTTON_TOGGLE_LOCK));
        lock.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.mobile_chest.lock")
                .append("\n")
                .append(Component.translatable("gui.logicraft.mobile_chest.lock_tooltip").withStyle(ChatFormatting.GRAY))));
        lockButton = lock;
        addRenderableWidget(lock);
        Button power = new Button(leftPos + 180, topPos + menu.lockY() + 19, 20, 8, Component.translatable("gui.logicraft.mobile_chest.power"),
                btn -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MobileChestMenu.BUTTON_TOGGLE_ENABLED), java.util.function.Supplier::get) {
            private float knob = menu.isEnabled() ? 1F : 0F;

            @Override
            public void renderString(GuiGraphics graphics, net.minecraft.client.gui.Font font, int color) {
            }

            @Override
            protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                boolean on = menu.isEnabled();
                knob += ((on ? 1F : 0F) - knob) * Math.min(1F, 0.4F * partialTick + 0.25F);
                int x = getX();
                int y = getY();
                graphics.fill(x, y, x + 20, y + 8, 0xFF5C4122);
                graphics.fill(x + 1, y + 1, x + 19, y + 7, on ? 0xFF3C9A3C : 0xFF8C3030);
                int kx = x + 1 + Math.round(knob * 9);
                graphics.fill(kx, y + 1, kx + 9, y + 7, isHoveredOrFocused() ? 0xFFDDBB80 : 0xFFC9A468);
                graphics.fill(kx, y + 1, kx + 9, y + 2, 0xFFE8D4A0);
                graphics.fill(kx, y + 7, kx + 9, y + 7, 0xFFA88450);
            }
        };
        powerButton = power;
        power.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.mobile_chest.power")
                .append("\n")
                .append(Component.translatable("gui.logicraft.mobile_chest.power_tooltip").withStyle(ChatFormatting.GRAY))));
        addRenderableWidget(power);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        Component hint = drawer.hint(leftPos, topPos, mouseX, mouseY);
        if (hint != null) {
            graphics.renderTooltip(font, hint, mouseX, mouseY);
        } else if (hoveredSlot != null && hoveredSlot.index >= menu.filterSlotStart()) {
            renderFilterTooltip(graphics, hoveredSlot.getItem(), mouseX, mouseY);
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private void renderFilterTooltip(GuiGraphics graphics, ItemStack filter, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (filter.isEmpty()) {
            lines.add(Component.translatable("gui.logicraft.mobile_chest.filter"));
            lines.add(Component.translatable("gui.logicraft.mobile_chest.filter_info", MobileChestFilters.TARGET).withStyle(ChatFormatting.GRAY));
            if (menu.isUnlocked()) {
                lines.add(Component.translatable("gui.logicraft.mobile_chest.filter_set").withStyle(ChatFormatting.GRAY));
            }
        } else {
            lines.add(filter.getHoverName());
            lines.add(Component.translatable("gui.logicraft.mobile_chest.filter_info", MobileChestFilters.TARGET).withStyle(ChatFormatting.GRAY));
            if (menu.isUnlocked()) {
                lines.add(Component.translatable("gui.logicraft.mobile_chest.filter_clear").withStyle(ChatFormatting.GRAY));
            }
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        drawer.render(graphics, leftPos, topPos, partialTick);
        graphics.blit(menu.rows() > 3 ? PANEL_LARGE : PANEL, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                graphics.blit(SLOT, leftPos + slot.x - 1, topPos + slot.y - 1, 0, 0, 18, 18, 18, 18);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);
    }
}
