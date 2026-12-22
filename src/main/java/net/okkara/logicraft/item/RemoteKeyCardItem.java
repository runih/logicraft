package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.network.RenameCardPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Blank until it is put in the Link slot of a Remote Vault or Improved Crafting Grid. A Logistics Tablet holding linked cards opens them from anywhere. */
public class RemoteKeyCardItem extends Item {

    public RemoteKeyCardItem(Properties properties) {
        super(properties);
    }

    /** Right-click in the air to give the card a name, shown in the Logistics Tablet. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            net.okkara.logicraft.client.ClientHooks.openRenameCard(hand == InteractionHand.MAIN_HAND ? RenameCardPacket.MAIN_HAND : RenameCardPacket.OFF_HAND, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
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
