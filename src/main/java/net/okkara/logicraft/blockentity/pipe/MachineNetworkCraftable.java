package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.okkara.logicraft.blockentity.NetworkCraftable;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Adapts a modded smelting machine (a Mekanism Smelting Factory, ...) the same way {@link
 * FurnaceNetworkCraftable} adapts a vanilla furnace: the Crafting pipe/module's {@code ingredient}
 * is what gets fed in, the result is whatever vanilla smelting/blasting/smoking turns it into
 * (such machines run the same recipes), and finished items are taken back out of whichever slots
 * hold them. Everything goes through the machine's own item handler capability, and the machine's
 * power, fuel and upgrades stay the player's business.
 *
 * <p>Sided machines (Mekanism's) expose different slots per face and refuse the sideless lookup
 * outright, so the face to feed through and the face to collect from are each picked among all six
 * by what actually works right now — the one the pipe sits on first.
 */
public final class MachineNetworkCraftable implements NetworkCraftable {

    private static final Direction[] SIDES = Direction.values();

    private final Level level;
    private final BlockPos machinePos;
    @Nullable
    private final Direction preferredSide;
    private final ItemStack ingredient;
    private final FurnaceNetworkCraftable.Orders orders;
    private final IItemHandler handler = new MachineHandler();

    private MachineNetworkCraftable(Level level, BlockPos machinePos, @Nullable Direction preferredSide, ItemStack ingredient,
                                    FurnaceNetworkCraftable.Orders orders) {
        this.level = level;
        this.machinePos = machinePos;
        this.preferredSide = preferredSide;
        this.ingredient = ingredient;
        this.orders = orders;
    }

    /**
     * Whether {@code target} is the kind of block this adapter should drive: anything that isn't a
     * plain storage container, which would otherwise be mistaken for a machine that magically
     * turns the ingredient into its product.
     */
    public static boolean isMachine(@Nullable BlockEntity target) {
        return target != null && !(target instanceof Container) && !(target instanceof NetworkCraftable);
    }

    @Nullable
    public static MachineNetworkCraftable of(@Nullable BlockEntity target, @Nullable Direction faceTowardsPipe,
                                             ItemStack ingredient, FurnaceNetworkCraftable.Orders orders) {
        if (!isMachine(target) || target.getLevel() == null) {
            return null;
        }
        return new MachineNetworkCraftable(target.getLevel(), target.getBlockPos(), faceTowardsPipe, ingredient, orders);
    }

    private List<IItemHandler> candidates() {
        List<IItemHandler> found = new ArrayList<>(SIDES.length);
        if (preferredSide != null) {
            addHandler(found, preferredSide);
        }
        for (Direction side : SIDES) {
            if (side != preferredSide) {
                addHandler(found, side);
            }
        }
        return found;
    }

    private void addHandler(List<IItemHandler> into, Direction side) {
        IItemHandler candidate = level.getCapability(Capabilities.ItemHandler.BLOCK, machinePos, side);
        if (candidate != null) {
            into.add(candidate);
        }
    }

    /** The first face's handler that takes the ingredient right now, else the pipe's own face. */
    @Nullable
    private IItemHandler inputHandler() {
        List<IItemHandler> candidates = candidates();
        for (IItemHandler candidate : candidates) {
            if (ItemHandlerHelper.insertItemStacked(candidate, ingredient.copyWithCount(1), true).isEmpty()) {
                return candidate;
            }
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    /** The first face's handler that lets the finished product out right now, else the pipe's own face. */
    @Nullable
    private IItemHandler outputHandler() {
        ItemStack result = displayedResult();
        List<IItemHandler> candidates = candidates();
        if (!result.isEmpty()) {
            for (IItemHandler candidate : candidates) {
                for (int slot = 0; slot < candidate.getSlots(); slot++) {
                    if (ItemStack.isSameItemSameComponents(candidate.getStackInSlot(slot), result)
                            && !candidate.extractItem(slot, 1, true).isEmpty()) {
                        return candidate;
                    }
                }
            }
        }
        return candidates.isEmpty() ? null : candidates.get(0);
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
        IItemHandler input = inputHandler();
        int total = 0;
        for (int slot = 0; input != null && slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (ItemStack.isSameItemSameComponents(stack, ingredient)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        IItemHandler input = inputHandler();
        if (input == null || ingredient.isEmpty() || displayedResult().isEmpty()) {
            return Map.of();
        }
        int loaded = loaded();
        int room = ingredient.getMaxStackSize() - ItemHandlerHelper.insertItemStacked(input, ingredient.copyWithCount(ingredient.getMaxStackSize()), true).getCount();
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
    public void clearPlannedOutputs() {
        orders.clear();
    }

    @Override
    public int plannedOutput(long gameTime) {
        return orders.remaining(gameTime);
    }

    @Nullable
    @Override
    public IItemHandler outputInventory() {
        IItemHandler output = outputHandler();
        return output == null ? null : new ResultView(output);
    }

    private boolean isResult(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, displayedResult());
    }

    /** Finished product only: the machine's output slots, extract-only, other contents hidden. */
    private final class ResultView implements IItemHandler {

        private final IItemHandler output;

        private ResultView(IItemHandler output) {
            this.output = output;
        }

        @Override
        public int getSlots() {
            return output.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStack stack = output.getStackInSlot(slot);
            return isResult(stack) ? stack : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!isResult(output.getStackInSlot(slot))) {
                return ItemStack.EMPTY;
            }
            ItemStack extracted = output.extractItem(slot, amount, simulate);
            if (!simulate) {
                orders.noteProduced(extracted.getCount());
            }
            return extracted;
        }

        @Override
        public int getSlotLimit(int slot) {
            return output.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }

    /**
     * What the pipe sees: the feeding face's slots first (insert-only, only the configured
     * ingredient, contents hidden since they're not finished stock), then the collecting face's
     * slots (extract-only, only the finished product).
     */
    private final class MachineHandler implements IItemHandler {

        @Nullable
        private IItemHandler input() {
            return inputHandler();
        }

        @Override
        public int getSlots() {
            IItemHandler input = input();
            IItemHandler output = outputHandler();
            return (input == null ? 0 : input.getSlots()) + (output == null ? 0 : output.getSlots());
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            IItemHandler input = input();
            int inputSlots = input == null ? 0 : input.getSlots();
            if (slot < inputSlots) {
                return ItemStack.EMPTY;
            }
            IItemHandler output = outputHandler();
            return output == null ? ItemStack.EMPTY : new ResultView(output).getStackInSlot(slot - inputSlots);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            IItemHandler input = input();
            if (input == null || slot >= input.getSlots() || !isItemValid(slot, stack)) {
                return stack;
            }
            return input.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            IItemHandler input = input();
            IItemHandler output = outputHandler();
            int inputSlots = input == null ? 0 : input.getSlots();
            if (output == null || slot < inputSlots) {
                return ItemStack.EMPTY;
            }
            return new ResultView(output).extractItem(slot - inputSlots, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            IItemHandler input = input();
            int inputSlots = input == null ? 0 : input.getSlots();
            if (slot < inputSlots) {
                return input.getSlotLimit(slot);
            }
            IItemHandler output = outputHandler();
            return output == null ? 0 : output.getSlotLimit(slot - inputSlots);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            IItemHandler input = input();
            return input != null && slot < input.getSlots() && !ingredient.isEmpty()
                    && ItemStack.isSameItemSameComponents(ingredient, stack) && input.isItemValid(slot, stack);
        }
    }
}
