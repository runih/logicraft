package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.AutocrafterMenu;

/**
 * Client -> server: the player picked another item for an Autocrafter pattern slot whose recipe
 * takes several kinds (any glass pane, any planks). The server re-derives the allowed choices itself.
 */
public class ChooseAutocrafterIngredientPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ChooseAutocrafterIngredientPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "choose_autocrafter_ingredient"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChooseAutocrafterIngredientPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ChooseAutocrafterIngredientPacket::new);

    private final BlockPos autocrafterPos;
    private final int slot;
    private final ItemStack choice;

    public ChooseAutocrafterIngredientPacket(BlockPos autocrafterPos, int slot, ItemStack choice) {
        this.autocrafterPos = autocrafterPos;
        this.slot = slot;
        this.choice = choice;
    }

    public ChooseAutocrafterIngredientPacket(RegistryFriendlyByteBuf buf) {
        this.autocrafterPos = buf.readBlockPos();
        this.slot = buf.readVarInt();
        this.choice = ItemStack.STREAM_CODEC.decode(buf);
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(autocrafterPos);
        buf.writeVarInt(slot);
        ItemStack.STREAM_CODEC.encode(buf, choice);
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
            menu.autocrafter().chooseAlternative(slot, choice);
        });
    }
}
