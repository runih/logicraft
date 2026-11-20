package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logiflow.blockentity.NetworkCraftable;

import java.util.List;
import java.util.Map;

/**
 * Adapts a vanilla Furnace/Smoker/Blast Furnace into a {@link NetworkCraftable} so a Crafting
 * Pipe/module can drive it exactly like an Improved Crafting Grid or Autocrafter — none of those
 * three vanilla block entities implement the interface themselves, and none of them have a
 * persistent "pattern" the way our own blocks do, so {@code ingredient} (the Crafting Pipe/
 * module's own configured filter — what to feed the input slot) stands in for one: the recipe and
 * result are looked up fresh from it every time rather than tracked separately, since a vanilla
 * cooking recipe never needs more than one ingredient to identify.
 *
 * <p>Fuel is deliberately left alone — the furnace manages and consumes its own fuel slot exactly
 * as it always has, on its own vanilla ticker, so a player (or some other mechanism) is still
 * responsible for keeping it lit. This adapter only ever touches the input slot (to feed it) and
 * the result slot (to expose whatever's cooked as real, extractable network supply); {@link
 * #autoCraftTick()} is a no-op since the actual cooking is entirely the furnace's own business.
 */
public final class FurnaceNetworkCraftable implements NetworkCraftable {

    private static final int SLOT_INPUT = 0;
    private static final int SLOT_RESULT = 2;

    private final AbstractFurnaceBlockEntity furnace;
    private final ItemStack ingredient;
    private final IItemHandler handler;

    public FurnaceNetworkCraftable(AbstractFurnaceBlockEntity furnace, ItemStack ingredient) {
        this.furnace = furnace;
        this.ingredient = ingredient;
        this.handler = new FurnaceHandler();
    }

    private RecipeType<? extends AbstractCookingRecipe> recipeType() {
        if (furnace instanceof SmokerBlockEntity) {
            return RecipeType.SMOKING;
        }
        if (furnace instanceof BlastFurnaceBlockEntity) {
            return RecipeType.BLASTING;
        }
        return RecipeType.SMELTING;
    }

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        if (ingredient.isEmpty() || !furnace.getItem(SLOT_INPUT).isEmpty()) {
            return Map.of();
        }
        return Map.of(ingredient.getItem(), 1);
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return handler;
    }

    @Override
    public void autoCraftTick() {
        // The furnace cooks itself, on its own ticker, as long as it's fed and fueled — nothing to
        // drive here.
    }

    @Override
    public ItemStack displayedResult() {
        Level level = furnace.getLevel();
        if (ingredient.isEmpty() || level == null) {
            return ItemStack.EMPTY;
        }
        // `var` here, not an explicit `Optional<RecipeHolder<? extends AbstractCookingRecipe>>` —
        // target-typing the wildcard capture of #recipeType() against an explicit return type
        // defeats javac's inference even though the lookup itself is fine; letting `var` infer the
        // captured type directly from the call sidesteps it.
        var match = level.getRecipeManager().getRecipeFor(recipeType(), new SingleRecipeInput(ingredient), level);
        return match.map(holder -> holder.value().assemble(new SingleRecipeInput(ingredient), level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    @Override
    public List<ItemStack> displayedIngredients() {
        return ingredient.isEmpty() ? List.of() : List.of(ingredient.copyWithCount(1));
    }

    /**
     * Two logical slots regardless of which physical face the pipe is actually attached to: input
     * (insert-only, restricted to {@link #ingredient}) and result (extract-only). Bypasses the
     * furnace's own vanilla side restrictions ({@code getSlotsForFace} — input from the top, fuel
     * from the side, result from the bottom) entirely, by talking to the furnace's {@code
     * WorldlyContainer} methods directly rather than through its face-restricted capability — the
     * same reason {@code AutocrafterNetworkHandler} doesn't bother with per-face logic either: this
     * pipe's whole job is combining input and output into one place regardless of orientation.
     */
    private final class FurnaceHandler implements IItemHandler {

        private static final int HANDLER_SLOT_INPUT = 0;
        private static final int HANDLER_SLOT_RESULT = 1;

        @Override
        public int getSlots() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == HANDLER_SLOT_RESULT ? furnace.getItem(SLOT_RESULT) : furnace.getItem(SLOT_INPUT);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot != HANDLER_SLOT_INPUT || stack.isEmpty() || !isItemValid(slot, stack)) {
                return stack;
            }
            ItemStack existing = furnace.getItem(SLOT_INPUT);
            int limit = Math.min(stack.getMaxStackSize(), furnace.getMaxStackSize());
            if (existing.isEmpty()) {
                int toInsert = Math.min(stack.getCount(), limit);
                if (!simulate) {
                    furnace.setItem(SLOT_INPUT, stack.copyWithCount(toInsert));
                }
                return toInsert >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - toInsert);
            }
            if (!ItemStack.isSameItemSameComponents(existing, stack)) {
                return stack;
            }
            int room = limit - existing.getCount();
            if (room <= 0) {
                return stack;
            }
            int toInsert = Math.min(stack.getCount(), room);
            if (!simulate) {
                existing.grow(toInsert);
                furnace.setChanged();
            }
            return toInsert >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - toInsert);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != HANDLER_SLOT_RESULT || amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack existing = furnace.getItem(SLOT_RESULT);
            if (existing.isEmpty()) {
                return ItemStack.EMPTY;
            }
            int toExtract = Math.min(amount, existing.getCount());
            ItemStack extracted = existing.copyWithCount(toExtract);
            if (!simulate) {
                existing.shrink(toExtract);
                if (existing.isEmpty()) {
                    furnace.setItem(SLOT_RESULT, ItemStack.EMPTY);
                } else {
                    furnace.setChanged();
                }
            }
            return extracted;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == HANDLER_SLOT_RESULT ? 64 : furnace.getMaxStackSize();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == HANDLER_SLOT_INPUT && !ingredient.isEmpty() && ItemStack.isSameItemSameComponents(ingredient, stack);
        }
    }
}
