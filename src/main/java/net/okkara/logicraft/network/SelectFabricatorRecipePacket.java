package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.FabricatorMenu;

import javax.annotation.Nullable;

/**
 * Client -> server: the player clicked an entry in a Fabricator's build-list (or cleared the
 * selection). Re-validated against the sender's own open menu, same as every other action a
 * player's screen can trigger here.
 */
public class SelectFabricatorRecipePacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SelectFabricatorRecipePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "select_fabricator_recipe"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SelectFabricatorRecipePacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), SelectFabricatorRecipePacket::new);

    private final BlockPos fabricatorPos;
    @Nullable
    private final ResourceLocation recipeId;

    public SelectFabricatorRecipePacket(BlockPos fabricatorPos, @Nullable ResourceLocation recipeId) {
        this.fabricatorPos = fabricatorPos;
        this.recipeId = recipeId;
    }

    public SelectFabricatorRecipePacket(RegistryFriendlyByteBuf buf) {
        this.fabricatorPos = buf.readBlockPos();
        this.recipeId = buf.readNullable(b -> b.readResourceLocation());
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(fabricatorPos);
        buf.writeNullable(recipeId, (b, id) -> b.writeResourceLocation(id));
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
            if (!(player.containerMenu instanceof FabricatorMenu menu) || !fabricatorPos.equals(menu.fabricatorPos())) {
                return;
            }
            menu.selectRecipe(recipeId);
        });
    }
}
