package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Blank until it is put in a Remote Vault's card slot, which links it to that vault. A Remote Chest holding linked cards opens those vaults from anywhere. */
public class RemoteKeyCardItem extends Item {

    public RemoteKeyCardItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return RemoteLink.get(stack) != null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        RemoteLink.Link link = RemoteLink.get(stack);
        tooltip.add(link == null
                ? Component.translatable("item.logicraft.remote_key_card.blank").withStyle(ChatFormatting.GRAY)
                : Component.translatable("item.logicraft.remote_key_card.linked", RemoteLink.describe(link)).withStyle(ChatFormatting.GREEN));
    }
}
