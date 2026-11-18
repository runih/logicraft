package net.okkara.logiflow.client.goggles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.network.PacketDistributor;
import net.okkara.logiflow.item.goggles.DebugGogglesItem;
import net.okkara.logiflow.network.GogglesDataPacket;
import net.okkara.logiflow.network.GogglesQueryPacket;
import net.okkara.logiflow.network.LogiFlowNetworking;

import javax.annotation.Nullable;

/** Raytraces the player's look target each frame; while wearing the goggles, shows a live readout. */
public enum GogglesOverlay implements IGuiOverlay {
    INSTANCE;

    @Nullable
    private BlockPos lastQueriedPos;

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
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
            LogiFlowNetworking.CHANNEL.send(PacketDistributor.SERVER.noArg(), new GogglesQueryPacket(pos));
        }

        GogglesDataPacket data = GogglesClientState.latest();
        if (data == null || !data.valid()) {
            return;
        }

        int x = 6;
        int y = screenHeight / 2 - (data.lines().size() * 5);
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
