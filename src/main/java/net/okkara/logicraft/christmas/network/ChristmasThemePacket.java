package net.okkara.logicraft.christmas.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.christmas.ChristmasTheme;
import net.okkara.logicraft.LogiCraftMod;

/** Server -> client: whether the Christmas theme is switched on. */
public record ChristmasThemePacket(boolean enabled) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ChristmasThemePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "christmas_theme"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChristmasThemePacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> buf.writeBoolean(packet.enabled), buf -> new ChristmasThemePacket(buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> ChristmasTheme.setClientEnabled(enabled));
    }
}
