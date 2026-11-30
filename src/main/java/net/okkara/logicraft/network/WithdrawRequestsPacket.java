package net.okkara.logicraft.network;

import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.menu.WithdrawCapableMenu;

import java.util.List;

/**
 * Server -> client: what is still on its way to one Withdraw pipe — every in-flight transit
 * headed for it, plus its own standing want if the network hasn't covered it yet — for the
 * "Requests" tab of a Withdraw/Improved Crafting Grid screen. Same display-only encoding as
 * {@link ControllerRequestsPacket}.
 */
public class WithdrawRequestsPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<WithdrawRequestsPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "withdraw_requests"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WithdrawRequestsPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), WithdrawRequestsPacket::new);

    private final List<TransitInfo> transits;
    private final List<PendingRequestInfo> pendingRequests;

    public WithdrawRequestsPacket(List<TransitInfo> transits, List<PendingRequestInfo> pendingRequests) {
        this.transits = transits;
        this.pendingRequests = pendingRequests;
    }

    public WithdrawRequestsPacket(RegistryFriendlyByteBuf buf) {
        this.transits = ControllerRequestsPacket.readTransits(buf);
        this.pendingRequests = ControllerRequestsPacket.readPending(buf);
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        ControllerRequestsPacket.writeTransits(buf, transits);
        ControllerRequestsPacket.writePending(buf, pendingRequests);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof WithdrawCapableMenu menu) {
                menu.setRequests(transits, pendingRequests);
            }
        });
    }
}
