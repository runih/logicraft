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
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;

/**
 * Client -> server: the player picked another item for an Improved Crafting Grid pattern cell whose recipe
 * takes several kinds (any glass pane, any planks). The server re-derives the allowed choices itself.
 */
public class ChooseGridIngredientPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ChooseGridIngredientPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "choose_grid_ingredient"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChooseGridIngredientPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ChooseGridIngredientPacket::new);

    private final BlockPos gridPos;
    private final int slot;
    private final ItemStack choice;
    private final boolean all;

    public ChooseGridIngredientPacket(BlockPos gridPos, int slot, ItemStack choice, boolean all) {
        this.gridPos = gridPos;
        this.slot = slot;
        this.choice = choice;
        this.all = all;
    }

    public ChooseGridIngredientPacket(RegistryFriendlyByteBuf buf) {
        this.gridPos = buf.readBlockPos();
        this.slot = buf.readVarInt();
        this.choice = ItemStack.STREAM_CODEC.decode(buf);
        this.all = buf.readBoolean();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(gridPos);
        buf.writeVarInt(slot);
        ItemStack.STREAM_CODEC.encode(buf, choice);
        buf.writeBoolean(all);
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
            if (!(player.containerMenu instanceof ImprovedCraftingGridMenu menu) || !gridPos.equals(menu.terminal().getBlockPos())) {
                return;
            }
            menu.terminal().chooseAlternative(slot, choice, all);
        });
    }
}
