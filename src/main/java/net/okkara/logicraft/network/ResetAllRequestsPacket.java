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

/**
 * Client -> server: the requests view's "reset everything" button — cancels every in-flight
 * transit and clears every Withdraw pipe's standing want across every network this Power
 * Controller touches.
 */
public class ResetAllRequestsPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ResetAllRequestsPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "reset_all_requests"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ResetAllRequestsPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ResetAllRequestsPacket::new);

    private final BlockPos controllerPos;

    public ResetAllRequestsPacket(BlockPos controllerPos) {
        this.controllerPos = controllerPos;
    }

    public ResetAllRequestsPacket(RegistryFriendlyByteBuf buf) {
        this.controllerPos = buf.readBlockPos();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(controllerPos);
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
                controller.resetAllRequests();
                controller.pushRequestsSnapshot(player);
            }
        });
    }
}
