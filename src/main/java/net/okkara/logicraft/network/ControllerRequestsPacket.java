package net.okkara.logicraft.network;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.menu.PowerControllerMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: a fresh snapshot of every in-flight transit and outstanding Withdraw want
 * across every network a Power Controller touches, for its requests view. Display-only, same as
 * {@code NetworkRecipesPacket} — plain item identity and count, no components, since nothing
 * here is ever assembled into a real stack.
 */
public class ControllerRequestsPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ControllerRequestsPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "controller_requests"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerRequestsPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ControllerRequestsPacket::new);

    private final List<TransitInfo> transits;
    private final List<PendingRequestInfo> pendingRequests;

    public ControllerRequestsPacket(List<TransitInfo> transits, List<PendingRequestInfo> pendingRequests) {
        this.transits = transits;
        this.pendingRequests = pendingRequests;
    }

    public ControllerRequestsPacket(RegistryFriendlyByteBuf buf) {
        this.transits = readTransits(buf);
        this.pendingRequests = readPending(buf);
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        writeTransits(buf, transits);
        writePending(buf, pendingRequests);
    }

    static List<TransitInfo> readTransits(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<TransitInfo> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long id = buf.readVarLong();
            BlockPos source = buf.readBlockPos();
            BlockPos destination = buf.readBlockPos();
            ItemStack item = readItem(buf);
            boolean returning = buf.readBoolean();
            float progress = buf.readFloat();
            int totalHops = buf.readVarInt();
            result.add(new TransitInfo(id, source, destination, item, returning, progress, totalHops));
        }
        return result;
    }

    static void writeTransits(RegistryFriendlyByteBuf buf, List<TransitInfo> transits) {
        buf.writeVarInt(transits.size());
        for (TransitInfo transit : transits) {
            buf.writeVarLong(transit.id());
            buf.writeBlockPos(transit.source());
            buf.writeBlockPos(transit.destination());
            writeItem(buf, transit.item());
            buf.writeBoolean(transit.returning());
            buf.writeFloat(transit.progress());
            buf.writeVarInt(transit.totalHops());
        }
    }

    static List<PendingRequestInfo> readPending(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<PendingRequestInfo> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos withdrawPipePos = buf.readBlockPos();
            ItemStack wanted = readItem(buf);
            int outstanding = buf.readVarInt();
            boolean crafting = buf.readBoolean();
            result.add(new PendingRequestInfo(withdrawPipePos, wanted, outstanding, crafting));
        }
        return result;
    }

    static void writePending(RegistryFriendlyByteBuf buf, List<PendingRequestInfo> pendingRequests) {
        buf.writeVarInt(pendingRequests.size());
        for (PendingRequestInfo pending : pendingRequests) {
            buf.writeBlockPos(pending.withdrawPipePos());
            writeItem(buf, pending.wanted());
            buf.writeVarInt(pending.outstanding());
            buf.writeBoolean(pending.crafting());
        }
    }

    private static void writeItem(RegistryFriendlyByteBuf buf, ItemStack stack) {
        buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        buf.writeVarInt(stack.getCount());
    }

    private static ItemStack readItem(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int count = buf.readVarInt();
        Item item = BuiltInRegistries.ITEM.get(id);
        return new ItemStack(item == null ? Items.AIR : item, count);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof PowerControllerMenu menu) {
                menu.setRequestsSnapshot(transits, pendingRequests);
            }
        });
    }
}
