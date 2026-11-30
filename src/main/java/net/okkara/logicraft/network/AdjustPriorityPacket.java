package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.menu.PipeInfoCapableMenu;

/**
 * Client -> server: the GUI's "+"/"-" priority buttons. Re-validated against the sender's own
 * open menu, same as every other action a player's screen can trigger here — never trusted just
 * because a position was named.
 */
public class AdjustPriorityPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<AdjustPriorityPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "adjust_priority"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AdjustPriorityPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), AdjustPriorityPacket::new);

    private final BlockPos pipePos;
    private final int delta;

    public AdjustPriorityPacket(BlockPos pipePos, int delta) {
        this.pipePos = pipePos;
        this.delta = delta;
    }

    public AdjustPriorityPacket(RegistryFriendlyByteBuf buf) {
        this.pipePos = buf.readBlockPos();
        this.delta = buf.readVarInt();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pipePos);
        buf.writeVarInt(delta);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.containerMenu instanceof PipeInfoCapableMenu menu) || !pipePos.equals(menu.pipePos())) {
                return;
            }
            if (player.level().getBlockEntity(pipePos) instanceof PipeBlockEntity pipeBE) {
                pipeBE.adjustPriority(delta);
            }
        });
    }
}
