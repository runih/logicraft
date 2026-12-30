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
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.NetworkCraftable;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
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
    /** What one craft feeds in: one stack per distinct item, the count being how many a craft takes. */
    private final List<ItemStack> ingredients;
    /** The product the player marked, or empty to derive it from the single ingredient via smelting. */
    private final ItemStack target;
    private final FurnaceNetworkCraftable.Orders orders;
    /** Crafts' worth of ingredients the partner pipes (Extension modules) have in the machine, or null when there are none. */
    @Nullable
    private java.util.function.IntSupplier partnerHeldCrafts;
    /**
     * How many crafts of ingredients are sent to the machine at once. The plan already knows exactly what's needed, so
     * a whole batch goes in together; the machine's room and the partner pipes' share still cap it.
     */
    public static final int BATCH_CRAFTS = 32;
    /** How many crafts an ingredient may be ahead of its partner's, so the machine always gets matching sets. */
    public static final int PARTNER_LEAD = BATCH_CRAFTS;

    public MachineNetworkCraftable withPartner(@Nullable java.util.function.IntSupplier partnerHeldCrafts) {
        this.partnerHeldCrafts = partnerHeldCrafts;
        return this;
    }

    private int waitingProducts() {
        int waiting = 0;
        IItemHandler output = outputHandler();
        for (int slot = 0; output != null && slot < output.getSlots(); slot++) {
            if (isResult(output.getStackInSlot(slot))) {
                waiting += output.getStackInSlot(slot).getCount();
            }
        }
        return waiting;
    }

    /** The orders ledger this machine's Crafting module keeps; Extension pipes record their deliveries in it too. */
    FurnaceNetworkCraftable.Orders orders() {
        return orders;
    }

    /** Crafts that have used up their ingredients: made, or finished and waiting in the output. */
    int consumedCrafts() {
        ItemStack result = displayedResult();
        return result.isEmpty() ? 0 : (int) Math.min(Integer.MAX_VALUE, (orders.producedSinceReset() + waitingProducts()) / result.getCount());
    }

    /** How many crafts' worth of every ingredient the machine has taken in and not yet turned into product. */
    public int heldCrafts() {
        ItemStack result = displayedResult();
        if (ingredients.isEmpty() || result.isEmpty()) {
            return 0;
        }
        int consumedCrafts = (int) Math.min(Integer.MAX_VALUE, (orders.producedSinceReset() + waitingProducts()) / result.getCount());
        int crafts = Integer.MAX_VALUE;
        for (ItemStack ingredient : ingredients) {
            int held = Math.max(loaded(ingredient), orders.inserted(ingredient.getItem()) - consumedCrafts * ingredient.getCount());
            crafts = Math.min(crafts, held / Math.max(1, ingredient.getCount()));
        }
        return crafts == Integer.MAX_VALUE ? 0 : crafts;
    }
    private final IItemHandler handler = new MachineHandler();

    private MachineNetworkCraftable(Level level, BlockPos machinePos, @Nullable Direction preferredSide, List<ItemStack> ingredients,
                                    ItemStack target, FurnaceNetworkCraftable.Orders orders) {
        this.level = level;
        this.machinePos = machinePos;
        this.preferredSide = preferredSide;
        this.ingredients = ingredients;
        this.target = target;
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
        return new MachineNetworkCraftable(target.getLevel(), target.getBlockPos(), faceTowardsPipe,
                ingredient.isEmpty() ? List.of() : List.of(ingredient.copyWithCount(1)), ItemStack.EMPTY, orders);
    }

    /**
     * A machine whose recipe the player spelled out: the pattern's items go in (a repeated item
     * means that many per craft) and {@code product} is what comes out. Empty when either is missing.
     */
    @Nullable
    public static MachineNetworkCraftable ofRecipe(@Nullable BlockEntity machine, @Nullable Direction faceTowardsPipe,
                                                   List<ItemStack> pattern, ItemStack product, FurnaceNetworkCraftable.Orders orders) {
        if (!isMachine(machine) || machine.getLevel() == null || product.isEmpty()) {
            return null;
        }
        List<ItemStack> ingredients = new ArrayList<>();
        for (ItemStack stack : pattern) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack same = ingredients.stream().filter(known -> ItemStack.isSameItemSameComponents(known, stack)).findFirst().orElse(null);
            if (same == null) {
                ingredients.add(stack.copyWithCount(1));
            } else {
                same.grow(1);
            }
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        return new MachineNetworkCraftable(machine.getLevel(), machine.getBlockPos(), faceTowardsPipe, ingredients, product.copy(), orders);
    }

    private boolean wantsIngredient(ItemStack stack) {
        return ingredients.stream().anyMatch(ingredient -> ItemStack.isSameItemSameComponents(ingredient, stack));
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

    /**
     * The face to feed {@code ingredient} through: the first that takes it right now, else the first
     * that would accept it into some slot, else the pipe's own face. Machines with several inputs
     * (Mekanism's infuser) expose each on a different face, so this is chosen per ingredient.
     */
    @Nullable
    private IItemHandler inputHandlerFor(ItemStack ingredient) {
        List<IItemHandler> candidates = candidates();
        for (IItemHandler candidate : candidates) {
            if (ItemHandlerHelper.insertItemStacked(candidate, ingredient.copyWithCount(1), true).isEmpty()) {
                return candidate;
            }
        }
        for (IItemHandler candidate : candidates) {
            for (int slot = 0; slot < candidate.getSlots(); slot++) {
                if (candidate.isItemValid(slot, ingredient)) {
                    return candidate;
                }
            }
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    /** The distinct faces the ingredients are fed through, in ingredient order. */
    private List<IItemHandler> inputHandlers() {
        List<IItemHandler> handlers = new ArrayList<>();
        for (ItemStack ingredient : ingredients) {
            IItemHandler handler = inputHandlerFor(ingredient);
            if (handler != null && !handlers.contains(handler)) {
                handlers.add(handler);
            }
        }
        return handlers;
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
        if (!target.isEmpty()) {
            return target.copy();
        }
        if (ingredients.size() != 1) {
            return ItemStack.EMPTY;
        }
        ItemStack ingredient = ingredients.get(0);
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
        return ingredients.stream().map(stack -> stack.copyWithCount(1)).toList();
    }

    private int loaded(ItemStack ingredient) {
        IItemHandler input = inputHandlerFor(ingredient);
        int total = 0;
        for (int slot = 0; input != null && slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (ItemStack.isSameItemSameComponents(stack, ingredient)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** How many crafts of the marked product are still to come out, by the build orders standing on this machine. */
    public int craftsRemaining(long gameTime) {
        ItemStack result = displayedResult();
        return result.isEmpty() ? 0 : (orders.remaining(gameTime) + result.getCount() - 1) / result.getCount();
    }

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        ItemStack result = displayedResult();
        if (ingredients.isEmpty() || result.isEmpty()) {
            return Map.of();
        }
        // Finished product still in the output slots has already used up its ingredients but isn't off the orders yet.
        int waiting = 0;
        IItemHandler output = outputHandler();
        for (int slot = 0; output != null && slot < output.getSlots(); slot++) {
            if (isResult(output.getStackInSlot(slot))) {
                waiting += output.getStackInSlot(slot).getCount();
            }
        }
        int remainingProducts = orders.remaining(level.getGameTime());
        orders.updateLedger(level.getGameTime(), remainingProducts <= 0);
        int contents = 0;
        for (ItemStack ingredient : ingredients) {
            contents = contents * 31 + loaded(ingredient);
        }
        orders.healIfStalled(level.getGameTime(), remainingProducts > 0 && waiting == 0, contents);
        int crafts = (Math.max(0, remainingProducts - waiting) + result.getCount() - 1) / result.getCount();
        int consumedCrafts = (int) Math.min(Integer.MAX_VALUE, (orders.producedSinceReset() + waiting) / result.getCount());
        Map<Item, Integer> needs = new HashMap<>();
        // One batch is as many crafts as every ingredient has room for in the machine, so a set goes in whole and nothing overfills.
        int batch = Math.min(crafts, BATCH_CRAFTS);
        for (ItemStack ingredient : ingredients) {
            IItemHandler input = inputHandlerFor(ingredient);
            if (input != null) {
                int space = ingredient.getMaxStackSize() - ItemHandlerHelper.insertItemStacked(input, ingredient.copyWithCount(ingredient.getMaxStackSize()), true).getCount();
                int held = Math.max(loaded(ingredient), orders.inserted(ingredient.getItem()) - consumedCrafts * ingredient.getCount());
                batch = Math.min(batch, (held + space) / Math.max(1, ingredient.getCount()));
            }
        }
        for (ItemStack ingredient : ingredients) {
            IItemHandler input = inputHandlerFor(ingredient);
            if (input == null) {
                continue;
            }
            int room = ingredient.getMaxStackSize() - ItemHandlerHelper.insertItemStacked(input, ingredient.copyWithCount(ingredient.getMaxStackSize()), true).getCount();
            // Mekanism takes an ingredient out of its slot when the operation starts, so what's inside a running one only shows in the ledger.
            int held = Math.max(loaded(ingredient), orders.inserted(ingredient.getItem()) - consumedCrafts * ingredient.getCount());
            int need = Math.min(batch * ingredient.getCount() - held, room);
            int partner = partnerHeldCrafts == null ? Integer.MAX_VALUE : partnerHeldCrafts.getAsInt();
            if (partner != Integer.MAX_VALUE) {
                // Hold back until the partner pipes have delivered their share, so both halves of a craft enter the machine together.
                need = Math.min(need, (partner + PARTNER_LEAD) * ingredient.getCount() - held);
            }
            if (need > 0) {
                needs.merge(ingredient.getItem(), need, Integer::sum);
            }
        }
        return needs;
    }

    @Override
    public Map<Item, Integer> recipeIngredients() {
        if (displayedResult().isEmpty()) {
            return Map.of();
        }
        Map<Item, Integer> perCraft = new HashMap<>();
        for (ItemStack ingredient : ingredients) {
            perCraft.merge(ingredient.getItem(), ingredient.getCount(), Integer::sum);
        }
        return perCraft;
    }

    @Override
    public Map<Item, Integer> stagedIngredients() {
        Map<Item, Integer> staged = new HashMap<>();
        for (ItemStack ingredient : ingredients) {
            int loaded = loaded(ingredient);
            if (loaded > 0) {
                staged.merge(ingredient.getItem(), loaded, Integer::sum);
            }
        }
        return staged;
    }

    /** Ingredients waiting in the machine's input slots, extractable so an idle crafter can send them back; anything already inside a running operation stays. */
    @Override
    @Nullable
    public IItemHandler returnableIngredients() {
        List<IItemHandler> inputs = inputHandlers();
        if (inputs.isEmpty()) {
            return null;
        }
        return new IItemHandler() {
            private int[] locate(int slot) {
                int offset = slot;
                for (int i = 0; i < inputs.size(); i++) {
                    if (offset < inputs.get(i).getSlots()) {
                        return new int[] {i, offset};
                    }
                    offset -= inputs.get(i).getSlots();
                }
                return null;
            }

            @Override
            public int getSlots() {
                return inputs.stream().mapToInt(IItemHandler::getSlots).sum();
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                int[] at = locate(slot);
                return at == null ? ItemStack.EMPTY : inputs.get(at[0]).getStackInSlot(at[1]);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                int[] at = locate(slot);
                if (at == null || !wantsIngredient(inputs.get(at[0]).getStackInSlot(at[1]))) {
                    return ItemStack.EMPTY;
                }
                ItemStack taken = inputs.get(at[0]).extractItem(at[1], amount, simulate);
                if (!simulate && !taken.isEmpty()) {
                    orders.noteInserted(taken.getItem(), -taken.getCount());
                }
                return taken;
            }

            @Override
            public int getSlotLimit(int slot) {
                int[] at = locate(slot);
                return at == null ? 0 : inputs.get(at[0]).getSlotLimit(at[1]);
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return false;
            }
        };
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
     * What the pipe sees: the feeding faces' slots first (insert-only, only the configured
     * ingredients, contents hidden since they're not finished stock), then the collecting face's
     * slots (extract-only, only the finished product).
     */
    private final class MachineHandler implements IItemHandler {

        private static int slotsOf(@Nullable IItemHandler handler) {
            return handler == null ? 0 : handler.getSlots();
        }

        /** Resolves a combined slot index to the handler and slot it stands for, or null past the inputs. */
        @Nullable
        private Object[] inputAt(List<IItemHandler> inputs, int slot) {
            int offset = slot;
            for (IItemHandler input : inputs) {
                if (offset < input.getSlots()) {
                    return new Object[]{input, offset};
                }
                offset -= input.getSlots();
            }
            return null;
        }

        private int inputSlots(List<IItemHandler> inputs) {
            return inputs.stream().mapToInt(IItemHandler::getSlots).sum();
        }

        @Override
        public int getSlots() {
            return inputSlots(inputHandlers()) + slotsOf(outputHandler());
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            int inputSlots = inputSlots(inputHandlers());
            if (slot < inputSlots) {
                return ItemStack.EMPTY;
            }
            IItemHandler output = outputHandler();
            return output == null ? ItemStack.EMPTY : new ResultView(output).getStackInSlot(slot - inputSlots);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            Object[] at = inputAt(inputHandlers(), slot);
            if (at == null || !wantsIngredient(stack)) {
                return stack;
            }
            return ((IItemHandler) at[0]).insertItem((Integer) at[1], stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            int inputSlots = inputSlots(inputHandlers());
            IItemHandler output = outputHandler();
            if (output == null || slot < inputSlots) {
                return ItemStack.EMPTY;
            }
            return new ResultView(output).extractItem(slot - inputSlots, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            List<IItemHandler> inputs = inputHandlers();
            Object[] at = inputAt(inputs, slot);
            if (at != null) {
                return ((IItemHandler) at[0]).getSlotLimit((Integer) at[1]);
            }
            IItemHandler output = outputHandler();
            return output == null ? 0 : output.getSlotLimit(slot - inputSlots(inputs));
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            Object[] at = inputAt(inputHandlers(), slot);
            return at != null && wantsIngredient(stack) && ((IItemHandler) at[0]).isItemValid((Integer) at[1], stack);
        }
    }
}
