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
import net.okkara.logicraft.menu.PipeFabricatorMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Builds every basic pipe, every Modular Pipe tier, and the Module Fabricator block itself — see
 * {@link ModuleFabricatorBlockEntity} for what that one builds in turn. Vanilla-craftable (it's
 * the entry point into this chain); everything it builds is Fabricator-exclusive.
 */
public class PipeFabricatorBlockEntity extends AbstractFabricatorBlockEntity {

    public PipeFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PIPE_FABRICATOR.get(), pos, state);
    }

    @Override
    protected int craftDurationFor(AbstractFabricatorRecipe recipe) {
        return FabricatorAnimation.durationFor(recipe.rfCost());
    }

    @Override
    protected List<? extends RecipeHolder<? extends AbstractFabricatorRecipe>> allRecipes() {
        return level == null ? List.of() : level.getRecipeManager().getAllRecipesFor(ModRecipes.PIPE_FABRICATING_TYPE.get());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.pipe_fabricator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PipeFabricatorMenu(containerId, playerInventory, this);
    }
}
