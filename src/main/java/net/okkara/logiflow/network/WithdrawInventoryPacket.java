package net.okkara.logiflow.network;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.okkara.logiflow.menu.WithdrawCapableMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server -> client: the network's current aggregated inventory, one merged entry per distinct
 * item+tag. Counts are arbitrarily large display totals, not real stacks, so this hand-rolls the
 * item encoding instead of {@link FriendlyByteBuf#writeItem} — that method clamps count to a
 * single byte and drops NBT for most items, neither of which works here.
 */
public class WithdrawInventoryPacket {

    private final List<ItemStack> items;

    public WithdrawInventoryPacket(List<ItemStack> items) {
        this.items = items;
    }

    public WithdrawInventoryPacket(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<ItemStack> read = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            read.add(readEntry(buf));
        }
        this.items = read;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(items.size());
        for (ItemStack stack : items) {
            writeEntry(buf, stack);
        }
    }

    private static void writeEntry(FriendlyByteBuf buf, ItemStack stack) {
        buf.writeResourceLocation(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        buf.writeVarInt(stack.getCount());
        buf.writeNbt(stack.getTag());
    }

    private static ItemStack readEntry(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int count = buf.readVarInt();
        CompoundTag tag = buf.readNbt();
        Item item = ForgeRegistries.ITEMS.getValue(id);
        ItemStack stack = new ItemStack(item == null ? Items.AIR : item, count);
        if (tag != null) {
            stack.setTag(tag);
        }
        return stack;
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().player != null
                    && Minecraft.getInstance().player.containerMenu instanceof WithdrawCapableMenu menu) {
                menu.setNetworkInventory(items);
            }
        });
        context.setPacketHandled(true);
    }
}
