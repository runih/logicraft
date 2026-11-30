package net.okkara.logicraft.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.registry.ModRecipes;

/** One solid block, alone in the crafting grid, becomes {@value #YIELD} facades looking like it. */
public class FacadeRecipe extends CustomRecipe {

    public static final int YIELD = 6;

    public FacadeRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack onlyStack(CraftingInput input) {
        ItemStack found = ItemStack.EMPTY;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (!found.isEmpty()) {
                return ItemStack.EMPTY;
            }
            found = stack;
        }
        return found;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return onlyStack(input).getItem() instanceof BlockItem block && FacadeItem.isAllowed(block.getBlock().defaultBlockState());
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return onlyStack(input).getItem() instanceof BlockItem block ? FacadeItem.of(block.getBlock(), YIELD) : ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.FACADE_SERIALIZER.get();
    }
}
