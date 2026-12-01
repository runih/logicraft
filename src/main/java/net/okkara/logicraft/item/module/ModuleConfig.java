package net.okkara.logicraft.item.module;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.item.PowerUpgradeItem;

import java.util.ArrayList;
import java.util.List;

/**
 * A module's own settings (filters, toggles, crafting recipe), stored in the module stack's custom
 * data like {@link PowerLink}. The settings travel with the item, so the pipe's cog button and
 * right-clicking the module in hand edit exactly the same data, and a Modular Pipe just reads them
 * off whatever stacks sit in its slots.
 */
public final class ModuleConfig {

    public static final int FILTER_SLOTS = 9;
    public static final int PATTERN_SLOTS = 9;
    public static final int POWER_UPGRADE_SLOTS = 4;
    /** RF per tick a Power module delivers with no upgrades. */
    public static final int BASE_POWER_RATE = 500;

    /** Request: what to keep stocked. Extractor: whitelist/blacklist. Basic: items this destination takes. */
    public static final String FILTERS = "Filters";
    public static final String PATTERN = "Pattern";
    public static final String INGREDIENT = "Ingredient";
    /** Power: the Power Upgrades that raise its RF/t. */
    public static final String UPGRADES = "Upgrades";
    /** Request: drop to world. Extractor: blacklist. Basic: accept everything. Polymorph: allow taking the last item of a kind. Sorter: match the exact filter items instead of their whole mods. */
    public static final String TOGGLE = "Toggle";
    public static final String FURNACE_MODE = "FurnaceMode";
    /** Request: wait until the network holds the whole missing amount before fetching (stored inverted so existing modules stay partial). */
    public static final String WAIT_FULL = "WaitFull";
    /** Request: keep the filter's amount in every slot of the attached inventory instead of in total. */
    public static final String PER_SLOT = "PerSlot";

    private static final String ROOT = "ModuleConfig";

    /** Whether a module of this type has a configuration screen. */
    public static boolean isConfigurable(ModuleType type) {
        return switch (type) {
            case REQUEST, EXTRACTOR, BASIC, SORTER, CRAFTING, POLYMORPH, POWER -> true;
            case SUPPLY -> false;
        };
    }

    private static CompoundTag root(ItemStack module) {
        CustomData data = module.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag().getCompound(ROOT);
    }

    /** A snapshot of the stacks stored under {@code key}, always {@code size} long. */
    public static List<ItemStack> read(ItemStack module, String key, int size, HolderLookup.Provider registries) {
        ItemStackHandler handler = new ItemStackHandler(size);
        CompoundTag root = root(module);
        if (root.contains(key)) {
            handler.deserializeNBT(registries, root.getCompound(key));
        }
        List<ItemStack> stacks = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            stacks.add(i < handler.getSlots() ? handler.getStackInSlot(i) : ItemStack.EMPTY);
        }
        return stacks;
    }

    /** Whether any slot under {@code key} holds a stack matching {@code stack}. */
    public static boolean contains(ItemStack module, String key, int size, HolderLookup.Provider registries, ItemStack stack) {
        for (ItemStack filter : read(module, key, size, registries)) {
            if (!filter.isEmpty() && ItemStack.isSameItemSameComponents(filter, stack)) {
                return true;
            }
        }
        return false;
    }

    /** A live handler over {@code key}: every change is written straight back to {@code module} and then reported to {@code onChange}. */
    public static ItemStackHandler handler(ItemStack module, String key, int size, HolderLookup.Provider registries, Runnable onChange) {
        ItemStackHandler handler = new ItemStackHandler(size) {
            @Override
            protected void onContentsChanged(int slot) {
                CompoundTag saved = serializeNBT(registries);
                CustomData.update(DataComponents.CUSTOM_DATA, module, tag -> {
                    CompoundTag config = tag.getCompound(ROOT);
                    config.put(key, saved);
                    tag.put(ROOT, config);
                });
                onChange.run();
            }
        };
        CompoundTag root = root(module);
        if (root.contains(key)) {
            handler.deserializeNBT(registries, root.getCompound(key));
        }
        return handler;
    }

    /** RF per tick a Power module delivers: the base rate plus what its Power Upgrades add. */
    public static int powerRate(ItemStack module, HolderLookup.Provider registries) {
        return powerRate(read(module, UPGRADES, POWER_UPGRADE_SLOTS, registries));
    }

    public static int powerRate(List<ItemStack> upgrades) {
        int rate = BASE_POWER_RATE;
        for (ItemStack upgrade : upgrades) {
            if (upgrade.getItem() instanceof PowerUpgradeItem item) {
                rate += item.tier().upgradeRateBonus();
            }
        }
        return rate;
    }

    public static boolean flag(ItemStack module, String key) {
        return root(module).getBoolean(key);
    }

    public static void setFlag(ItemStack module, String key, boolean value) {
        CustomData.update(DataComponents.CUSTOM_DATA, module, tag -> {
            CompoundTag config = tag.getCompound(ROOT);
            config.putBoolean(key, value);
            tag.put(ROOT, config);
        });
    }

    private ModuleConfig() {
    }
}
