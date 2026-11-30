package net.okkara.logicraft.item.memory;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * A memory chip for the Improved Crafting Grid. It holds a number of saved 3x3 patterns in its own
 * custom data (see {@link RecipeMemory}), so moving the chip to another grid moves the recipes with it.
 */
public class RecipeMemoryItem extends Item {

    /** How many recipes each memory tier holds, Mk. I to Mk. IV. */
    public static final int[] TIER_CAPACITY = {5, 9, 18, 36};

    private final int tier;

    public RecipeMemoryItem(Properties properties, int tier) {
        super(properties);
        this.tier = tier;
    }

    public int capacity() {
        return TIER_CAPACITY[tier];
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.logicraft.recipe_memory.stored", RecipeMemory.count(stack), capacity())
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.logicraft.recipe_memory.hint").withStyle(ChatFormatting.GRAY));
    }
}
