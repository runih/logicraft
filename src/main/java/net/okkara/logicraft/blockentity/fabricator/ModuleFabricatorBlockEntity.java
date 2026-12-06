package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.registry.ModRecipes;
import net.okkara.logicraft.menu.ModuleFabricatorMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.List;

/** Builds the 6 pipe module items. Itself only buildable in a {@link PipeFabricatorBlockEntity}. */
public class ModuleFabricatorBlockEntity extends AbstractFabricatorBlockEntity {

    public ModuleFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MODULE_FABRICATOR.get(), pos, state);
    }

    @Override
    protected List<? extends RecipeHolder<? extends AbstractFabricatorRecipe>> allRecipes() {
        return level == null ? List.of() : level.getRecipeManager().getAllRecipesFor(ModRecipes.MODULE_FABRICATING_TYPE.get());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.module_fabricator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ModuleFabricatorMenu(containerId, playerInventory, this);
    }
}
