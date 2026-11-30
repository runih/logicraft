package net.okkara.logicraft.integration.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.resources.ResourceLocation;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.registry.ModMenus;

/**
 * Lets JEI's recipe-transfer button fill the Improved Crafting Grid's 3x3 grid from the player's
 * own inventory, the same convenience JEI already wires up for a vanilla Crafting Table — and,
 * separately, lets that same button set the Autocrafter's ghost pattern straight from a recipe's
 * ingredients, with no inventory involved at all (see {@code AutocrafterRecipeTransferHandler}).
 * No other LogiCraft screen (pipes, the Power Controller) has a crafting grid for JEI to fill.
 */
@JeiPlugin
public class JeiLogiCraftPlugin implements IModPlugin {

    private static final ResourceLocation PLUGIN_UID = ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new ImprovedCraftingGridRecipeTransferHandler(), RecipeTypes.CRAFTING);
        registration.addRecipeTransferHandler(new AutocrafterRecipeTransferHandler(registration.getTransferHelper()), RecipeTypes.CRAFTING);
    }
}
