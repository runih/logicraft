package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.okkara.logicraft.blockentity.fabricator.AbstractFabricatorBlockEntity;
import net.okkara.logicraft.blockentity.fabricator.FabricatorCraftStatus;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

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
    public static final int CRAFT_BUTTON_ID = 0;

    private static final int INV_LEFT = 8;
    private static final int INV_TOP = 176;

    protected final AbstractFabricatorBlockEntity fabricator;
    private final List<RecipeHolder<R>> availableRecipes;
    private int cachedBufferedEnergy;
    private int cachedOrderedUnits;

    protected AbstractFabricatorMenu(MenuType<?> type, int containerId, Inventory playerInventory, AbstractFabricatorBlockEntity fabricator,
                                      List<RecipeHolder<R>> availableRecipes, int[] gridX, int[] gridY, int resultX, int resultY) {
        super(type, containerId);
        this.fabricator = fabricator;
        this.availableRecipes = availableRecipes;

        PersistentCraftingContainer gridContainer = new PersistentCraftingContainer(fabricator::syncToClients, GRID_SLOT_COUNT, 1, fabricator.grid());
        PersistentCraftingContainer outputContainer = new PersistentCraftingContainer(fabricator::syncToClients, 1, 1, fabricator.output());

        for (int i = 0; i < GRID_SLOT_COUNT; i++) {
            addSlot(new Slot(gridContainer, i, gridX[i], gridY[i]));
        }
        addSlot(new FabricatorOutputSlot(outputContainer, 0, resultX, resultY));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INV_LEFT + col * 18, INV_TOP + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INV_LEFT + col * 18, INV_TOP + 58));
        }

        addDataSlots(new ContainerData() {
            @Override
            public int get(int index) {
                if (fabricator.getLevel() instanceof ServerLevel serverLevel) {
                    cachedBufferedEnergy = fabricator.bufferedEnergy();
                    cachedOrderedUnits = fabricator.plannedOutput(serverLevel.getGameTime());
                }
                return index == 0 ? cachedBufferedEnergy : cachedOrderedUnits;
            }

            @Override
            public void set(int index, int value) {
                if (index == 0) {
                    cachedBufferedEnergy = value;
                } else {
                    cachedOrderedUnits = value;
                }
            }

            @Override
            public int getCount() {
                return 2;
            }
        });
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
        if (fabricator.isCrafting()) {
            return;
        }
        fabricator.setSelectedRecipeId(recipeId);
    }

    /** Why the Create button can or can't be pressed — computed from the same synced state the screen shows. */
    public FabricatorCraftStatus craftStatus() {
        return fabricator.craftStatus(selectedRecipe(), cachedBufferedEnergy);
    }

    /** What the selected recipe still lacks in the grid, as item to count; empty when nothing is selected. Computed from the synced grid. */
    public Map<Item, Integer> missingIngredients() {
        R recipe = selectedRecipe();
        return recipe == null ? Map.of() : fabricator.missingIngredients(recipe);
    }

    /** 0.0 to 1.0 while the machine is assembling, -1 when idle. */
    public float craftProgress(float partialTick) {
        return fabricator.craftProgress(partialTick);
    }

    /** The screen's Create button sends this id through vanilla's menu-button packet. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == CRAFT_BUTTON_ID) {
            fabricator.startCraft();
            return true;
        }
        return false;
    }

    /** The RF the machine holds, for the screen's "ready to work" gauge — synced from the server like any other {@link ContainerData}. */
    public int bufferedEnergy() {
        return cachedBufferedEnergy;
    }

    /** How many more of the selected item the network's open build orders still want from this machine — 0 when nobody has asked. */
    public int orderedUnits() {
        return cachedOrderedUnits;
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
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, true)) {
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
