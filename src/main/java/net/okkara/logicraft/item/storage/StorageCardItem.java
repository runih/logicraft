package net.okkara.logicraft.item.storage;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.registry.ModDataComponents;

import java.util.List;

/**
 * Sets how many item slots a Storage Vault has. Mk. I equals a double chest (54 slots) and every
 * further tier doubles it. The card carries its items with it (see {@link StorageCardContents}).
 */
public class StorageCardItem extends Item {

    public static final int MAX_TIER = 5;
    /** The Creative Card: 54 slots like Mk. I, but every item put into a slot becomes infinite. */
    public static final int CREATIVE_TIER = MAX_TIER + 1;
    private static final int BASE_SLOTS = 54;

    private final int tier;

    public StorageCardItem(Properties properties, int tier) {
        super(properties);
        this.tier = tier;
    }

    public int tier() {
        return tier;
    }

    public int capacity() {
        return capacityOfTier(tier);
    }

    public static int capacityOfTier(int tier) {
        return tier <= 0 ? 0 : tier >= CREATIVE_TIER ? BASE_SLOTS : BASE_SLOTS << (tier - 1);
    }

    public static boolean isCreative(int tier) {
        return tier == CREATIVE_TIER;
    }

    public static int tierOf(ItemStack stack) {
        return stack.getItem() instanceof StorageCardItem card ? card.tier : 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int used = stack.getOrDefault(ModDataComponents.STORAGE_CONTENTS.get(), StorageCardContents.EMPTY).used();
        tooltip.add(Component.translatable("item.logicraft.storage_card.used", used, capacity()).withStyle(ChatFormatting.AQUA));
        if (isCreative(tier)) {
            tooltip.add(Component.translatable("item.logicraft.storage_card_creative.hint").withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.translatable("item.logicraft.storage_card_creative.clear").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("item.logicraft.storage_card.hint").withStyle(ChatFormatting.GRAY));
    }
}
