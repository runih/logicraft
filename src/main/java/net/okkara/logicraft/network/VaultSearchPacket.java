package net.okkara.logicraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.StorageVaultMenu;

/** Client -> server: the text typed into the Storage Vault's search box, applied to the sender's open vault menu. */
public class VaultSearchPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<VaultSearchPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "vault_search"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VaultSearchPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> buf.writeUtf(packet.query, StorageVaultMenu.MAX_QUERY_LENGTH), buf -> new VaultSearchPacket(buf.readUtf(StorageVaultMenu.MAX_QUERY_LENGTH)));

    private final String query;

    public VaultSearchPacket(String query) {
        this.query = query;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof StorageVaultMenu menu) {
                menu.setFilter(query);
            }
        });
    }
}
