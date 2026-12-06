package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.logistics.RemoteOrdering;
import net.okkara.logicraft.menu.WithdrawCapableMenu;

/**
 * Client -> server: cancel something requested through a Withdraw pipe, from the "Requests" tab.
 * {@code target} is a transit id to cancel just that one, {@link #PENDING_WANT} for the pipe's
 * standing want, or {@link #EVERYTHING} for all of it (transits headed here plus the want).
 */
public class WithdrawCancelPacket implements CustomPacketPayload {

    public static final long PENDING_WANT = -1;
    public static final long EVERYTHING = -2;

    public static final CustomPacketPayload.Type<WithdrawCancelPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "withdraw_cancel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WithdrawCancelPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), WithdrawCancelPacket::new);

    private final BlockPos pipePos;
    private final long target;

    public WithdrawCancelPacket(BlockPos pipePos, long target) {
        this.pipePos = pipePos;
        this.target = target;
    }

    public WithdrawCancelPacket(RegistryFriendlyByteBuf buf) {
        this.pipePos = buf.readBlockPos();
        this.target = buf.readVarLong();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pipePos);
        buf.writeVarLong(target);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel serverLevel)
                    || !(player.containerMenu instanceof WithdrawCapableMenu menu) || !pipePos.equals(menu.withdrawPipePos())) {
                return;
            }
            if (serverLevel.getBlockEntity(pipePos) instanceof PipeBlockEntity pipe) {
                RemoteOrdering.cancelRequests(pipe, target);
                RemoteOrdering.sendRequestsSnapshot(player, pipe);
            }
        });
    }
}
