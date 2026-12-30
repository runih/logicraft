package net.okkara.logicraft.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.module.ModuleConfig;
import net.okkara.logicraft.item.module.PipeModuleItem;
import net.okkara.logicraft.menu.ModularPipeMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * One vanilla-styled panel: a row per module slot (module, its name, and a cog that opens that
 * module's settings when it has any), then the compact priority/routes rows shared with the other
 * pipes and the player inventory. Positions must match {@link ModularPipeMenu}.
 */
public class ModularPipeScreen extends RoutingPipeScreen<ModularPipeMenu> {

    private static final int WIDTH = 176;
    private static final int NAME_X = 34;
    private static final int COG_WIDTH = 20;
    private static final int COG_HEIGHT = 16;
    private static final int COG_ICON_WIDTH = 9;
    private static final int COG_ICON_HEIGHT = 8;
    private static final ResourceLocation COG_ICON =
            ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "textures/gui/cog.png");

    private final List<CogButton> cogs = new ArrayList<>();

    public ModularPipeScreen(ModularPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = ModularPipeMenu.panelHeight(menu.moduleSlotCount());
        this.inventoryLabelY = ModularPipeMenu.inventoryLabelY(menu.moduleSlotCount());
    }

    @Override
    protected void init() {
        super.init();
        int count = menu.moduleSlotCount();
        addCompactRoutingControls(ModularPipeMenu.priorityY(count), ModularPipeMenu.routedY(count));

        cogs.clear();
        for (int i = 0; i < count; i++) {
            int slot = i;
            CogButton cog = addRenderableWidget(new CogButton(leftPos + RIGHT_EDGE - COG_WIDTH,
                    topPos + ModularPipeMenu.ROWS_TOP + i * ModularPipeMenu.ROW_HEIGHT, () -> configure(slot)));
            cog.setTooltip(Tooltip.create(Component.translatable("gui.logicraft.modular_pipe.configure")));
            cogs.add(cog);
        }
        updateCogs();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateCogs();
    }

    private void updateCogs() {
        for (int i = 0; i < cogs.size(); i++) {
            cogs.get(i).visible = menu.getSlot(i).getItem().getItem() instanceof PipeModuleItem module
                    && ModuleConfig.isConfigurable(module.type());
        }
    }

    private void configure(int slot) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, slot);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        VanillaPanel.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            VanillaPanel.slot(graphics, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        int crafting = menu.craftingSlot();
        if (crafting >= 0 && crafting < menu.moduleSlotCount()) {
            int y = topPos + ModularPipeMenu.ROWS_TOP + crafting * ModularPipeMenu.ROW_HEIGHT - 2;
            int x0 = leftPos + 5;
            int x1 = leftPos + imageWidth - 5;
            graphics.fill(x0, y, x1, y + ModularPipeMenu.ROW_HEIGHT - 1, 0x40FFAA00);
            graphics.renderOutline(x0, y, x1 - x0, ModularPipeMenu.ROW_HEIGHT - 1, 0xFFFFAA00);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL_COLOR, false);
        for (int i = 0; i < menu.moduleSlotCount(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            Component name = stack.isEmpty()
                    ? Component.translatable("gui.logicraft.modular_pipe.empty_slot")
                    : Component.translatable("gui.logicraft.modular_pipe.module." + moduleId(stack));
            boolean waiting = menu.craftingSlot() >= 0 && menu.craftingSlot() != i && !stack.isEmpty();
            graphics.drawString(font, waiting ? Component.translatable("gui.logicraft.modular_pipe.waiting", name) : name, NAME_X,
                    ModularPipeMenu.ROWS_TOP + i * ModularPipeMenu.ROW_HEIGHT + 4,
                    stack.isEmpty() || waiting ? 0xFF707070 : menu.craftingSlot() == i ? 0xFF9A5C00 : LABEL_COLOR, false);
        }
        int count = menu.moduleSlotCount();
        renderCompactRoutingLabels(graphics, ModularPipeMenu.priorityY(count), ModularPipeMenu.routedY(count));
    }

    private static String moduleId(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.endsWith("_module") ? path.substring(0, path.length() - "_module".length()) : path;
    }

    /** A raised button with a cog on it. */
    private static final class CogButton extends Button {

        CogButton(int x, int y, Runnable onPress) {
            super(x, y, COG_WIDTH, COG_HEIGHT, Component.empty(), button -> onPress.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            graphics.blit(COG_ICON, getX() + (width - COG_ICON_WIDTH) / 2, getY() + (height - COG_ICON_HEIGHT) / 2,
                    0, 0, COG_ICON_WIDTH, COG_ICON_HEIGHT, COG_ICON_WIDTH, COG_ICON_HEIGHT);
        }
    }
}
