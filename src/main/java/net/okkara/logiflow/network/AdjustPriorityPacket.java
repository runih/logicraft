package net.okkara.logiflow.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.okkara.logiflow.blockentity.pipe.PipeBlockEntity;
import net.okkara.logiflow.menu.PipeInfoCapableMenu;

import java.util.function.Supplier;

/**
 * Client -> server: the GUI's "+"/"-" priority buttons. Re-validated against the sender's own
 * open menu, same as every other action a player's screen can trigger here — never trusted just
 * because a position was named.
 */
public class AdjustPriorityPacket {

    private final BlockPos pipePos;
    private final int delta;

    public AdjustPriorityPacket(BlockPos pipePos, int delta) {
        this.pipePos = pipePos;
        this.delta = delta;
    }

    public AdjustPriorityPacket(FriendlyByteBuf buf) {
        this.pipePos = buf.readBlockPos();
        this.delta = buf.readVarInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pipePos);
        buf.writeVarInt(delta);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null || !(player.containerMenu instanceof PipeInfoCapableMenu menu) || !pipePos.equals(menu.pipePos())) {
                return;
            }
            if (player.level().getBlockEntity(pipePos) instanceof PipeBlockEntity pipeBE) {
                pipeBE.adjustPriority(delta);
            }
        });
        context.setPacketHandled(true);
    }
}
