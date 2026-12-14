package net.okkara.logicraft.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;

import java.util.List;

/** While the crosshair is on a Storage Vault: its fill level and the items it holds most of. */
public enum StorageVaultOverlay implements LayeredDraw.Layer {
    INSTANCE;

    private static final int LINE_HEIGHT = 18;
    private static final int OVERLAY_ITEMS = 3;
    private static final int PADDING = 4;

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.options.hideGui
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !(mc.level.getBlockEntity(hit.getBlockPos()) instanceof StorageVaultBlockEntity vault)) {
            return;
        }
        int capacity = vault.displayCapacity();
        Component header;
        if (capacity <= 0) {
            header = Component.translatable("gui.logicraft.storage_vault.no_card");
        } else {
            int used = vault.usedSlots();
            header = Component.translatable("gui.logicraft.storage_vault.overlay", used, capacity, used * 100 / capacity);
        }
        List<StorageVaultBlockEntity.TopItem> top = vault.topItems().subList(0, Math.min(OVERLAY_ITEMS, vault.topItems().size()));

        int width = mc.font.width(header);
        for (StorageVaultBlockEntity.TopItem item : top) {
            width = Math.max(width, 20 + mc.font.width(line(item)));
        }
        int height = 12 + top.size() * LINE_HEIGHT;
        int x = graphics.guiWidth() / 2 + 14;
        int y = graphics.guiHeight() / 2 - height / 2;

        graphics.fill(x - PADDING, y - PADDING, x + width + PADDING, y + height, 0xB0101010);
        graphics.renderOutline(x - PADDING, y - PADDING, width + PADDING * 2, height + PADDING, 0xFF3A3A3A);
        graphics.drawString(mc.font, header, x, y, 0xFFE0E0E0, false);
        int lineY = y + 12;
        for (StorageVaultBlockEntity.TopItem item : top) {
            graphics.renderItem(item.stack(), x, lineY - 4);
            graphics.drawString(mc.font, line(item), x + 20, lineY, 0xFFB0B8C0, false);
            lineY += LINE_HEIGHT;
        }
    }

    private static Component line(StorageVaultBlockEntity.TopItem item) {
        Object amount = item.total() >= StorageVaultBlockEntity.CREATIVE_COUNT ? "\u221E" : item.total();
        return Component.translatable("gui.logicraft.storage_vault.top_item", amount, item.stack().getHoverName());
    }
}
