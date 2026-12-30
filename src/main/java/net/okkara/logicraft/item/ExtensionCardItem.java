package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.item.module.ExtensionLink;

import java.util.List;
import java.util.UUID;

/** Blank until shown to a Crafting module's Extensions tab, which stamps it with a link id; an Extension module holding the same id is fed by that Crafting module. */
public class ExtensionCardItem extends Item {

    public ExtensionCardItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return ExtensionLink.get(stack) != null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        UUID id = ExtensionLink.get(stack);
        tooltip.add(id == null
                ? Component.translatable("item.logicraft.extension_card.blank").withStyle(ChatFormatting.GRAY)
                : Component.translatable("item.logicraft.extension_card.linked", ExtensionLink.shortId(id)).withStyle(ChatFormatting.GREEN));
    }
}
