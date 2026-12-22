package net.okkara.logicraft.network;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.menu.RemoteVaultMenu;

/** Client -> server: a new name for a Remote Key Card, either one in the open tablet window or one held in a hand. */
public class RenameCardPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<RenameCardPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "rename_card"));

    public static final int MAIN_HAND = -1;
    public static final int OFF_HAND = -2;
    public static final int MAX_LENGTH = 32;

    public static final StreamCodec<RegistryFriendlyByteBuf, RenameCardPacket> STREAM_CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeVarInt(packet.target);
                buf.writeUtf(packet.name, MAX_LENGTH);
            },
            buf -> new RenameCardPacket(buf.readVarInt(), buf.readUtf(MAX_LENGTH)));

    private final int target;
    private final String name;

    /** {@code target} is a card slot of the open tablet window, or {@link #MAIN_HAND} / {@link #OFF_HAND}. */
    public RenameCardPacket(int target, String name) {
        this.target = target;
        this.name = name;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void apply(ItemStack card, String name) {
        String trimmed = name.strip();
        if (trimmed.isEmpty()) {
            card.remove(DataComponents.CUSTOM_NAME);
        } else {
            card.set(DataComponents.CUSTOM_NAME, Component.literal(trimmed));
        }
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (target >= 0) {
                if (player.containerMenu instanceof RemoteVaultMenu menu) {
                    menu.renameCard(target, name);
                }
                return;
            }
            ItemStack held = player.getItemInHand(target == MAIN_HAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
            if (held.getItem() instanceof RemoteKeyCardItem) {
                apply(held, name);
            }
        });
    }
}
