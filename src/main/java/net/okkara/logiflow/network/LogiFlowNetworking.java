package net.okkara.logiflow.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.okkara.logiflow.LogiFlowMod;

public final class LogiFlowNetworking {

    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(LogiFlowMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, GogglesQueryPacket.class,
                GogglesQueryPacket::encode, GogglesQueryPacket::new, GogglesQueryPacket::handle);
        CHANNEL.registerMessage(id++, GogglesDataPacket.class,
                GogglesDataPacket::encode, GogglesDataPacket::new, GogglesDataPacket::handle);
        CHANNEL.registerMessage(id++, WithdrawInventoryPacket.class,
                WithdrawInventoryPacket::encode, WithdrawInventoryPacket::new, WithdrawInventoryPacket::handle);
        CHANNEL.registerMessage(id++, WithdrawRequestPacket.class,
                WithdrawRequestPacket::encode, WithdrawRequestPacket::new, WithdrawRequestPacket::handle);
        CHANNEL.registerMessage(id++, PipeInfoPacket.class,
                PipeInfoPacket::encode, PipeInfoPacket::new, PipeInfoPacket::handle);
        CHANNEL.registerMessage(id++, AdjustPriorityPacket.class,
                AdjustPriorityPacket::encode, AdjustPriorityPacket::new, AdjustPriorityPacket::handle);
    }

    private LogiFlowNetworking() {
    }
}
