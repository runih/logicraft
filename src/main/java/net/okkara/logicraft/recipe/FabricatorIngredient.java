package net.okkara.logicraft.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * One slot requirement for a {@link AbstractFabricatorRecipe}: an {@link Ingredient} plus how many
 * of it that single slot must hold. Unlike a vanilla shapeless recipe — which needs one grid slot
 * per ingredient <em>instance</em>, so "2 iron ingots" costs two slots — this lets one slot satisfy
 * a multi-item requirement by holding a bigger stack, which is what lets every pipe/module recipe
 * (several of which need 2 of an ingredient) fit the Fabricators' fixed 3-slot grids.
 */
public record FabricatorIngredient(Ingredient ingredient, int count) {

    public static final Codec<FabricatorIngredient> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(FabricatorIngredient::ingredient),
            Codec.INT.optionalFieldOf("count", 1).forGetter(FabricatorIngredient::count)
    ).apply(instance, FabricatorIngredient::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, FabricatorIngredient> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, FabricatorIngredient::ingredient,
            ByteBufCodecs.VAR_INT, FabricatorIngredient::count,
            FabricatorIngredient::new
    );

    /**
     * Whether a single slot's stack satisfies this requirement by itself. A container still holding
     * items (a Mobile Crafting Grid with ingredients in its buffers, say) never matches, so a recipe
     * can't swallow stored items.
     */
    public boolean matches(ItemStack stack) {
        return count <= stack.getCount() && ingredient.test(stack)
                && stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).equals(ItemContainerContents.EMPTY);
    }
}
