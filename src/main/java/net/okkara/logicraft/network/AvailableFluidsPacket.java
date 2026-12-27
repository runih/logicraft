package net.okkara.logicraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.ModuleConfigMenu;

import java.util.ArrayList;
import java.util.List;

/** Server -> client: the fluid and gas ids the Fluid Providers of the open Fluid Supply module's network currently hold. */
public class AvailableFluidsPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<AvailableFluidsPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "available_fluids"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AvailableFluidsPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), AvailableFluidsPacket::new);

    private final List<String> ids;

    public AvailableFluidsPacket(List<String> ids) {
        this.ids = ids;
    }

    public AvailableFluidsPacket(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<String> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            read.add(buf.readUtf());
        }
        this.ids = read;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(ids.size());
        ids.forEach(buf::writeUtf);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof ModuleConfigMenu menu) {
                menu.setAvailableFluids(ids);
            }
        });
    }
}
