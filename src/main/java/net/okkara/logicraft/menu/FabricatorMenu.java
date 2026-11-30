package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Implemented by {@link PipeFabricatorMenu} and {@link ModuleFabricatorMenu} so {@code
 * SelectFabricatorRecipePacket} can validate and act on either one without knowing which concrete
 * type the sender's open menu actually is — same reasoning as {@link WithdrawCapableMenu}.
 */
public interface FabricatorMenu {

    BlockPos fabricatorPos();

    /** Player clicked an entry in this Fabricator's build-list; {@code null} clears the selection. */
    void selectRecipe(@Nullable ResourceLocation recipeId);
}
