package net.okkara.logicraft.network;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.logistics.RouteEntry;
import net.okkara.logicraft.menu.PipeInfoCapableMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: one pipe's current priority, pass-through count, and routing table, pushed
 * periodically to whoever has that pipe's info panel open — see {@code
 * PipeBlockEntity#tickInfoSnapshot}.
 */
public class PipeInfoPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<PipeInfoPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "pipe_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PipeInfoPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), PipeInfoPacket::new);

    private final BlockPos pipePos;
    private final int priority;
    private final int itemsRouted;
    private final List<RouteEntry> routingTable;

    public PipeInfoPacket(BlockPos pipePos, int priority, int itemsRouted, List<RouteEntry> routingTable) {
        this.pipePos = pipePos;
        this.priority = priority;
        this.itemsRouted = itemsRouted;
        this.routingTable = routingTable;
    }

    public PipeInfoPacket(RegistryFriendlyByteBuf buf) {
        this.pipePos = buf.readBlockPos();
        this.priority = buf.readVarInt();
        this.itemsRouted = buf.readVarInt();
        int count = buf.readVarInt();
        List<RouteEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos pos = buf.readBlockPos();
            String descriptionId = buf.readUtf();
            int distance = buf.readVarInt();
            Direction nextHop = buf.readEnum(Direction.class);
            entries.add(new RouteEntry(pos, descriptionId, distance, nextHop));
        }
        this.routingTable = entries;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pipePos);
        buf.writeVarInt(priority);
        buf.writeVarInt(itemsRouted);
        buf.writeVarInt(routingTable.size());
        for (RouteEntry entry : routingTable) {
            buf.writeBlockPos(entry.pos());
            buf.writeUtf(entry.blockDescriptionId());
            buf.writeVarInt(entry.distance());
            buf.writeEnum(entry.nextHop());
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof PipeInfoCapableMenu menu
                    && pipePos.equals(menu.pipePos())) {
                menu.setPipeInfo(priority, itemsRouted, routingTable);
            }
        });
    }
}
