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

/** Client -> server: "what's at this position?" Sent only when the goggle-wearer's look target changes. */
public class GogglesQueryPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<GogglesQueryPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "goggles_query"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GogglesQueryPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), GogglesQueryPacket::new);

    private final BlockPos pos;

    public GogglesQueryPacket(BlockPos pos) {
        this.pos = pos;
    }

    public GogglesQueryPacket(RegistryFriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.level() instanceof ServerLevel serverLevel) {
                context.reply(GogglesDataPacket.gather(serverLevel, pos));
            }
        });
    }
}
