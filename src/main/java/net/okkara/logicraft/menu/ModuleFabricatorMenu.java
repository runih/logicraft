package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.blockentity.fabricator.ModuleFabricatorBlockEntity;
import net.okkara.logicraft.recipe.ModuleFabricatorRecipe;
import net.okkara.logicraft.registry.ModMenus;
import net.okkara.logicraft.registry.ModRecipes;

/** 3 slots laid out vertically — see {@code ModuleFabricatorScreen}. */
public class ModuleFabricatorMenu extends AbstractFabricatorMenu<ModuleFabricatorRecipe> {

    private static final int[] GRID_X = {120, 120, 120};
    private static final int[] GRID_Y = {20, 38, 56};
    private static final int RESULT_X = 120;
    private static final int RESULT_Y = 84;

    public ModuleFabricatorMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolveFabricator(playerInventory, extraData.readBlockPos()));
    }

    public ModuleFabricatorMenu(int containerId, Inventory playerInventory, ModuleFabricatorBlockEntity fabricator) {
        super(ModMenus.MODULE_FABRICATOR.get(), containerId, playerInventory, fabricator,
                playerInventory.player.level().getRecipeManager().getAllRecipesFor(ModRecipes.MODULE_FABRICATING_TYPE.get()),
                GRID_X, GRID_Y, RESULT_X, RESULT_Y);
    }

    private static ModuleFabricatorBlockEntity resolveFabricator(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof ModuleFabricatorBlockEntity fabricator) {
            return fabricator;
        }
        throw new IllegalStateException("No ModuleFabricatorBlockEntity at " + pos);
    }
}
