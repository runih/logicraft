package net.okkara.logicraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.PairedSignalKeyItem;

/** Client -> server: the name and redstone strength chosen for the Paired Signal Key in a hand. */
public class ConfigureSignalKeyPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ConfigureSignalKeyPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "configure_signal_key"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ConfigureSignalKeyPacket> STREAM_CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeVarInt(packet.target);
                buf.writeUtf(packet.name, RenameCardPacket.MAX_LENGTH);
                buf.writeVarInt(packet.level);
            },
            buf -> new ConfigureSignalKeyPacket(buf.readVarInt(), buf.readUtf(RenameCardPacket.MAX_LENGTH), buf.readVarInt()));

    private final int target;
    private final String name;
    private final int level;

    /** {@code target} is {@link RenameCardPacket#MAIN_HAND} or {@link RenameCardPacket#OFF_HAND}. */
    public ConfigureSignalKeyPacket(int target, String name, int level) {
        this.target = target;
        this.name = name;
        this.level = level;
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
            ItemStack held = player.getItemInHand(target == RenameCardPacket.MAIN_HAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
            if (held.getItem() instanceof PairedSignalKeyItem) {
                RenameCardPacket.apply(held, name);
                PairedSignalKeyItem.setLevel(held, level);
            }
        });
    }
}
