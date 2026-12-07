package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.List;
import java.util.UUID;

/**
 * Carries a redstone channel. Blank until it is put in an Input Redstone Link, which stamps it with
 * its own channel; an Output Redstone Link holding a stamped key then follows that Input.
 */
public class SignalKeyItem extends Item {

    /** The conduit colour of a key nobody has dyed: the redstone red the lasers always had. */
    public static final int DEFAULT_COLOR = 0xE53935;

    /** The key's dye colour as RGB (dyed in a crafting grid like leather armour), or {@link #DEFAULT_COLOR}; it is the colour of the laser the sender it sits in draws. */
    public static int colorOf(ItemStack stack) {
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        return dyed == null ? DEFAULT_COLOR : dyed.rgb() & 0xFFFFFF;
    }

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
