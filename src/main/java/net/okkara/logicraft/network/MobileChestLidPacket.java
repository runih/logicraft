package net.okkara.logicraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.client.MobileChestLids;

import javax.annotation.Nullable;

/** Server -> client: a player opened (or closed) the window of the Mobile Chest in one hand, so its lid shows open for everyone who sees them. */
public record MobileChestLidPacket(int entityId, int hand) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<MobileChestLidPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "mobile_chest_lid"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MobileChestLidPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MobileChestLidPacket::entityId,
            ByteBufCodecs.VAR_INT, MobileChestLidPacket::hand,
            MobileChestLidPacket::new);

    private static final int CLOSED = -1;

    public static MobileChestLidPacket of(int entityId, @Nullable InteractionHand hand) {
        return new MobileChestLidPacket(entityId, hand == null ? CLOSED : hand.ordinal());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> MobileChestLids.set(entityId, hand == CLOSED ? null : InteractionHand.values()[hand]));
    }
}
