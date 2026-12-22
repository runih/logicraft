package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.menu.CardConfigMenu;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Blank until it is put in the Link slot of a Remote Vault or Improved Crafting Grid. A Logistics Tablet holding linked cards opens them from anywhere. */
public class RemoteKeyCardItem extends Item {

    public RemoteKeyCardItem(Properties properties) {
        super(properties);
    }

    /** Right-click in the air to name the card and give it a Paired Signal Key, whose toggle then shows under it in the tablet. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> new CardConfigMenu(id, inventory, hand),
                    stack.getHoverName()), buf -> buf.writeBoolean(hand == InteractionHand.MAIN_HAND));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** The Paired Signal Key stored in the card, or empty. */
    public static ItemStack signalKey(ItemStack card) {
        NonNullList<ItemStack> key = NonNullList.withSize(1, ItemStack.EMPTY);
        card.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(key);
        return key.get(0).getItem() instanceof PairedSignalKeyItem ? key.get(0) : ItemStack.EMPTY;
    }

    public static void setSignalKey(ItemStack card, ItemStack key) {
        if (key.isEmpty()) {
            card.remove(DataComponents.CONTAINER);
        } else {
            card.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(key)));
        }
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
        ItemStack key = signalKey(stack);
        if (!key.isEmpty()) {
            tooltip.add(Component.translatable("item.logicraft.remote_key_card.signal", PairedSignalKeyItem.level(key)).withStyle(ChatFormatting.RED));
        }
    }
}
