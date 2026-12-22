package net.okkara.logicraft.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;

/** Server -> client: the latest state of the Improved Crafting Grid a Logistics Tablet has open from afar. */
public class RemoteGridPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<RemoteGridPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "remote_grid"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteGridPacket> STREAM_CODEC = StreamCodec.of(
            (buf, packet) -> buf.writeNbt(packet.state),
            buf -> new RemoteGridPacket(buf.readNbt()));

    private final CompoundTag state;

    public RemoteGridPacket(CompoundTag state) {
        this.state = state;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof ImprovedCraftingGridMenu menu && menu.isRemote()) {
                menu.terminal().handleUpdateTag(state, context.player().level().registryAccess());
            }
        });
    }
}
