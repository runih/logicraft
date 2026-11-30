package net.okkara.logicraft.item.storage;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.okkara.logicraft.registry.ModDataComponents;

import java.util.stream.Stream;

/** Matches one kind of Storage Card, but only while it holds no items - so a full card can't be upgraded and lose its contents. */
public record EmptyStorageCardIngredient(Item item) implements ICustomIngredient {

    public static final MapCodec<EmptyStorageCardIngredient> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(EmptyStorageCardIngredient::item)).apply(i, EmptyStorageCardIngredient::new));

    @Override
    public boolean test(ItemStack stack) {
        return stack.is(item) && stack.getOrDefault(ModDataComponents.STORAGE_CONTENTS.get(), StorageCardContents.EMPTY).used() == 0;
    }

    @Override
    public Stream<ItemStack> getItems() {
        return Stream.of(new ItemStack(item));
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return ModDataComponents.EMPTY_CARD_INGREDIENT.get();
    }
}
