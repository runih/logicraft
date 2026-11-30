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

/** Client -> server: cancel and drop one specific in-flight transit, from a Power Controller's requests view. */
public class CancelTransitPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<CancelTransitPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "cancel_transit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CancelTransitPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), CancelTransitPacket::new);

    private final BlockPos controllerPos;
    private final long transitId;

    public CancelTransitPacket(BlockPos controllerPos, long transitId) {
        this.controllerPos = controllerPos;
        this.transitId = transitId;
    }

    public CancelTransitPacket(RegistryFriendlyByteBuf buf) {
        this.controllerPos = buf.readBlockPos();
        this.transitId = buf.readVarLong();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(controllerPos);
        buf.writeVarLong(transitId);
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
                controller.cancelTransit(transitId);
                controller.pushRequestsSnapshot(player);
            }
        });
    }
}
