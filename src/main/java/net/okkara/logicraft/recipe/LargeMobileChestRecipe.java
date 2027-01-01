package net.okkara.logicraft.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.logistics.MobileChestFilters;
import net.okkara.logicraft.registry.ModItems;
import net.okkara.logicraft.registry.ModRecipes;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Two Mobile Chests of the same colour (or both undyed), anywhere in the grid, make one Large Mobile Chest holding both contents. */
public class LargeMobileChestRecipe extends CustomRecipe {

    private static final int SINGLE_SIZE = 27;

    public LargeMobileChestRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static List<ItemStack> chests(CraftingInput input) {
        List<ItemStack> chests = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (!stack.is(ModItems.MOBILE_CHEST.get())) {
                return List.of();
            }
            chests.add(stack);
        }
        return chests;
    }

    private static Integer color(ItemStack chest) {
        DyedItemColor dyed = chest.get(DataComponents.DYED_COLOR);
        return dyed == null ? null : dyed.rgb();
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        List<ItemStack> chests = chests(input);
        return chests.size() == 2 && Objects.equals(color(chests.get(0)), color(chests.get(1)));
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        List<ItemStack> chests = chests(input);
        ItemStack result = new ItemStack(ModItems.LARGE_MOBILE_CHEST.get());
        if (chests.size() != 2) {
            return result;
        }
        NonNullList<ItemStack> contents = NonNullList.withSize(SINGLE_SIZE * 2, ItemStack.EMPTY);
        for (int half = 0; half < 2; half++) {
            NonNullList<ItemStack> saved = NonNullList.withSize(SINGLE_SIZE, ItemStack.EMPTY);
            chests.get(half).getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(saved);
            for (int i = 0; i < SINGLE_SIZE; i++) {
                contents.set(half * SINGLE_SIZE + i, saved.get(i));
            }
        }
        result.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        DyedItemColor dyed = chests.get(0).get(DataComponents.DYED_COLOR);
        if (dyed != null) {
            result.set(DataComponents.DYED_COLOR, dyed);
        }

        // Filters of both chests, without duplicates, up to the filter limit; switched off only if both were.
        List<ItemStack> filters = new ArrayList<>();
        for (ItemStack chest : chests) {
            for (ItemStack filter : MobileChestFilters.read(chest, registries)) {
                if (!filter.isEmpty() && filters.size() < MobileChestFilters.COUNT
                        && filters.stream().noneMatch(f -> ItemStack.isSameItemSameComponents(f, filter))) {
                    filters.add(filter);
                }
            }
        }
        while (filters.size() < MobileChestFilters.COUNT) {
            filters.add(ItemStack.EMPTY);
        }
        MobileChestFilters.write(result, filters, registries);
        MobileChestFilters.setEnabled(result, MobileChestFilters.isEnabled(chests.get(0)) || MobileChestFilters.isEnabled(chests.get(1)));
        return result;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.LARGE_MOBILE_CHEST_SERIALIZER.get();
    }
}
