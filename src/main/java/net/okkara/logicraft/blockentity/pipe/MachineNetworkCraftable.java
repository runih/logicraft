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
    /** For each ingredient, the face the player pinned it to, or null to find one that takes it. */
    private List<Direction> pinnedFaces = List.of();
    private final FurnaceNetworkCraftable.Orders orders;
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
                                                   List<ItemStack> pattern, List<Direction> patternFaces, ItemStack product,
                                                   FurnaceNetworkCraftable.Orders orders) {
        if (!isMachine(machine) || machine.getLevel() == null || product.isEmpty()) {
            return null;
        }
        List<ItemStack> ingredients = new ArrayList<>();
        List<Direction> pinned = new ArrayList<>();
        for (int i = 0; i < pattern.size(); i++) {
            ItemStack stack = pattern.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            Direction face = i < patternFaces.size() ? patternFaces.get(i) : null;
            int known = -1;
            for (int k = 0; k < ingredients.size() && known < 0; k++) {
                known = ItemStack.isSameItemSameComponents(ingredients.get(k), stack) ? k : -1;
            }
            if (known < 0) {
                ingredients.add(stack.copyWithCount(1));
                pinned.add(face);
            } else {
                ingredients.get(known).grow(1);
                if (pinned.get(known) == null) {
                    pinned.set(known, face);
                }
            }
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        MachineNetworkCraftable craftable = new MachineNetworkCraftable(machine.getLevel(), machine.getBlockPos(), faceTowardsPipe, ingredients, product.copy(), orders);
        craftable.pinnedFaces = pinned;
        return craftable;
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
        // Some machines (Mekanism's factories) show only part of their slots per face but all of them with no face given
        addHandler(found, null);
        return found;
    }

    private void addHandler(List<IItemHandler> into, @Nullable Direction side) {
        IItemHandler candidate = level.getCapability(Capabilities.ItemHandler.BLOCK, machinePos, side);
        if (candidate != null) {
            into.add(candidate);
        }
    }

    /**
     * The face to feed {@code ingredient} through: the first that takes it right now, else the first
     * that would accept it into some slot, else the pipe's own face. Machines with several inputs
     * (Mekanism's infuser) expose each on a different face, so this is chosen per ingredient, unless the
     * player pinned the ingredient to a face, which is then the only one used.
     */
    @Nullable
    private IItemHandler inputHandlerFor(ItemStack ingredient) {
        for (int i = 0; i < ingredients.size() && i < pinnedFaces.size(); i++) {
            if (pinnedFaces.get(i) != null && ItemStack.isSameItemSameComponents(ingredients.get(i), ingredient)) {
                return level.getCapability(Capabilities.ItemHandler.BLOCK, machinePos, pinnedFaces.get(i));
            }
        }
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

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        ItemStack result = displayedResult();
        if (ingredients.isEmpty() || result.isEmpty()) {
            return Map.of();
        }
        int crafts = (orders.remaining(level.getGameTime()) + result.getCount() - 1) / result.getCount();
        Map<Item, Integer> needs = new HashMap<>();
        for (ItemStack ingredient : ingredients) {
            IItemHandler input = inputHandlerFor(ingredient);
            if (input == null) {
                continue;
            }
            int room = ingredient.getMaxStackSize() - ItemHandlerHelper.insertItemStacked(input, ingredient.copyWithCount(ingredient.getMaxStackSize()), true).getCount();
            int need = Math.min(crafts * ingredient.getCount() - loaded(ingredient), room);
            logIfStuck(ingredient, crafts, need, room);
            if (need > 0) {
                needs.merge(ingredient.getItem(), need, Integer::sum);
            }
        }
        return needs;
    }

    private static final Map<BlockPos, Long> LAST_DIAGNOSTIC = new HashMap<>();

    /** Says, at most every 10 seconds, why an ingredient isn't being asked for: which faces of the machine take it. */
    private void logIfStuck(ItemStack ingredient, int crafts, int need, int room) {
        if (need > 0 || crafts <= 0) {
            return;
        }
        long now = level.getGameTime();
        Long last = LAST_DIAGNOSTIC.get(machinePos);
        if (last != null && now - last < 200) {
            return;
        }
        LAST_DIAGNOSTIC.put(machinePos, now);
        StringBuilder faces = new StringBuilder();
        faces.append("block=").append(level.getBlockState(machinePos).getBlock()).append(" noSide=");
        IItemHandler unsided = level.getCapability(Capabilities.ItemHandler.BLOCK, machinePos, null);
        faces.append(unsided == null ? "none" : unsided.getSlots() + " slots").append(' ');
        for (Direction side : SIDES) {
            IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, machinePos, side);
            boolean valid = false;
            for (int slot = 0; handler != null && slot < handler.getSlots(); slot++) {
                valid |= handler.isItemValid(slot, ingredient);
            }
            faces.append(side).append(handler == null ? "=none " : valid ? "=accepts " : "=refuses ");
            for (int slot = 0; handler != null && slot < handler.getSlots(); slot++) {
                faces.append("[slot ").append(slot).append(' ').append(handler.getStackInSlot(slot)).append(" valid=")
                        .append(handler.isItemValid(slot, ingredient)).append(" leftover64=")
                        .append(handler.insertItem(slot, ingredient.copyWithCount(64), true).getCount())
                        .append(" limit=").append(handler.getSlotLimit(slot)).append("] ");
            }
        }
        LogiCraftMod.LOGGER.info("[MachineCraft] {} at {}: needs {}x per craft, {} crafts, room {}, loaded {}; faces: {}",
                ingredient.getItem(), machinePos, ingredient.getCount(), crafts, room, loaded(ingredient), faces);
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
