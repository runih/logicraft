package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.okkara.logiflow.blockentity.fabricator.AbstractFabricatorBlockEntity;
import net.okkara.logiflow.recipe.AbstractFabricatorRecipe;
import net.okkara.logiflow.recipe.FabricatorRecipeInput;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Shared menu shape for both Fabricators: a fixed 3-slot grid (positions supplied by the
 * subclass, since the Pipe Fabricator lays them out horizontally and the Module Fabricator
 * vertically — see the class javadocs on each), a single output slot, and the player's own
 * inventory. {@code R} is whichever recipe type this Fabricator builds from, so the build-list
 * ({@link #availableRecipes()}) and matching logic never cross between the two Fabricators.
 */
public abstract class AbstractFabricatorMenu<R extends AbstractFabricatorRecipe> extends AbstractContainerMenu implements FabricatorMenu {

    public static final int GRID_SLOT_COUNT = AbstractFabricatorBlockEntity.GRID_SIZE;
    public static final int RESULT_SLOT_INDEX = GRID_SLOT_COUNT;
    public static final int PLAYER_INVENTORY_SLOT_START = RESULT_SLOT_INDEX + 1;
    public static final int PLAYER_INVENTORY_SLOT_COUNT = 36;

    private static final int INV_LEFT = 8;
    private static final int INV_TOP = 130;

    protected final AbstractFabricatorBlockEntity fabricator;
    private final Player player;
    private final PersistentCraftingContainer gridContainer;
    private final ResultContainer resultContainer = new ResultContainer();
    private final List<RecipeHolder<R>> availableRecipes;

    protected AbstractFabricatorMenu(MenuType<?> type, int containerId, Inventory playerInventory, AbstractFabricatorBlockEntity fabricator,
                                      List<RecipeHolder<R>> availableRecipes, int[] gridX, int[] gridY, int resultX, int resultY) {
        super(type, containerId);
        this.fabricator = fabricator;
        this.player = playerInventory.player;
        this.availableRecipes = availableRecipes;
        this.gridContainer = new PersistentCraftingContainer(this::onGridChanged, GRID_SLOT_COUNT, 1, fabricator.grid());

        for (int i = 0; i < GRID_SLOT_COUNT; i++) {
            addSlot(new Slot(gridContainer, i, gridX[i], gridY[i]));
        }
        addSlot(new FabricatorResultSlot(resultContainer, 0, resultX, resultY, fabricator, gridContainer, this::selectedRecipe));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INV_LEFT + col * 18, INV_TOP + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INV_LEFT + col * 18, INV_TOP + 58));
        }

        onGridChanged();
    }

    public List<RecipeHolder<R>> availableRecipes() {
        return availableRecipes;
    }

    /** The recipe the player picked from the build-list, or {@code null} if none/no longer available. */
    @Nullable
    public R selectedRecipe() {
        ResourceLocation id = fabricator.selectedRecipeId();
        if (id == null) {
            return null;
        }
        for (RecipeHolder<R> holder : availableRecipes) {
            if (holder.id().equals(id)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    public BlockPos fabricatorPos() {
        return fabricator.getBlockPos();
    }

    @Override
    public void selectRecipe(@Nullable ResourceLocation recipeId) {
        fabricator.setSelectedRecipeId(recipeId);
        onGridChanged();
    }

    /** Recomputes the output slot from the current grid contents and selected recipe; called on every grid edit and every selection change. */
    private void onGridChanged() {
        R recipe = selectedRecipe();
        FabricatorRecipeInput input = new FabricatorRecipeInput(gridContainer.getItems());
        if (recipe != null && recipe.matches(input, player.level())) {
            resultContainer.setItem(0, recipe.assemble(input, player.level().registryAccess()));
        } else {
            resultContainer.setItem(0, ItemStack.EMPTY);
        }
        fabricator.syncToClients();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        int invStart = PLAYER_INVENTORY_SLOT_START;
        int invEnd = invStart + PLAYER_INVENTORY_SLOT_COUNT;

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            copy = stackInSlot.copy();
            if (index == RESULT_SLOT_INDEX) {
                if (!slot.mayPickup(player) || !moveItemStackTo(stackInSlot, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, copy);
            } else if (index < GRID_SLOT_COUNT) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, 0, GRID_SLOT_COUNT, false)) {
                return ItemStack.EMPTY;
            }

            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stackInSlot.getCount() == copy.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stackInSlot);
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(fabricator.getLevel(), fabricator.getBlockPos()),
                player, fabricator.getBlockState().getBlock());
    }
}
