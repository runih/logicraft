package net.okkara.logicraft.registry;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.okkara.logicraft.item.ChemicalContent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.storage.EmptyStorageCardIngredient;
import net.okkara.logicraft.item.storage.StorageCardContents;

/**
 * Registers data components (typed data attached to an item stack, such as a storage card's
 * contents) and the custom ingredient types used in recipes.
 */
public final class ModDataComponents {

    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, LogiCraftMod.MODID);
    public static final DeferredRegister<IngredientType<?>> INGREDIENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.INGREDIENT_TYPES, LogiCraftMod.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<StorageCardContents>> STORAGE_CONTENTS =
            COMPONENTS.register("storage_contents", () -> DataComponentType.<StorageCardContents>builder()
                    .persistent(StorageCardContents.CODEC)
                    .networkSynchronized(StorageCardContents.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TABLET_ENERGY =
            COMPONENTS.register("tablet_energy", () -> DataComponentType.<Integer>builder()
                    .persistent(ExtraCodecs.NON_NEGATIVE_INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> CAPSULE_FLUID =
            COMPONENTS.register("capsule_fluid", () -> DataComponentType.<SimpleFluidContent>builder()
                    .persistent(SimpleFluidContent.CODEC)
                    .networkSynchronized(SimpleFluidContent.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CELL_ENERGY =
            COMPONENTS.register("cell_energy", () -> DataComponentType.<Integer>builder()
                    .persistent(ExtraCodecs.NON_NEGATIVE_INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT)
                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ChemicalContent>> CAPSULE_CHEMICAL =
            COMPONENTS.register("capsule_chemical", () -> DataComponentType.<ChemicalContent>builder()
                    .persistent(ChemicalContent.CODEC)
                    .networkSynchronized(ChemicalContent.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<IngredientType<?>, IngredientType<EmptyStorageCardIngredient>> EMPTY_CARD_INGREDIENT =
            INGREDIENT_TYPES.register("empty_storage_card", () -> new IngredientType<>(EmptyStorageCardIngredient.CODEC));

    private ModDataComponents() {
    }
}
