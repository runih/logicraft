package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Goes into an Autocrafter's upgrade slot: it then reports what it is doing as a redstone level. */
public class RedstoneUpgradeItem extends Item {

    public RedstoneUpgradeItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.logicraft.redstone_upgrade.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
