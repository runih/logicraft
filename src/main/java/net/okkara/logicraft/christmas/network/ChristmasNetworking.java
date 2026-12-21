package net.okkara.logicraft.christmas.network;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.okkara.logicraft.LogiCraftMod;

/** Registers the Christmas theme's own packets, so the main packet list stays untouched. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class ChristmasNetworking {

    private ChristmasNetworking() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(ChristmasThemePacket.TYPE, ChristmasThemePacket.STREAM_CODEC, ChristmasThemePacket::handle);
        registrar.playToServer(ToggleChristmasThemePacket.TYPE, ToggleChristmasThemePacket.STREAM_CODEC, ToggleChristmasThemePacket::handle);
        registrar.playToServer(SetChristmasOpacityPacket.TYPE, SetChristmasOpacityPacket.STREAM_CODEC, SetChristmasOpacityPacket::handle);
    }
}
