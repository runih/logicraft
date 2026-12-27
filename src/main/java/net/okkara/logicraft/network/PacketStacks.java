package net.okkara.logicraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/**
 * Writes a stack with all of its data components (another mod's block materials, enchantments, ...) but an
 * arbitrary count: the vanilla stack codecs cap the count, which doesn't fit a display total.
 */
final class PacketStacks {

    static void write(RegistryFriendlyByteBuf buf, ItemStack stack) {
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack.copyWithCount(1));
        buf.writeVarInt(stack.getCount());
    }

    static ItemStack read(RegistryFriendlyByteBuf buf) {
        ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        int count = buf.readVarInt();
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(count);
    }

    private PacketStacks() {
    }
}
