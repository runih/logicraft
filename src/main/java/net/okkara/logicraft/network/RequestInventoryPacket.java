package net.okkara.logicraft.network;

import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.RequestCapableMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: the network's current aggregated inventory, one merged entry per distinct
 * item+components. Counts are arbitrarily large display totals, not real stacks, so the count is
 * written separately (see {@link PacketStacks}); the components must travel too, or a block that keeps
 * its look in a component, like a Domum Ornamentum block, would be drawn without it.
 */
public class RequestInventoryPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<RequestInventoryPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "request_inventory"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestInventoryPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), RequestInventoryPacket::new);

    private final List<ItemStack> items;

    public RequestInventoryPacket(List<ItemStack> items) {
        this.items = items;
    }

    public RequestInventoryPacket(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<ItemStack> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            read.add(readEntry(buf));
        }
        this.items = read;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(items.size());
        for (ItemStack stack : items) {
            writeEntry(buf, stack);
        }
    }

    private static void writeEntry(RegistryFriendlyByteBuf buf, ItemStack stack) {
        PacketStacks.write(buf, stack);
    }

    private static ItemStack readEntry(RegistryFriendlyByteBuf buf) {
        return PacketStacks.read(buf);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof RequestCapableMenu menu) {
                menu.setNetworkInventory(items);
            }
        });
    }
}
