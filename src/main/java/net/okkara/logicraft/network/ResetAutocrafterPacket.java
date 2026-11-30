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
 * Client -> server: the player clicked the Autocrafter's reset button — wipes the grid and its
 * remembered pattern back to empty and unlocks it, returning any real items it was holding. See
 * {@code AutocrafterBlockEntity#resetGrid}.
 */
public class ResetAutocrafterPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ResetAutocrafterPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "reset_autocrafter"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ResetAutocrafterPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ResetAutocrafterPacket::new);

    private final BlockPos autocrafterPos;

    public ResetAutocrafterPacket(BlockPos autocrafterPos) {
        this.autocrafterPos = autocrafterPos;
    }

    public ResetAutocrafterPacket(RegistryFriendlyByteBuf buf) {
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
            menu.autocrafter().resetGrid(player);
        });
    }
}
