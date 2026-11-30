package net.okkara.logicraft.integration.jei;

import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.menu.AutocrafterMenu;
import net.okkara.logicraft.network.ApplyJeiRecipePacket;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Unlike the Improved Crafting Grid's JEI hookup (which uses JEI's default handler to move real
 * items out of the player's inventory), this one never touches an inventory at all: it just sends
 * the recipe's id to the server, which rebuilds the Autocrafter's {@code slotTemplate} ghost
 * pattern straight from the recipe's own ingredients — see {@code AutocrafterBlockEntity#applyJeiPattern}.
 * That's deliberate: a locked, standalone auto-crafter is meant to be set up before you necessarily
 * have the ingredients on hand, same as JEI lets you preview a recipe you can't afford yet.
 */
public class AutocrafterRecipeTransferHandler implements IRecipeTransferHandler<AutocrafterMenu, RecipeHolder<CraftingRecipe>> {

    private final IRecipeTransferHandlerHelper transferHelper;

    public AutocrafterRecipeTransferHandler(IRecipeTransferHandlerHelper transferHelper) {
        this.transferHelper = transferHelper;
    }

    @Override
    public Class<? extends AutocrafterMenu> getContainerClass() {
        return AutocrafterMenu.class;
    }

    @Override
    public Optional<MenuType<AutocrafterMenu>> getMenuType() {
        return Optional.of(ModMenus.AUTOCRAFTER.get());
    }

    @Override
    public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
        return RecipeTypes.CRAFTING;
    }

    @Nullable
    @Override
    public IRecipeTransferError transferRecipe(AutocrafterMenu menu, RecipeHolder<CraftingRecipe> recipe, IRecipeSlotsView recipeSlotsView,
                                                Player player, boolean maxTransfer, boolean doTransfer) {
        if (menu.autocrafter().isLocked()) {
            return transferHelper.createUserErrorWithTooltip(Component.translatable("gui.logicraft.autocrafter.locked_error"));
        }
        if (doTransfer) {
            PacketDistributor.sendToServer(new ApplyJeiRecipePacket(menu.autocrafter().getBlockPos(), recipe.id()));
        }
        return null;
    }
}
