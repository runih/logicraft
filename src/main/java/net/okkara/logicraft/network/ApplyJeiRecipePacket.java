package net.okkara.logicraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.AutocrafterMenu;
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;

/**
 * Client -> server: JEI's recipe-transfer button was used on an open Autocrafter or Improved Crafting Grid screen. Carries
 * only the recipe's id, not its contents — the server looks the recipe up itself (JEI isn't present
 * there) and applies its pattern. See the JEI recipe-transfer handlers in {@code
 * net.okkara.logicraft.integration.jei}, the only places that send this.
 */
public class ApplyJeiRecipePacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ApplyJeiRecipePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "apply_jei_recipe"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ApplyJeiRecipePacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ApplyJeiRecipePacket::new);

    private final BlockPos pos;
    private final ResourceLocation recipeId;

    public ApplyJeiRecipePacket(BlockPos pos, ResourceLocation recipeId) {
        this.pos = pos;
        this.recipeId = recipeId;
    }

    public ApplyJeiRecipePacket(RegistryFriendlyByteBuf buf) {
        this.pos = buf.readBlockPos();
        this.recipeId = buf.readResourceLocation();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeResourceLocation(recipeId);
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
            player.level().getRecipeManager().byKey(recipeId).ifPresent(holder -> {
                if (!(holder.value() instanceof CraftingRecipe craftingRecipe)) {
                    return;
                }
                if (player.containerMenu instanceof AutocrafterMenu menu && pos.equals(menu.autocrafter().getBlockPos())) {
                    menu.autocrafter().applyJeiPattern(craftingRecipe);
                } else if (player.containerMenu instanceof ImprovedCraftingGridMenu menu && pos.equals(menu.terminal().getBlockPos())) {
                    menu.terminal().applyRecipePattern(craftingRecipe);
                }
            });
        });
    }
}
