package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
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
import net.okkara.logicraft.blockentity.NetworkCraftable;

import javax.annotation.Nullable;

import java.util.HashMap;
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
 * <p>Fuel is never ordered by this adapter — the furnace manages and consumes its own fuel slot on
 * its own vanilla ticker. The handler does expose the fuel slot as an insert-only slot, though, so
 * that another module on the same pipe (a Supply module filtered to charcoal, say) can keep the
 * furnace lit: that module decides what to pull, this handler just doesn't reject it. The input
 * slot is fed from the configured ingredient and the result slot is exposed as real, extractable
 * network supply; {@link #autoCraftTick()} is a no-op since the cooking is the furnace's own business.
 */
public final class FurnaceNetworkCraftable implements NetworkCraftable {

    private static final int SLOT_INPUT = 0;
    private static final int SLOT_FUEL = 1;
    private static final int SLOT_RESULT = 2;

    /**
     * The build orders steering one pipe's furnace. The adapter itself is rebuilt on every call,
     * so the owning pipe/module keeps this and hands it in; like an Autocrafter's, orders expire
     * on their own and count down as the furnace's results are taken out.
     */
    public static final class Orders {

        private record Order(int units, long expiresAt, long producedAtOrder) {
        }

        private final Map<BlockPos, Order> orders = new HashMap<>();
        private long produced;
        /** Planning clears and re-sets orders every pass; the production already counted for a source has to outlive that. */
        private final Map<BlockPos, Long> baselines = new HashMap<>();
        private long episodeBase;
        private final Map<BlockPos, Integer> lastUnits = new HashMap<>();

        void set(BlockPos source, int units, long expiresAt) {
            if (units <= 0) {
                orders.remove(source);
                baselines.remove(source);
                lastUnits.remove(source);
                return;
            }
            if (orders.isEmpty()) {
                baselines.clear();
                lastUnits.clear();
                episodeBase = produced;
            }
            // A source re-sends its order every pass, and its figure only drops once finished product has reached stock; while it
            // stays the same the products made since still count off it. A changed figure is the plan reacting, so start over from it.
            Integer previous = lastUnits.put(source, units);
            long baseline;
            if (previous == null) {
                baseline = orders.isEmpty() ? produced : episodeBase;
            } else if (previous == units) {
                baseline = baselines.getOrDefault(source, produced);
            } else {
                baseline = produced;
            }
            baselines.put(source, baseline);
            orders.put(source, new Order(units, expiresAt, baseline));
        }

        void clear() {
            orders.clear();
        }

        /** Ingredients handed to the machine, and products taken out, since the orders last ran dry; lets a machine's in-progress ingredients be counted. */
        private final Map<Item, Integer> inserted = new HashMap<>();
        private long producedAtReset;

        void noteInserted(Item item, int count) {
            inserted.merge(item, count, (a, b) -> Math.max(0, a + b));
        }

        int inserted(Item item) {
            return inserted.getOrDefault(item, 0);
        }

        long producedTotal() {
            return produced;
        }

        long producedSinceReset() {
            return produced - producedAtReset;
        }

        private static final long LEDGER_IDLE_TICKS = 600;
        private long idleSince = -1;
        /** Longer than any operation of a plain machine, so one still running is never mistaken for a stall. */
        private static final int STALL_HEAL_TICKS = 400;

        /** Plans briefly drop to nothing between passes, so the ledger only resets after the orders have stayed empty for a good while. */
        void updateLedger(long gameTime, boolean idle) {
            if (!idle) {
                idleSince = -1;
            } else if (idleSince < 0) {
                idleSince = gameTime;
            } else if (gameTime - idleSince >= LEDGER_IDLE_TICKS) {
                inserted.clear();
                baselines.clear();
                producedAtReset = produced;
                idleSince = -1;
            }
        }

        private long stalledSince = -1;
        private long stalledAtProduced;
        private int stalledContents;

        /**
         * The ledger believes ingredients are inside running operations, but nothing about the machine has changed and
         * it has made nothing for a good while: whatever it took out of the ledger's sight (products leaving by another
         * route, a slot emptied by hand) is gone, so start counting again from what's really there.
         */
        void healIfStalled(long gameTime, boolean quiet, int contents) {
            if (!quiet || stalledSince < 0 || produced != stalledAtProduced || contents != stalledContents) {
                stalledSince = quiet ? gameTime : -1;
                stalledAtProduced = produced;
                stalledContents = contents;
            } else if (gameTime - stalledSince >= STALL_HEAL_TICKS) {
                inserted.clear();
                baselines.clear();
                producedAtReset = produced;
                stalledSince = gameTime;
            }
        }

        void noteProduced(int count) {
            produced += count;
        }

        int remaining(long gameTime) {
            orders.values().removeIf(order -> order.expiresAt() <= gameTime);
            int largest = 0;
            for (Order order : orders.values()) {
                largest = Math.max(largest, order.units() - (int) Math.min(Integer.MAX_VALUE, produced - order.producedAtOrder()));
            }
            return largest;
        }
    }

    private final AbstractFurnaceBlockEntity furnace;
    private final ItemStack ingredient;
    private final Orders orders;
    private final IItemHandler handler;

    public FurnaceNetworkCraftable(AbstractFurnaceBlockEntity furnace, ItemStack ingredient, Orders orders) {
        this.furnace = furnace;
        this.ingredient = ingredient;
        this.orders = orders;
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

    /** Only while a build order is steering the furnace does it ask for input: as many as the order still needs, less what's already loaded. */
    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        Level level = furnace.getLevel();
        if (ingredient.isEmpty() || level == null || displayedResult().isEmpty()) {
            return Map.of();
        }
        ItemStack input = furnace.getItem(SLOT_INPUT);
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, ingredient)) {
            return Map.of();
        }
        int loaded = input.getCount();
        int room = Math.min(ingredient.getMaxStackSize(), furnace.getMaxStackSize()) - loaded;
        int need = Math.min(orders.remaining(level.getGameTime()) - loaded, room);
        return need > 0 ? Map.of(ingredient.getItem(), need) : Map.of();
    }

    @Override
    public Map<Item, Integer> recipeIngredients() {
        return displayedResult().isEmpty() ? Map.of() : Map.of(ingredient.getItem(), 1);
    }

    @Override
    public Map<Item, Integer> stagedIngredients() {
        ItemStack input = furnace.getItem(SLOT_INPUT);
        return !input.isEmpty() && ItemStack.isSameItemSameComponents(input, ingredient)
                ? Map.of(input.getItem(), input.getCount()) : Map.of();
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

    /** Only the result slot: whatever's loaded for cooking isn't finished stock. */
    @Nullable
    @Override
    public IItemHandler outputInventory() {
        return new ResultView();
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
     * Three logical slots regardless of which physical face the pipe is actually attached to: input
     * (insert-only, restricted to {@link #ingredient}), result (extract-only) and fuel (insert-only,
     * anything the furnace itself accepts as fuel except the ingredient, so an ingredient that
     * also burns, like logs, is never spilled into the fuel slot). Bypasses the furnace's own
     * vanilla side restrictions ({@code getSlotsForFace} — input from the top, fuel from the side,
     * result from the bottom) entirely, by talking to the furnace's {@code WorldlyContainer}
     * methods directly rather than through its face-restricted capability — the same reason {@code
     * AutocrafterNetworkHandler} doesn't bother with per-face logic either: this pipe's whole job
     * is combining input and output into one place regardless of orientation.
     */
    private final class FurnaceHandler implements IItemHandler {

        private static final int HANDLER_SLOT_INPUT = 0;
        private static final int HANDLER_SLOT_RESULT = 1;
        private static final int HANDLER_SLOT_FUEL = 2;

        @Override
        public int getSlots() {
            return 3;
        }

        private int furnaceSlot(int slot) {
            return switch (slot) {
                case HANDLER_SLOT_RESULT -> SLOT_RESULT;
                case HANDLER_SLOT_FUEL -> SLOT_FUEL;
                default -> SLOT_INPUT;
            };
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return furnace.getItem(furnaceSlot(slot));
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot == HANDLER_SLOT_RESULT || stack.isEmpty() || !isItemValid(slot, stack)) {
                return stack;
            }
            int target = furnaceSlot(slot);
            ItemStack existing = furnace.getItem(target);
            int limit = Math.min(stack.getMaxStackSize(), furnace.getMaxStackSize());
            if (existing.isEmpty()) {
                int toInsert = Math.min(stack.getCount(), limit);
                if (!simulate) {
                    furnace.setItem(target, stack.copyWithCount(toInsert));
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
                orders.noteProduced(toExtract);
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
            if (slot == HANDLER_SLOT_FUEL) {
                return furnace.canPlaceItem(SLOT_FUEL, stack) && !ItemStack.isSameItemSameComponents(ingredient, stack);
            }
            return slot == HANDLER_SLOT_INPUT && !ingredient.isEmpty() && ItemStack.isSameItemSameComponents(ingredient, stack);
        }
    }

    /** The furnace's result slot alone, extract-only. */
    private final class ResultView implements IItemHandler {

        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return furnace.getItem(SLOT_RESULT);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return handler.extractItem(FurnaceHandler.HANDLER_SLOT_RESULT, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }
}
