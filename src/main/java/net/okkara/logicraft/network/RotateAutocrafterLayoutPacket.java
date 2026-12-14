package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.AutocrafterMenu;

/**
 * Client -> server: the player clicked the Autocrafter's rotate-layout button. Re-validated against the
 * sender's own open menu, same as every other action a player's screen can trigger here.
 */
public class RotateAutocrafterLayoutPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<RotateAutocrafterLayoutPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "rotate_autocrafter_layout"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RotateAutocrafterLayoutPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), RotateAutocrafterLayoutPacket::new);

    private final BlockPos autocrafterPos;

    public RotateAutocrafterLayoutPacket(BlockPos autocrafterPos) {
        this.autocrafterPos = autocrafterPos;
    }

    public RotateAutocrafterLayoutPacket(RegistryFriendlyByteBuf buf) {
        this.autocrafterPos = buf.readBlockPos();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(autocrafterPos);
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
            if (!(player.containerMenu instanceof AutocrafterMenu menu) || !autocrafterPos.equals(menu.autocrafter().getBlockPos())) {
                return;
            }
            menu.autocrafter().rotateLayout();
        });
    }
}
