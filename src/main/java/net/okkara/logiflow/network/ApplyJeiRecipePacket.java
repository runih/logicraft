package net.okkara.logiflow.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.menu.AutocrafterMenu;

/**
 * Client -> server: JEI's recipe-transfer button was used on an open Autocrafter screen. Carries
 * only the recipe's id, not its contents — the server looks the recipe up itself (JEI isn't present
 * there) and applies its pattern via {@code AutocrafterBlockEntity#applyJeiPattern}. See {@code
 * net.okkara.logiflow.integration.jei.AutocrafterRecipeTransferHandler}, the only place that sends
 * this.
 */
public class ApplyJeiRecipePacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ApplyJeiRecipePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiFlowMod.MODID, "apply_jei_recipe"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ApplyJeiRecipePacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), ApplyJeiRecipePacket::new);

    private final BlockPos autocrafterPos;
    private final ResourceLocation recipeId;

    public ApplyJeiRecipePacket(BlockPos autocrafterPos, ResourceLocation recipeId) {
        this.autocrafterPos = autocrafterPos;
        this.recipeId = recipeId;
    }

    public ApplyJeiRecipePacket(RegistryFriendlyByteBuf buf) {
        this.autocrafterPos = buf.readBlockPos();
        this.recipeId = buf.readResourceLocation();
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(autocrafterPos);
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
            if (!(player.containerMenu instanceof AutocrafterMenu menu) || !autocrafterPos.equals(menu.autocrafter().getBlockPos())) {
                return;
            }
            player.level().getRecipeManager().byKey(recipeId).ifPresent(holder -> {
                if (holder.value() instanceof CraftingRecipe craftingRecipe) {
                    menu.autocrafter().applyJeiPattern(craftingRecipe);
                }
            });
        });
    }
}
