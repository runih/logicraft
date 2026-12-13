package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.menu.RemoteVaultMenu;

import java.util.List;

/**
 * A portable window onto Remote Vaults. It holds up to {@link #KEYS} linked {@link RemoteKeyCardItem}s (kept in the stack as a
 * container) and opens the vault of the active one, wherever it is, even in another dimension, as long as that vault is loaded.
 */
public class RemoteChestItem extends Item {

    public static final int KEYS = 5;
    private static final String ACTIVE = "ActiveCard";

    public RemoteChestItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static NonNullList<ItemStack> keys(ItemStack chest) {
        NonNullList<ItemStack> keys = NonNullList.withSize(KEYS, ItemStack.EMPTY);
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(keys);
        return keys;
    }

    public static void setKeys(ItemStack chest, List<ItemStack> keys) {
        chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(keys));
    }

    public static int active(ItemStack chest) {
        CustomData data = chest.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Mth.clamp(data.copyTag().getInt(ACTIVE), 0, KEYS - 1);
    }

    public static void setActive(ItemStack chest, int index) {
        int clamped = Mth.clamp(index, 0, KEYS - 1);
        CustomData.update(DataComponents.CUSTOM_DATA, chest, tag -> tag.putInt(ACTIVE, clamped));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            RemoteVaultMenu.openFromChest(serverPlayer, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        long linked = keys(stack).stream().filter(key -> RemoteLink.get(key) != null).count();
        tooltip.add(Component.translatable("item.logicraft.remote_chest.cards", linked, KEYS).withStyle(ChatFormatting.GRAY));
        RemoteLink.Link link = RemoteLink.get(keys(stack).get(active(stack)));
        if (link != null) {
            tooltip.add(Component.translatable("item.logicraft.remote_chest.active", RemoteLink.describe(link)).withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("item.logicraft.remote_chest.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
