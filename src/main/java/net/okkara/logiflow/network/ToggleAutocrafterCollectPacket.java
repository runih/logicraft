package net.okkara.logiflow.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.menu.AutocrafterMenu;

/**
 * Client -> server: the player clicked the Autocrafter's "collect on right-click" toggle.
 * Re-validated against the sender's own open menu, same as every other action a player's screen
 * can trigger here.
 */
public class ToggleAutocrafterCollectPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ToggleAutocrafterCollectPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiFlowMod.MODID, "toggle_autocrafter_collect"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ToggleAutocrafterCollectPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ToggleAutocrafterCollectPacket::new);

    private final BlockPos autocrafterPos;

    public ToggleAutocrafterCollectPacket(BlockPos autocrafterPos) {
        this.autocrafterPos = autocrafterPos;
    }

    public ToggleAutocrafterCollectPacket(RegistryFriendlyByteBuf buf) {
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
            menu.autocrafter().setCollectOnRightClick(!menu.autocrafter().isCollectOnRightClick());
        });
    }
}
