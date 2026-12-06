package net.okkara.logicraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.pipe.CraftingContents;
import net.okkara.logicraft.menu.CraftingContentsMenu;

import java.util.ArrayList;
import java.util.List;

/** Server -> client: what the crafter behind the open Crafting pipe/module screen is holding, for its Contents tab. */
public class CraftingContentsPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<CraftingContentsPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "crafting_contents"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CraftingContentsPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), CraftingContentsPacket::new);

    private final List<CraftingContents.Entry> entries;

    public CraftingContentsPacket(List<CraftingContents.Entry> entries) {
        this.entries = entries;
    }

    public CraftingContentsPacket(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<CraftingContents.Entry> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            read.add(CraftingContents.Entry.STREAM_CODEC.decode(buf));
        }
        this.entries = read;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(entries.size());
        for (CraftingContents.Entry entry : entries) {
            CraftingContents.Entry.STREAM_CODEC.encode(buf, entry);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof CraftingContentsMenu menu) {
                menu.contentsLink().setContents(entries);
            }
        });
    }
}
