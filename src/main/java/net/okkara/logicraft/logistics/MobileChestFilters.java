package net.okkara.logicraft.logistics;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/** The filter items of a Mobile Chest, stored in the item's custom data. */
public final class MobileChestFilters {

    /** Filters a chest can store; the window of a Mobile Chest shows {@value #SMALL_COUNT}, a Large Mobile Chest all of them. */
    public static final int COUNT = 5;
    public static final int SMALL_COUNT = 3;
    /** The number of a filtered item the inventory is kept at. */
    public static final int TARGET = 64;

    private static final String TAG = "MobileFilters";
    private static final String ENABLED_TAG = "MobileEnabled";

    private MobileChestFilters() {
    }

    /** Whether the chest collects and balances items; on unless switched off. */
    public static boolean isEnabled(ItemStack chest) {
        CustomData data = chest.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(ENABLED_TAG) || data.copyTag().getBoolean(ENABLED_TAG);
    }

    public static void setEnabled(ItemStack chest, boolean enabled) {
        chest.update(DataComponents.CUSTOM_DATA, CustomData.EMPTY, data -> data.update(tag -> tag.putBoolean(ENABLED_TAG, enabled)));
    }

    public static List<ItemStack> read(ItemStack chest, HolderLookup.Provider registries) {
        List<ItemStack> filters = new ArrayList<>(COUNT);
        CustomData data = chest.get(DataComponents.CUSTOM_DATA);
        ItemStackHandler handler = new ItemStackHandler(COUNT);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            if (tag.contains(TAG)) {
                handler.deserializeNBT(registries, tag.getCompound(TAG));
            }
        }
        for (int i = 0; i < COUNT; i++) {
            // Chests saved before the Large Mobile Chest only stored 3 filters.
            filters.add(i < handler.getSlots() ? handler.getStackInSlot(i).copy() : ItemStack.EMPTY);
        }
        return filters;
    }

    public static void write(ItemStack chest, List<ItemStack> filters, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(COUNT);
        for (int i = 0; i < COUNT && i < filters.size(); i++) {
            handler.setStackInSlot(i, filters.get(i));
        }
        CompoundTag saved = handler.serializeNBT(registries);
        chest.update(DataComponents.CUSTOM_DATA, CustomData.EMPTY, data -> data.update(tag -> tag.put(TAG, saved)));
    }
}
