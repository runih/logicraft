package net.okkara.logicraft.network;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketStacksTest {

    @Test
    void componentsAndLargeCountsSurviveTheRoundTrip() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(),
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        ItemStack stack = new ItemStack(Items.STONE, 5000);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Oak shingle"));

        PacketStacks.write(buf, stack);
        ItemStack read = PacketStacks.read(buf);

        assertEquals(5000, read.getCount());
        assertTrue(ItemStack.isSameItemSameComponents(stack, read));
        assertEquals("Oak shingle", read.getHoverName().getString());
    }
}
