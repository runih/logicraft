package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.storage.RemoteVaultBlockEntity;
import net.okkara.logicraft.blockentity.storage.RemoteView;

/** Server -> client: the surroundings a Remote Vault should draw (an empty palette clears them). */
public class RemoteViewPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<RemoteViewPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "remote_view"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteViewPacket> STREAM_CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeBlockPos(packet.pos);
                buf.writeVarIntArray(packet.stateIds);
                buf.writeByteArray(packet.cells);
            },
            buf -> new RemoteViewPacket(buf.readBlockPos(), buf.readVarIntArray(RemoteView.CELLS), buf.readByteArray(RemoteView.CELLS)));

    private final BlockPos pos;
    private final int[] stateIds;
    private final byte[] cells;

    public RemoteViewPacket(BlockPos pos, int[] stateIds, byte[] cells) {
        this.pos = pos;
        this.stateIds = stateIds;
        this.cells = cells;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().level().getBlockEntity(pos) instanceof RemoteVaultBlockEntity vault) {
                vault.setClientView(stateIds.length == 0 ? null : new RemoteView(stateIds, cells));
            }
        });
    }
}
