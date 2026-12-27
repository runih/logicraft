package net.okkara.logicraft.item.module;

import net.minecraft.core.HolderLookup;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.okkara.logicraft.blockentity.pipe.ChemicalPorts;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.item.PowerUpgradeItem;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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
    /** Request: drop to world. Extractor: blacklist. Basic: accept everything. Polymorph: allow taking the last item of a kind. Supply Mod: active (pull from the network) instead of passive. */
    public static final String TOGGLE = "Toggle";
    public static final String FURNACE_MODE = "FurnaceMode";
    /** Request: wait until the network holds the whole missing amount before fetching (stored inverted so existing modules stay partial). */
    public static final String WAIT_FULL = "WaitFull";
    /** Request: keep the filter's amount in every slot of the attached inventory instead of in total. */
    public static final String PER_SLOT = "PerSlot";

    /** Supply Mod: the namespaces of the mods it works on. */
    public static final String MODS = "Mods";
    /** Supply Mod: the one phantom slot whose item's mod the Add button adds. */
    public static final String MOD_PICK = "ModPick";
    /** Which face of the neighbouring block a fluid module works on: 0 = Auto, else a Direction's 3D data value + 1. */
    public static final String FACE = "Face";

    private static final String ROOT = "ModuleConfig";

    /** Whether a module of this type has a configuration screen. */
    public static boolean isConfigurable(ModuleType type) {
        return switch (type) {
            case SUPPLY, EXTRACTOR, BASIC, SUPPLY_MOD, CRAFTING, POLYMORPH, POWER, REDSTONE, LOGIC, FLUID_EXTRACTOR, FLUID_OUTLET -> true;
            case PROVIDER, FLUID_PROVIDER -> false;
        };
    }

    /**
     * Whether a fluid module lets {@code fluid} through. Its filter slots hold containers (a bucket, a tank
     * item...) standing for the fluid inside; same whitelist/blacklist rule as the Extractor, and an empty
     * filter allows everything.
     */
    public static boolean fluidAllowed(ItemStack module, FluidStack fluid, HolderLookup.Provider registries) {
        return markerAllows(module, fluid, null, registries);
    }

    /** Like {@link #fluidAllowed}, for a Mekanism chemical; markers are Mekanism tanks (or similar) holding the chemical. */
    public static boolean chemicalAllowed(ItemStack module, ResourceLocation chemical, HolderLookup.Provider registries) {
        return markerAllows(module, FluidStack.EMPTY, chemical, registries);
    }

    /** A marker of either kind counts as "a filter is set", so a water-only filter doesn't let every gas through. */
    private static boolean markerAllows(ItemStack module, FluidStack fluid, @Nullable ResourceLocation chemical,
                                        HolderLookup.Provider registries) {
        boolean blacklist = flag(module, TOGGLE);
        boolean anySet = false;
        for (ItemStack marker : read(module, FILTERS, FILTER_SLOTS, registries)) {
            if (marker.isEmpty()) {
                continue;
            }
            FluidStack markedFluid = FluidUtil.getFluidContained(marker).orElse(FluidStack.EMPTY);
            ResourceLocation markedChemical = markedFluid.isEmpty() ? ChemicalPorts.containedIn(marker) : null;
            if (markedFluid.isEmpty() && markedChemical == null) {
                continue;
            }
            anySet = true;
            boolean same = chemical == null
                    ? !markedFluid.isEmpty() && FluidStack.isSameFluidSameComponents(markedFluid, fluid)
                    : chemical.equals(markedChemical);
            if (same) {
                return !blacklist;
            }
        }
        return !anySet || blacklist;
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

    /** The mod namespaces a Supply Mod module works on, in the order they were added. */
    public static List<String> mods(ItemStack module) {
        ListTag list = root(module).getList(MODS, Tag.TAG_STRING);
        List<String> mods = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            mods.add(list.getString(i));
        }
        return mods;
    }

    /** Adds {@code namespace} unless it is already listed; returns whether it was added. */
    public static boolean addMod(ItemStack module, String namespace) {
        if (mods(module).contains(namespace)) {
            return false;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, module, tag -> {
            CompoundTag config = tag.getCompound(ROOT);
            ListTag list = config.getList(MODS, Tag.TAG_STRING);
            list.add(StringTag.valueOf(namespace));
            config.put(MODS, list);
            tag.put(ROOT, config);
        });
        return true;
    }

    /** Removes the mod at {@code index} of {@link #mods}; returns whether there was one. */
    public static boolean removeMod(ItemStack module, int index) {
        if (index < 0 || index >= mods(module).size()) {
            return false;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, module, tag -> {
            CompoundTag config = tag.getCompound(ROOT);
            ListTag list = config.getList(MODS, Tag.TAG_STRING);
            list.remove(index);
            config.put(MODS, list);
            tag.put(ROOT, config);
        });
        return true;
    }

    public static String namespaceOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    /** The mod's own display name ("Create"), or the namespace itself when the mod isn't loaded. */
    public static String modDisplayName(String namespace) {
        return ModList.get().getModContainerById(namespace)
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(namespace);
    }

    /** The face of the neighbouring block a fluid module is set to, or null for Auto. */
    @Nullable
    public static net.minecraft.core.Direction face(ItemStack module) {
        int value = getInt(module, FACE, 0);
        return value <= 0 || value > 6 ? null : net.minecraft.core.Direction.from3DDataValue(value - 1);
    }

    public static int getInt(ItemStack module, String key, int fallback) {
        CompoundTag root = root(module);
        return root.contains(key) ? root.getInt(key) : fallback;
    }

    public static void setInt(ItemStack module, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, module, tag -> {
            CompoundTag config = tag.getCompound(ROOT);
            config.putInt(key, value);
            tag.put(ROOT, config);
        });
    }

    @Nullable
    public static UUID getUuid(ItemStack module, String key) {
        CompoundTag root = root(module);
        return root.hasUUID(key) ? root.getUUID(key) : null;
    }

    public static void setUuid(ItemStack module, String key, UUID value) {
        CustomData.update(DataComponents.CUSTOM_DATA, module, tag -> {
            CompoundTag config = tag.getCompound(ROOT);
            config.putUUID(key, value);
            tag.put(ROOT, config);
        });
    }

    /** The raw tag stored under {@code key}, or an empty one. */
    public static CompoundTag getTag(ItemStack module, String key) {
        return root(module).getCompound(key);
    }

    public static void setTag(ItemStack module, String key, CompoundTag value) {
        CustomData.update(DataComponents.CUSTOM_DATA, module, tag -> {
            CompoundTag config = tag.getCompound(ROOT);
            config.put(key, value);
            tag.put(ROOT, config);
        });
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
