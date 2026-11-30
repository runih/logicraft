package net.okkara.logicraft.client.goggles;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.item.goggles.DebugGogglesItem;
import net.okkara.logicraft.network.GogglesDataPacket;
import net.okkara.logicraft.network.GogglesQueryPacket;

import javax.annotation.Nullable;

/** Raytraces the player's look target each frame; while wearing the goggles, shows a live readout. */
public enum GogglesOverlay implements LayeredDraw.Layer {
    INSTANCE;

    @Nullable
    private BlockPos lastQueriedPos;

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof DebugGogglesItem)) {
            lastQueriedPos = null;
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult blockHit) || blockHit.getType() != HitResult.Type.BLOCK) {
            lastQueriedPos = null;
            return;
        }

        BlockPos pos = blockHit.getBlockPos();
        if (!pos.equals(lastQueriedPos)) {
            lastQueriedPos = pos;
            PacketDistributor.sendToServer(new GogglesQueryPacket(pos));
        }

        GogglesDataPacket data = GogglesClientState.latest();
        if (data == null || !data.valid()) {
            return;
        }

        int x = 6;
        int y = graphics.guiHeight() / 2 - (data.lines().size() * 5);
        int lineHeight = 10;

        for (int i = 0; i < data.lines().size(); i++) {
            String line = data.lines().get(i);
            int color = switch (line) {
                case "Powered" -> 0x55FF55;
                case "Unpowered" -> 0xFF5555;
                default -> i == 0 ? 0xFFFFFF : 0xAAAAAA;
            };
            graphics.drawString(mc.font, line, x, y, color);
            y += lineHeight;
        }
    }
}
