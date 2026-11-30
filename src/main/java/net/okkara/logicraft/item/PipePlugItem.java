package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Right-click the side of a pipe with it to stop that side linking to a neighbouring pipe (or
 * inventory) — handled in {@link net.okkara.logicraft.logistics.PipePlugHandler}. Sneak + empty hand
 * on a plug takes it back off.
 */
public class PipePlugItem extends Item {

    public PipePlugItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.logicraft.pipe_plug.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
