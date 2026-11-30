package net.okkara.logicraft.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.List;

/**
 * One serializer definition shared by {@link PipeFabricatorRecipe} and {@link
 * ModuleFabricatorRecipe} — the two recipe JSON schemas are identical, so only the leaf recipe
 * class (and therefore which Fabricator's build-list a recipe shows up in, via its {@code
 * RecipeType}) actually differs between the two registered serializer instances.
 */
public final class FabricatorRecipeSerializer<T extends AbstractFabricatorRecipe> implements RecipeSerializer<T> {

    @FunctionalInterface
    public interface Factory<T extends AbstractFabricatorRecipe> {
        T create(List<FabricatorIngredient> ingredients, ItemStack result, int rfCost);
    }

    private final MapCodec<T> codec;
    private final StreamCodec<RegistryFriendlyByteBuf, T> streamCodec;

    public FabricatorRecipeSerializer(Factory<T> factory) {
        this.codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                FabricatorIngredient.CODEC.listOf().fieldOf("ingredients").forGetter(AbstractFabricatorRecipe::fabricatorIngredients),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(AbstractFabricatorRecipe::rawResult),
                Codec.INT.optionalFieldOf("rf_cost", 20).forGetter(AbstractFabricatorRecipe::rfCost)
        ).apply(instance, factory::create));
        this.streamCodec = StreamCodec.composite(
                FabricatorIngredient.STREAM_CODEC.apply(ByteBufCodecs.list()), AbstractFabricatorRecipe::fabricatorIngredients,
                ItemStack.STREAM_CODEC, AbstractFabricatorRecipe::rawResult,
                ByteBufCodecs.VAR_INT, AbstractFabricatorRecipe::rfCost,
                factory::create
        );
    }

    @Override
    public MapCodec<T> codec() {
        return codec;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
        return streamCodec;
    }
}
