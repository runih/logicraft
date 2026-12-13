package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.registry.ModItems;

import java.util.List;
import java.util.UUID;

/**
 * A Signal Key that comes stamped, in pairs: both keys of a craft carry the same fresh channel. One goes in an Output Redstone Link,
 * the other in a Remote Chest, whose signal toggle then drives that Output from anywhere.
 */
public class PairedSignalKeyItem extends SignalKeyItem {

    public PairedSignalKeyItem(Properties properties) {
        super(properties);
    }

    /** {@code count} keys sharing one new channel. */
    public static ItemStack pair(int count) {
        ItemStack stack = new ItemStack(ModItems.PAIRED_SIGNAL_KEY.get(), count);
        SignalLink.stamp(stack, UUID.randomUUID());
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.logicraft.paired_signal_key.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
