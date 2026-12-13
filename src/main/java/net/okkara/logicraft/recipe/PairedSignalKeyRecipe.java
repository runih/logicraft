package net.okkara.logicraft.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.registry.ModItems;
import net.okkara.logicraft.registry.ModRecipes;

/**
 * Two blank Signal Keys with an Ender Pearl between them, in a row or a column, make two Paired Signal Keys on a new shared channel
 * (a plain recipe could not give each craft its own).
 */
public class PairedSignalKeyRecipe extends CustomRecipe {

    public PairedSignalKeyRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static boolean isBlankKey(ItemStack stack) {
        return stack.is(ModItems.SIGNAL_KEY.get()) && SignalLink.get(stack) == null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        boolean line = input.width() == 3 && input.height() == 1 || input.width() == 1 && input.height() == 3;
        return line && isBlankKey(input.getItem(0)) && input.getItem(1).is(Items.ENDER_PEARL) && isBlankKey(input.getItem(2));
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack result = PairedSignalKeyItem.pair(2);
        for (int i = 0; i < input.size(); i++) {
            if (input.getItem(i).has(DataComponents.DYED_COLOR)) {
                result.set(DataComponents.DYED_COLOR, input.getItem(i).get(DataComponents.DYED_COLOR));
                break;
            }
        }
        return result;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= 3 || height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.PAIRED_SIGNAL_KEY_SERIALIZER.get();
    }
}
