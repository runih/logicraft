package net.okkara.logiflow.registry;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.item.storage.EmptyStorageCardIngredient;
import net.okkara.logiflow.item.storage.StorageCardContents;

public final class ModDataComponents {

    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, LogiFlowMod.MODID);
    public static final DeferredRegister<IngredientType<?>> INGREDIENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.INGREDIENT_TYPES, LogiFlowMod.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<StorageCardContents>> STORAGE_CONTENTS =
            COMPONENTS.register("storage_contents", () -> DataComponentType.<StorageCardContents>builder()
                    .persistent(StorageCardContents.CODEC)
                    .networkSynchronized(StorageCardContents.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<IngredientType<?>, IngredientType<EmptyStorageCardIngredient>> EMPTY_CARD_INGREDIENT =
            INGREDIENT_TYPES.register("empty_storage_card", () -> new IngredientType<>(EmptyStorageCardIngredient.CODEC));

    private ModDataComponents() {
    }
}
