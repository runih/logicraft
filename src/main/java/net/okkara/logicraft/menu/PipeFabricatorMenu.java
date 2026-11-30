package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.blockentity.fabricator.PipeFabricatorBlockEntity;
import net.okkara.logicraft.recipe.PipeFabricatorRecipe;
import net.okkara.logicraft.registry.ModMenus;
import net.okkara.logicraft.registry.ModRecipes;

/** 3 slots laid out horizontally — see {@code PipeFabricatorScreen}. */
public class PipeFabricatorMenu extends AbstractFabricatorMenu<PipeFabricatorRecipe> {

    private static final int[] GRID_X = {100, 118, 136};
    private static final int[] GRID_Y = {20, 20, 20};
    private static final int RESULT_X = 174;
    private static final int RESULT_Y = 20;

    public PipeFabricatorMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolveFabricator(playerInventory, extraData.readBlockPos()));
    }

    public PipeFabricatorMenu(int containerId, Inventory playerInventory, PipeFabricatorBlockEntity fabricator) {
        super(ModMenus.PIPE_FABRICATOR.get(), containerId, playerInventory, fabricator,
                playerInventory.player.level().getRecipeManager().getAllRecipesFor(ModRecipes.PIPE_FABRICATING_TYPE.get()),
                GRID_X, GRID_Y, RESULT_X, RESULT_Y);
    }

    private static PipeFabricatorBlockEntity resolveFabricator(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof PipeFabricatorBlockEntity fabricator) {
            return fabricator;
        }
        throw new IllegalStateException("No PipeFabricatorBlockEntity at " + pos);
    }
}
