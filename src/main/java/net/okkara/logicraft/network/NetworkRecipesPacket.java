package net.okkara.logicraft.network;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.CraftActivity;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.menu.WithdrawCapableMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: every recipe the network currently knows how to produce ({@code
 * LogisticsNetwork#knownRecipes()}), for a Withdraw/Improved Crafting Grid screen's recipes panel.
 * Display-only — plain item identities, no NBT/components and no real counts, since nothing here
 * is ever meant to be assembled into an actual stack.
 */
public class NetworkRecipesPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<NetworkRecipesPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "network_recipes"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkRecipesPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), NetworkRecipesPacket::new);

    private final List<NetworkRecipe> recipes;

    public NetworkRecipesPacket(List<NetworkRecipe> recipes) {
        this.recipes = recipes;
    }

    public NetworkRecipesPacket(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<NetworkRecipe> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int ingredientCount = buf.readVarInt();
            List<ItemStack> ingredients = new ArrayList<>(ingredientCount);
            for (int j = 0; j < ingredientCount; j++) {
                ingredients.add(readItem(buf));
            }
            read.add(new NetworkRecipe(ingredients, readItem(buf), readActivity(buf)));
        }
        this.recipes = read;
    }

    private static CraftActivity readActivity(RegistryFriendlyByteBuf buf) {
        CraftActivity[] values = CraftActivity.values();
        int ordinal = buf.readVarInt();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : CraftActivity.UNKNOWN;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(recipes.size());
        for (NetworkRecipe recipe : recipes) {
            buf.writeVarInt(recipe.ingredients().size());
            for (ItemStack ingredient : recipe.ingredients()) {
                writeItem(buf, ingredient);
            }
            writeItem(buf, recipe.result());
            buf.writeVarInt(recipe.activity().ordinal());
        }
    }

    private static void writeItem(RegistryFriendlyByteBuf buf, ItemStack stack) {
        buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        buf.writeVarInt(Math.max(1, stack.getCount()));
    }

    private static ItemStack readItem(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int count = buf.readVarInt();
        Item item = BuiltInRegistries.ITEM.get(id);
        return new ItemStack(item == null ? Items.AIR : item, Math.max(1, count));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof WithdrawCapableMenu menu) {
                menu.setNetworkRecipes(recipes);
            }
        });
    }
}
