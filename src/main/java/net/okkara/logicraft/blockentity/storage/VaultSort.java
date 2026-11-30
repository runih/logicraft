package net.okkara.logicraft.blockentity.storage;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.Locale;
import java.util.function.ToIntFunction;

/** The orders a vault's contents can be sorted into. */
public enum VaultSort {
    NAME,
    AMOUNT,
    MOD;

    public static VaultSort byIndex(int index) {
        VaultSort[] all = values();
        return index >= 0 && index < all.length ? all[index] : NAME;
    }

    /** {@code totalOf} gives the amount of an item kind stored across the whole vault. */
    Comparator<ItemStack> comparator(ToIntFunction<ItemStack> totalOf) {
        Comparator<ItemStack> byName = Comparator.comparing((ItemStack s) -> s.getHoverName().getString().toLowerCase(Locale.ROOT))
                .thenComparing(s -> idOf(s).toString())
                .thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());
        return switch (this) {
            case NAME -> byName;
            case AMOUNT -> Comparator.comparingInt(totalOf).reversed().thenComparing(byName);
            case MOD -> Comparator.comparing((ItemStack s) -> idOf(s).getNamespace()).thenComparing(byName);
        };
    }

    private static ResourceLocation idOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
