package net.okkara.logicraft.item.memory;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/** The saved patterns of a {@link RecipeMemoryItem}, kept in the stack's custom data. */
public final class RecipeMemory {

    public static final int PATTERN_SIZE = 9;

    private static final String ROOT = "RecipeMemory";
    private static final String RECIPES = "Recipes";

    public static int capacity(ItemStack memory) {
        return memory.getItem() instanceof RecipeMemoryItem item ? item.capacity() : 0;
    }

    private static ListTag recipes(ItemStack memory) {
        CustomData data = memory.get(DataComponents.CUSTOM_DATA);
        return data == null ? new ListTag() : data.copyTag().getCompound(ROOT).getList(RECIPES, Tag.TAG_COMPOUND);
    }

    public static int count(ItemStack memory) {
        return recipes(memory).size();
    }

    /** Every saved pattern, each exactly {@link #PATTERN_SIZE} stacks long. */
    public static List<List<ItemStack>> read(ItemStack memory, HolderLookup.Provider registries) {
        List<List<ItemStack>> result = new ArrayList<>();
        for (Tag tag : recipes(memory)) {
            ItemStackHandler handler = new ItemStackHandler(PATTERN_SIZE);
            handler.deserializeNBT(registries, (CompoundTag) tag);
            List<ItemStack> pattern = new ArrayList<>(PATTERN_SIZE);
            for (int i = 0; i < PATTERN_SIZE; i++) {
                pattern.add(handler.getStackInSlot(i));
            }
            result.add(pattern);
        }
        return result;
    }

    /** Saves {@code pattern}; false if the memory is full, the pattern is empty, or it is already saved. */
    public static boolean add(ItemStack memory, List<ItemStack> pattern, HolderLookup.Provider registries) {
        if (count(memory) >= capacity(memory) || pattern.stream().allMatch(ItemStack::isEmpty)) {
            return false;
        }
        for (List<ItemStack> saved : read(memory, registries)) {
            if (samePattern(saved, pattern)) {
                return false;
            }
        }
        ItemStackHandler handler = new ItemStackHandler(PATTERN_SIZE);
        for (int i = 0; i < PATTERN_SIZE && i < pattern.size(); i++) {
            handler.setStackInSlot(i, pattern.get(i).isEmpty() ? ItemStack.EMPTY : pattern.get(i).copyWithCount(1));
        }
        CompoundTag entry = handler.serializeNBT(registries);
        update(memory, list -> list.add(entry));
        return true;
    }

    public static void remove(ItemStack memory, int index) {
        update(memory, list -> {
            if (index >= 0 && index < list.size()) {
                list.remove(index);
            }
        });
    }

    public static boolean samePattern(List<ItemStack> a, List<ItemStack> b) {
        for (int i = 0; i < PATTERN_SIZE; i++) {
            ItemStack x = i < a.size() ? a.get(i) : ItemStack.EMPTY;
            ItemStack y = i < b.size() ? b.get(i) : ItemStack.EMPTY;
            if (x.isEmpty() != y.isEmpty() || !x.isEmpty() && !ItemStack.isSameItemSameComponents(x, y)) {
                return false;
            }
        }
        return true;
    }

    private static void update(ItemStack memory, java.util.function.Consumer<ListTag> change) {
        CustomData.update(DataComponents.CUSTOM_DATA, memory, tag -> {
            CompoundTag root = tag.getCompound(ROOT);
            ListTag list = root.getList(RECIPES, Tag.TAG_COMPOUND);
            change.accept(list);
            root.put(RECIPES, list);
            tag.put(ROOT, root);
        });
    }

    private RecipeMemory() {
    }
}
