package net.okkara.logicraft.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.recipe.FabricatorRecipeSerializer;
import net.okkara.logicraft.recipe.ModuleFabricatorRecipe;
import net.okkara.logicraft.recipe.LargeMobileChestRecipe;
import net.okkara.logicraft.recipe.PairedSignalKeyRecipe;
import net.okkara.logicraft.recipe.PipeFabricatorRecipe;

/** Registers the recipe types and serializers used by the Pipe and Module Fabricators. */
public final class ModRecipes {

    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(BuiltInRegistries.RECIPE_TYPE, LogiCraftMod.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(BuiltInRegistries.RECIPE_SERIALIZER, LogiCraftMod.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<PipeFabricatorRecipe>> PIPE_FABRICATING_TYPE =
            TYPES.register("pipe_fabricating", () -> new RecipeType<PipeFabricatorRecipe>() {
                @Override
                public String toString() {
                    return "pipe_fabricating";
                }
            });

    public static final DeferredHolder<RecipeSerializer<?>, FabricatorRecipeSerializer<PipeFabricatorRecipe>> PIPE_FABRICATING_SERIALIZER =
            SERIALIZERS.register("pipe_fabricating", () -> new FabricatorRecipeSerializer<>(PipeFabricatorRecipe::new));

    public static final DeferredHolder<RecipeType<?>, RecipeType<ModuleFabricatorRecipe>> MODULE_FABRICATING_TYPE =
            TYPES.register("module_fabricating", () -> new RecipeType<ModuleFabricatorRecipe>() {
                @Override
                public String toString() {
                    return "module_fabricating";
                }
            });

    public static final DeferredHolder<RecipeSerializer<?>, FabricatorRecipeSerializer<ModuleFabricatorRecipe>> MODULE_FABRICATING_SERIALIZER =
            SERIALIZERS.register("module_fabricating", () -> new FabricatorRecipeSerializer<>(ModuleFabricatorRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<PairedSignalKeyRecipe>> PAIRED_SIGNAL_KEY_SERIALIZER =
            SERIALIZERS.register("paired_signal_key", () -> new SimpleCraftingRecipeSerializer<>(PairedSignalKeyRecipe::new));
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<LargeMobileChestRecipe>> LARGE_MOBILE_CHEST_SERIALIZER =
            SERIALIZERS.register("large_mobile_chest", () -> new SimpleCraftingRecipeSerializer<>(LargeMobileChestRecipe::new));

    private ModRecipes() {
    }
}
