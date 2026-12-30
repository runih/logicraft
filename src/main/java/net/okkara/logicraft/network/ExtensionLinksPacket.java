package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.CraftingContentsLink.ExtensionEntry;
import net.okkara.logicraft.menu.CraftingContentsMenu;

import java.util.ArrayList;
import java.util.List;

/** Server -> client: the Extension pipes next to the open Crafting module's machine, and which of them are linked, for its Extensions tab. */
public class ExtensionLinksPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ExtensionLinksPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "extension_links"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ExtensionLinksPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ExtensionLinksPacket::new);

    private final List<ExtensionEntry> entries;

    public ExtensionLinksPacket(List<ExtensionEntry> entries) {
        this.entries = entries;
    }

    public ExtensionLinksPacket(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<ExtensionEntry> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos pos = buf.readBlockPos();
            boolean linked = buf.readBoolean();
            int items = buf.readVarInt();
            List<ItemStack> stacks = new ArrayList<>(items);
            for (int n = 0; n < items; n++) {
                stacks.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
            }
            read.add(new ExtensionEntry(pos, linked, stacks));
        }
        this.entries = read;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(entries.size());
        for (ExtensionEntry entry : entries) {
            buf.writeBlockPos(entry.pos());
            buf.writeBoolean(entry.linked());
            buf.writeVarInt(entry.items().size());
            for (ItemStack stack : entry.items()) {
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
            }
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof CraftingContentsMenu menu) {
                menu.contentsLink().setExtensionEntries(entries);
            }
        });
    }
}
