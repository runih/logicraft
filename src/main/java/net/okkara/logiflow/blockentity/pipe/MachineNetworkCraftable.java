package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logiflow.blockentity.NetworkCraftable;

import javax.annotation.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Adapts a modded smelting machine (a Mekanism Smelting Factory, ...) the same way {@link
 * FurnaceNetworkCraftable} adapts a vanilla furnace: the Crafting pipe/module's {@code ingredient}
 * is what gets fed in, the result is whatever vanilla smelting/blasting/smoking turns it into
 * (such machines run the same recipes), and finished items are taken back out of whichever slots
 * hold them. Everything goes through the machine's own item handler capability — looked up
 * without a side first, which sided inventories such as Mekanism's treat as unrestricted, so it
 * works whichever way the machine's side configuration points — and the machine's power, fuel
 * and upgrades stay the player's business.
 */
public final class MachineNetworkCraftable implements NetworkCraftable {

    private final Level level;
    private final IItemHandler machine;
    private final ItemStack ingredient;
    private final FurnaceNetworkCraftable.Orders orders;
    private final IItemHandler handler = new MachineHandler(false);

    private MachineNetworkCraftable(Level level, IItemHandler machine, ItemStack ingredient, FurnaceNetworkCraftable.Orders orders) {
        this.level = level;
        this.machine = machine;
        this.ingredient = ingredient;
        this.orders = orders;
    }

    /**
     * Whether {@code target} is the kind of block this adapter should drive: anything exposing an
     * item handler that isn't a plain storage container, which would otherwise be mistaken for a
     * machine that magically turns the ingredient into its product.
     */
    public static boolean isMachine(@Nullable BlockEntity target) {
        return target != null && !(target instanceof Container) && !(target instanceof NetworkCraftable);
    }

    @Nullable
    public static MachineNetworkCraftable of(@Nullable BlockEntity target, @Nullable net.minecraft.core.Direction faceTowardsPipe,
                                             ItemStack ingredient, FurnaceNetworkCraftable.Orders orders) {
        if (!isMachine(target) || target.getLevel() == null) {
            return null;
        }
        Level level = target.getLevel();
        BlockPos pos = target.getBlockPos();
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (handler == null && faceTowardsPipe != null) {
            handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, faceTowardsPipe);
        }
        return handler == null ? null : new MachineNetworkCraftable(level, handler, ingredient, orders);
    }

    @Override
    public ItemStack displayedResult() {
        if (ingredient.isEmpty()) {
            return ItemStack.EMPTY;
        }
        SingleRecipeInput input = new SingleRecipeInput(ingredient);
        for (RecipeType<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> type
                : List.of(RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING)) {
            var match = level.getRecipeManager().getRecipeFor(type, input, level);
            if (match.isPresent()) {
                return match.get().value().assemble(input, level.registryAccess());
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public List<ItemStack> displayedIngredients() {
        return ingredient.isEmpty() ? List.of() : List.of(ingredient.copyWithCount(1));
    }

    private int loaded() {
        int total = 0;
        for (int slot = 0; slot < machine.getSlots(); slot++) {
            ItemStack stack = machine.getStackInSlot(slot);
            if (ItemStack.isSameItemSameComponents(stack, ingredient)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        if (ingredient.isEmpty() || displayedResult().isEmpty()) {
            return Map.of();
        }
        int loaded = loaded();
        int room = ingredient.getMaxStackSize() - ItemHandlerHelper.insertItemStacked(machine, ingredient.copyWithCount(ingredient.getMaxStackSize()), true).getCount();
        int need = Math.min(orders.remaining(level.getGameTime()) - loaded, room);
        return need > 0 ? Map.of(ingredient.getItem(), need) : Map.of();
    }

    @Override
    public Map<Item, Integer> recipeIngredients() {
        return displayedResult().isEmpty() ? Map.of() : Map.of(ingredient.getItem(), 1);
    }

    @Override
    public Map<Item, Integer> stagedIngredients() {
        int loaded = loaded();
        return loaded > 0 ? Map.of(ingredient.getItem(), loaded) : Map.of();
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return handler;
    }

    @Override
    public void autoCraftTick() {
    }

    @Override
    public void setPlannedOutput(BlockPos source, int units, long expiresAtGameTime) {
        orders.set(source, units, expiresAtGameTime);
    }

    @Override
    public int plannedOutput(long gameTime) {
        return orders.remaining(gameTime);
    }

    @Nullable
    @Override
    public IItemHandler outputInventory() {
        return new MachineHandler(true);
    }

    /**
     * The machine's slots with a smelter's rules laid over them: only the configured ingredient
     * goes in, and only the finished product comes out (never the ingredient waiting to be
     * cooked, or fuel and upgrades). {@code resultsOnly} additionally hides every other slot's
     * contents, for counting finished stock.
     */
    private final class MachineHandler implements IItemHandler {

        private final boolean resultsOnly;

        private MachineHandler(boolean resultsOnly) {
            this.resultsOnly = resultsOnly;
        }

        private boolean isResult(ItemStack stack) {
            return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, displayedResult());
        }

        @Override
        public int getSlots() {
            return machine.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStack stack = machine.getStackInSlot(slot);
            return resultsOnly && !isResult(stack) ? ItemStack.EMPTY : stack;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return resultsOnly || !isItemValid(slot, stack) ? stack : machine.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!isResult(machine.getStackInSlot(slot))) {
                return ItemStack.EMPTY;
            }
            ItemStack extracted = machine.extractItem(slot, amount, simulate);
            if (!simulate) {
                orders.noteProduced(extracted.getCount());
            }
            return extracted;
        }

        @Override
        public int getSlotLimit(int slot) {
            return machine.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return !resultsOnly && !ingredient.isEmpty() && ItemStack.isSameItemSameComponents(ingredient, stack) && machine.isItemValid(slot, stack);
        }
    }
}
