package net.okkara.logiflow.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Client -> server: "what's at this position?" Sent only when the goggle-wearer's look target changes. */
public class GogglesQueryPacket {

    private final BlockPos pos;

    public GogglesQueryPacket(BlockPos pos) {
        this.pos = pos;
    }

    public GogglesQueryPacket(FriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null && player.level() instanceof ServerLevel serverLevel) {
                GogglesDataPacket response = GogglesDataPacket.gather(serverLevel, pos);
                LogiFlowNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), response);
            }
        });
        context.setPacketHandled(true);
    }
}
