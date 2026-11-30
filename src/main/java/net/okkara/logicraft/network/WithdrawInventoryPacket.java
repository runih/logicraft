package net.okkara.logicraft.network;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.menu.WithdrawCapableMenu;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: the network's current aggregated inventory, one merged entry per distinct
 * item+tag. Counts are arbitrarily large display totals, not real stacks, so this hand-rolls the
 * item encoding instead of a vanilla item stream codec — those clamp count to a single byte and
 * don't fit an arbitrary display total.
 */
public class WithdrawInventoryPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<WithdrawInventoryPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "withdraw_inventory"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WithdrawInventoryPacket> STREAM_CODEC =
            StreamCodec.of((buf, packet) -> packet.encode(buf), WithdrawInventoryPacket::new);

    private final List<ItemStack> items;

    public WithdrawInventoryPacket(List<ItemStack> items) {
        this.items = items;
    }

    public WithdrawInventoryPacket(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<ItemStack> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            read.add(readEntry(buf));
        }
        this.items = read;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(items.size());
        for (ItemStack stack : items) {
            writeEntry(buf, stack);
        }
    }

    private static void writeEntry(RegistryFriendlyByteBuf buf, ItemStack stack) {
        buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        buf.writeVarInt(stack.getCount());
        buf.writeNbt(customTagOf(stack));
    }

    private static ItemStack readEntry(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int count = buf.readVarInt();
        CompoundTag tag = buf.readNbt();
        Item item = BuiltInRegistries.ITEM.get(id);
        ItemStack stack = new ItemStack(item == null ? Items.AIR : item, count);
        if (tag != null) {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        return stack;
    }

    @Nullable
    private static CompoundTag customTagOf(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null ? null : customData.copyTag();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof WithdrawCapableMenu menu) {
                menu.setNetworkInventory(items);
            }
        });
    }
}
