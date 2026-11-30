package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Lets a Routing pipe carry RF from a Power Converter: drop it into the pipe's upgrade slot or
 * right-click the pipe with it.
 */
public class PowerUpgradeItem extends Item {

    public PowerUpgradeItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.logicraft.power_upgrade.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
