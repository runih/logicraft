package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.UUID;

/**
 * Carries a redstone channel. Blank until it is put in an Input Redstone Link, which stamps it with
 * its own channel; an Output Redstone Link holding a stamped key then follows that Input.
 */
public class SignalKeyItem extends Item {

    public SignalKeyItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return SignalLink.get(stack) != null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        UUID channel = SignalLink.get(stack);
        if (channel == null) {
            tooltip.add(Component.translatable("item.logicraft.signal_key.blank").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.logicraft.signal_key.channel", SignalLink.shortId(channel)).withStyle(ChatFormatting.RED));
        }
    }
}
