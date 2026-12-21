package net.okkara.logicraft.christmas.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.christmas.ChristmasTheme;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.PowerControllerMenu;

/** Client -> server: the Power Controller's Christmas theme button. */
public record ToggleChristmasThemePacket() implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ToggleChristmasThemePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "toggle_christmas_theme"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ToggleChristmasThemePacket> STREAM_CODEC =
            StreamCodec.unit(new ToggleChristmasThemePacket());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof PowerControllerMenu
                    && player.getServer() != null) {
                ChristmasTheme.toggle(player.getServer());
            }
        });
    }
}
