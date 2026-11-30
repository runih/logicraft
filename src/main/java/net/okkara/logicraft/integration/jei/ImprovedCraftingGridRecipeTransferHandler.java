package net.okkara.logicraft.integration.jei;

import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;
import net.okkara.logicraft.network.ApplyJeiRecipePacket;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.Optional;

/** The Improved Crafting Grid's grid is a phantom pattern, so JEI's transfer sets it straight from the recipe without moving any items. */
public class ImprovedCraftingGridRecipeTransferHandler implements IRecipeTransferHandler<ImprovedCraftingGridMenu, RecipeHolder<CraftingRecipe>> {

    @Override
    public Class<? extends ImprovedCraftingGridMenu> getContainerClass() {
        return ImprovedCraftingGridMenu.class;
    }

    @Override
    public Optional<MenuType<ImprovedCraftingGridMenu>> getMenuType() {
        return Optional.of(ModMenus.IMPROVED_CRAFTING_GRID.get());
    }

    @Override
    public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
        return RecipeTypes.CRAFTING;
    }

    @Nullable
    @Override
    public IRecipeTransferError transferRecipe(ImprovedCraftingGridMenu menu, RecipeHolder<CraftingRecipe> recipe, IRecipeSlotsView recipeSlotsView,
                                                Player player, boolean maxTransfer, boolean doTransfer) {
        if (doTransfer) {
            PacketDistributor.sendToServer(new ApplyJeiRecipePacket(menu.terminal().getBlockPos(), recipe.id()));
        }
        return null;
    }
}
