package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.block.pipe.PipeTier;

import java.util.List;

/**
 * Lets a Routing pipe carry RF from a Power Converter: drop it into the pipe's upgrade slot or
 * right-click the pipe with it. In a Power Converter's upgrade slot it raises the converter's
 * transfer rate and buffer by an amount that depends on its tier.
 */
public class PowerUpgradeItem extends Item {

    private final PipeTier tier;

    public PowerUpgradeItem(Properties properties, PipeTier tier) {
        super(properties);
        this.tier = tier;
    }

    public PipeTier tier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.logicraft.power_upgrade.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(tier.routingTooltip());
        tooltip.add(tier.transitSpeedTooltip());
        tooltip.add(tier.upgradeTooltip());
    }
}
