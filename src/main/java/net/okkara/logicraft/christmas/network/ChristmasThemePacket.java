package net.okkara.logicraft.christmas.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.christmas.ChristmasTheme;
import net.okkara.logicraft.LogiCraftMod;

/** Server -> client: whether the Christmas theme is switched on and its opacity (0-100). */
public record ChristmasThemePacket(boolean enabled, int opacity) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ChristmasThemePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "christmas_theme"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChristmasThemePacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> {
                buf.writeBoolean(packet.enabled);
                buf.writeVarInt(packet.opacity);
            }, buf -> new ChristmasThemePacket(buf.readBoolean(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> ChristmasTheme.setClient(enabled, opacity));
    }
}
