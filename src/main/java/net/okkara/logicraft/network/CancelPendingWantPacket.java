package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logicraft.menu.PowerControllerMenu;

/** Client -> server: clear one specific Withdraw pipe's standing want, from a Power Controller's requests view. */
public class CancelPendingWantPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<CancelPendingWantPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "cancel_pending_want"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CancelPendingWantPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), CancelPendingWantPacket::new);

    private final BlockPos controllerPos;
    private final BlockPos withdrawPipePos;

    public CancelPendingWantPacket(BlockPos controllerPos, BlockPos withdrawPipePos) {
        this.controllerPos = controllerPos;
        this.withdrawPipePos = withdrawPipePos;
    }

    public CancelPendingWantPacket(RegistryFriendlyByteBuf buf) {
        this.controllerPos = buf.readBlockPos();
        this.withdrawPipePos = buf.readBlockPos();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(controllerPos);
        buf.writeBlockPos(withdrawPipePos);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel serverLevel)
                    || !(player.containerMenu instanceof PowerControllerMenu menu) || !controllerPos.equals(menu.controllerPos())) {
                return;
            }
            if (serverLevel.getBlockEntity(controllerPos) instanceof PowerControllerBlockEntity controller) {
                controller.cancelPendingWant(withdrawPipePos);
                controller.pushRequestsSnapshot(player);
            }
        });
    }
}
