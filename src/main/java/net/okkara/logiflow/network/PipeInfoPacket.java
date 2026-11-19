package net.okkara.logiflow.network;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import net.okkara.logiflow.logistics.RouteEntry;
import net.okkara.logiflow.menu.PipeInfoCapableMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server -> client: one pipe's current priority, pass-through count, and routing table, pushed
 * periodically to whoever has that pipe's info panel open — see {@code
 * PipeBlockEntity#tickInfoSnapshot}.
 */
public class PipeInfoPacket {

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

    public PipeInfoPacket(FriendlyByteBuf buf) {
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

    public void encode(FriendlyByteBuf buf) {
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

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof PipeInfoCapableMenu menu
                    && pipePos.equals(menu.pipePos())) {
                menu.setPipeInfo(priority, itemsRouted, routingTable);
            }
        });
        context.setPacketHandled(true);
    }
}
