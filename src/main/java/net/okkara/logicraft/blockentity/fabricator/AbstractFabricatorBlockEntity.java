package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.CraftActivity;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.blockentity.pipe.PipeTransferLogic;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.recipe.FabricatorIngredient;
import net.okkara.logicraft.recipe.FabricatorRecipeInput;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared base for {@link PipeFabricatorBlockEntity} and {@link ModuleFabricatorBlockEntity}: a
 * fixed 3-slot grid (laid out horizontally or vertically — purely a {@code Menu}/{@code Screen}
 * layout detail, not a data concern here) plus whichever recipe the player picked from this
 * block's own build-list, persisted across closing the screen so reopening keeps the selection.
 * Each Fabricator holds its own small RF buffer, filled from outside like any other machine — the
 * Power Controller only powers the pipe network's transfers and never feeds a Fabricator; a Power
 * Converter's Power module on an adjacent Modular pipe (or any other RF source) does.
 * A craft starts from the screen's Create button, a redstone pulse (see {@link
 * #onNeighborRedstoneChanged}) or a Crafting Pipe, all through {@link #startCraft}. It spends the
 * ingredients and RF right away, plays the build animation, and only then drops the result into
 * the output slot — a plain accumulator a player (or an attached pipe) draws from afterward, the
 * same shape as a furnace's output slot.
 * Through a Crafting Pipe the selected recipe also becomes something the network can build: a
 * Request pipe lists {@link #displayedResult} as requestable, and while a build order is open
 * ({@link #plannedOutput}) the pipe fetches the ingredients and triggers each craft.
 */
public abstract class AbstractFabricatorBlockEntity extends BlockEntity implements MenuProvider, NetworkCraftable {

    public static final int GRID_SIZE = 3;
    /** Room for dozens of the dearest recipe; the machine only needs a craft's worth at a time. */
    public static final int ENERGY_CAPACITY = 5_000;
    private static final int ENERGY_MAX_RECEIVE = 1_000;

    private final FabricatorEnergy energy = new FabricatorEnergy();

    private final NonNullList<ItemStack> grid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private final NonNullList<ItemStack> output = NonNullList.withSize(1, ItemStack.EMPTY);
    private final FabricatorItemHandler itemHandler = new FabricatorItemHandler(this);
    @Nullable
    private ResourceLocation selectedRecipeId;
    private boolean poweredPrevious;

    private static final long NO_CRAFT = -1L;
    /** Game time the running craft started at, or {@link #NO_CRAFT}. */
    private long craftStartTick = NO_CRAFT;
    /** Ticks a craft had already been running when this block entity was loaded, until {@link #resolveLoadedCraft} converts it. */
    private int loadedElapsed = -1;
    private int craftDuration;
    /** The finished item waiting inside the machine for the animation to end. */
    private ItemStack craftingResult = ItemStack.EMPTY;

    private record OrderKey(BlockPos source, Item item) {
    }

    private record PlannedOutput(int units, long expiresAt, long producedAtOrder) {
    }

    /** Build orders currently steering this fabricator, per originating request and item; transient and self-expiring. */
    private final Map<OrderKey, PlannedOutput> plannedOutputs = new HashMap<>();
    /** Items finished since loading, per item — what build orders count down against. */
    private final Map<Item, Long> producedTotals = new HashMap<>();
    /** One network-facing view per recipe, kept so the planner sees the same object every time. */
    private final Map<ResourceLocation, FabricatorRecipeView> recipeViews = new HashMap<>();

    /** Just the three grid slots, so ingredients left over from another recipe can be sent back into the network. */
    private final IItemHandler gridView = new IItemHandler() {
        @Override
        public int getSlots() {
            return GRID_SIZE;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return grid.get(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack existing = grid.get(slot);
            if (existing.isEmpty() || amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = existing.copyWithCount(Math.min(amount, existing.getCount()));
            if (!simulate) {
                existing.shrink(taken.getCount());
                if (existing.isEmpty()) {
                    grid.set(slot, ItemStack.EMPTY);
                }
                syncToClients();
            }
            return taken;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    };

    /** Only the output slot, for a Crafting Pipe to count and collect finished results without mistaking the grid for stock. */
    private final IItemHandler outputView = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return output.get(0);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return itemHandler.extractItem(3, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    };

    protected AbstractFabricatorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public NonNullList<ItemStack> grid() {
        return grid;
    }

    /** Where a finished craft lands — a plain accumulator slot, not tied to any particular craft. */
    public NonNullList<ItemStack> output() {
        return output;
    }

    /** The capability view registered in {@code ModCapabilities} — also used directly by a Crafting Pipe/Module, bypassing the capability lookup. */
    public IItemHandler itemHandler() {
        return itemHandler;
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return itemHandler;
    }

    /** Every recipe this kind of Fabricator knows, for the network to offer as things it can build. */
    protected abstract List<? extends RecipeHolder<? extends AbstractFabricatorRecipe>> allRecipes();

    /** One crafter per recipe, so a Request pipe can request any of them — see {@link FabricatorRecipeView}. */
    @Override
    public List<NetworkCraftable> variants() {
        List<NetworkCraftable> variants = new ArrayList<>();
        if (level == null) {
            return variants;
        }
        for (RecipeHolder<? extends AbstractFabricatorRecipe> holder : allRecipes()) {
            variants.add(viewFor(holder.id(), holder.value()));
        }
        return variants;
    }

    private FabricatorRecipeView viewFor(ResourceLocation id, AbstractFabricatorRecipe recipe) {
        return recipeViews.compute(id, (key, old) -> old != null && old.recipe() == recipe ? old : new FabricatorRecipeView(this, id, recipe));
    }

    /** The view of whatever recipe is selected on the machine right now, or null. */
    @Nullable
    private FabricatorRecipeView selectedView() {
        AbstractFabricatorRecipe recipe = resolveSelectedRecipe();
        return recipe == null || selectedRecipeId == null ? null : viewFor(selectedRecipeId, recipe);
    }

    /**
     * What the selected recipe still lacks in the grid. Empty unless an order wants more of it than
     * is already being made (see {@link #plannedOutput}), so a Crafting Pipe only fetches
     * ingredients for a craft somebody asked for.
     */
    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        FabricatorRecipeView view = selectedView();
        return view == null ? new LinkedHashMap<>() : view.pendingIngredientNeed();
    }

    /**
     * Each still-unmet {@link FabricatorIngredient} of {@code recipe}, reported as its result item and
     * the count still missing — the same greedy per-slot matching the screen's ghost icons use, with
     * a partly filled slot counted as part of the way there.
     */
    public Map<Item, Integer> missingIngredients(AbstractFabricatorRecipe recipe) {
        Map<Item, Integer> need = new LinkedHashMap<>();
        boolean[] used = new boolean[grid.size()];
        for (FabricatorIngredient requirement : recipe.fabricatorIngredients()) {
            if (claimSlot(requirement, used, true) >= 0) {
                continue;
            }
            ItemStack[] options = requirement.ingredient().getItems();
            if (options.length == 0) {
                continue;
            }
            int held = 0;
            int partial = claimSlot(requirement, used, false);
            if (partial >= 0 && grid.get(partial).is(options[0].getItem())) {
                held = grid.get(partial).getCount();
            }
            need.merge(options[0].getItem(), requirement.count() - held, Integer::max);
        }
        return need;
    }

    /** Marks and returns the first unused grid slot holding {@code requirement} (in full if {@code fully}), or -1. */
    private int claimSlot(FabricatorIngredient requirement, boolean[] used, boolean fully) {
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.get(i);
            if (!used[i] && !stack.isEmpty() && (fully ? requirement.matches(stack) : requirement.ingredient().test(stack))) {
                used[i] = true;
                return i;
            }
        }
        return -1;
    }

    @Override
    public ItemStack displayedResult() {
        FabricatorRecipeView view = selectedView();
        return view == null ? ItemStack.EMPTY : view.displayedResult();
    }

    @Override
    public List<ItemStack> displayedIngredients() {
        FabricatorRecipeView view = selectedView();
        return view == null ? List.of() : view.displayedIngredients();
    }

    @Override
    public Map<Item, Integer> recipeIngredients() {
        FabricatorRecipeView view = selectedView();
        return view == null ? Map.of() : view.recipeIngredients();
    }

    @Override
    public Map<Item, Integer> stagedIngredients() {
        Map<Item, Integer> staged = new HashMap<>();
        for (ItemStack stack : grid) {
            if (!stack.isEmpty()) {
                staged.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        return staged;
    }

    @Override
    public IItemHandler outputInventory() {
        return outputView;
    }

    @Override
    public void setPlannedOutput(BlockPos source, int units, long expiresAtGameTime) {
        FabricatorRecipeView view = selectedView();
        if (view != null) {
            view.setPlannedOutput(source, units, expiresAtGameTime);
        }
    }

    @Override
    public int plannedOutput(long gameTime) {
        FabricatorRecipeView view = selectedView();
        return view == null ? 0 : view.plannedOutput(gameTime);
    }

    @Override
    public void clearPlannedOutputs() {
        plannedOutputs.clear();
    }

    @Override
    public IItemHandler resettableIngredients() {
        return gridView;
    }

    void setPlannedOutput(Item item, BlockPos source, int units, long expiresAtGameTime) {
        OrderKey key = new OrderKey(source, item);
        if (units <= 0) {
            plannedOutputs.remove(key);
        } else {
            plannedOutputs.put(key, new PlannedOutput(units, expiresAtGameTime, producedTotals.getOrDefault(item, 0L)));
        }
    }

    /** How many more of {@code item} the open build orders still want made. */
    int plannedOutput(Item item, long gameTime) {
        plannedOutputs.values().removeIf(order -> order.expiresAt() <= gameTime);
        int largest = 0;
        long produced = producedTotals.getOrDefault(item, 0L);
        for (Map.Entry<OrderKey, PlannedOutput> order : plannedOutputs.entrySet()) {
            if (order.getKey().item() == item) {
                PlannedOutput planned = order.getValue();
                largest = Math.max(largest, planned.units() - (int) Math.min(Integer.MAX_VALUE, produced - planned.producedAtOrder()));
            }
        }
        return largest;
    }

    /** How many of {@code item} are being built right now and so already count towards an order. */
    int craftingCountOf(Item item) {
        return craftingResult.is(item) ? craftingResult.getCount() : 0;
    }

    /**
     * Switches the machine over to {@code recipe} for a network order, if it can: nothing may be
     * mid-craft, the recipe it's on must have no order left, and whatever is in its slots that the
     * new recipe has no use for is first sent back into the network. Returns whether it is now
     * set to that recipe.
     */
    boolean claimRecipe(ResourceLocation id, AbstractFabricatorRecipe recipe) {
        if (id.equals(selectedRecipeId)) {
            // Leftovers from an earlier recipe would otherwise fill the grid and leave no slot for the missing ingredient.
            return isCrafting() || sendBackWhatDoesNotFit(recipe);
        }
        if (isCrafting() || level == null) {
            return false;
        }
        AbstractFabricatorRecipe current = resolveSelectedRecipe();
        // A recipe that makes one of the current recipe's own ingredients may cut in, or the machine would wait forever on a part only it can build.
        if (current != null && plannedOutput(current.rawResult().getItem(), level.getGameTime()) > 0 && !usedBy(current, recipe.rawResult())) {
            return false;
        }
        if (!sendBackWhatDoesNotFit(recipe)) {
            return false;
        }
        setSelectedRecipeId(id);
        moveOutputIntoGrid(recipe);
        return true;
    }

    /** A finished part the new recipe uses (a routing pipe built for a crafting pipe) goes straight into the grid instead of out through the network and back. */
    private void moveOutputIntoGrid(AbstractFabricatorRecipe recipe) {
        ItemStack finished = output.get(0);
        if (finished.isEmpty() || !usedBy(recipe, finished)) {
            return;
        }
        ItemStack leftover = ItemHandlerHelper.insertItemStacked(itemHandler, finished.copy(), false);
        output.set(0, leftover);
        syncToClients();
    }

    private boolean sendBackWhatDoesNotFit(AbstractFabricatorRecipe recipe) {
        LogisticsNetwork network = attachedNetwork();
        BlockPos pipePos = attachedPipePos();
        for (int attempt = 0; attempt < 2; attempt++) {
            boolean clear = true;
            for (ItemStack stack : grid) {
                clear &= stack.isEmpty() || usedBy(recipe, stack);
            }
            ItemStack finished = output.get(0);
            clear &= finished.isEmpty() || ItemStack.isSameItemSameComponents(finished, recipe.rawResult()) || usedBy(recipe, finished);
            if (clear) {
                return true;
            }
            if (attempt == 0 && network != null && pipePos != null) {
                PipeTransferLogic.pushUpTo(gridView, pipePos, network, 64, stack -> !usedBy(recipe, stack));
                PipeTransferLogic.pushUpTo(outputView, pipePos, network, 64,
                        stack -> !ItemStack.isSameItemSameComponents(stack, recipe.rawResult()) && !usedBy(recipe, stack));
            }
        }
        return false;
    }

    /** Cancels a build: the grid's contents go back into the network, and whatever it won't take goes to {@code player}. */
    public void clearGrid(Player player) {
        LogisticsNetwork network = attachedNetwork();
        BlockPos pipePos = attachedPipePos();
        if (network != null && pipePos != null) {
            int sent;
            do {
                sent = PipeTransferLogic.pushUpTo(gridView, pipePos, network, 64);
            } while (sent > 0);
        }
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.get(i);
            if (!stack.isEmpty()) {
                grid.set(i, ItemStack.EMPTY);
                player.getInventory().placeItemBackInInventory(stack);
            }
        }
        syncToClients();
    }

    private static boolean usedBy(AbstractFabricatorRecipe recipe, ItemStack stack) {
        return recipe.fabricatorIngredients().stream().anyMatch(requirement -> requirement.ingredient().test(stack));
    }

    @Nullable
    public ResourceLocation selectedRecipeId() {
        return selectedRecipeId;
    }

    public void setSelectedRecipeId(@Nullable ResourceLocation id) {
        this.selectedRecipeId = id;
        syncToClients();
    }

    /**
     * Called from the Block's {@code neighborChanged} on every redstone update; fires {@link
     * #tryAutoCraft} once on the rising edge only (power going from off to on), same trigger shape
     * as a vanilla dispenser, so holding the signal high doesn't repeat-fire every tick.
     */
    public void onNeighborRedstoneChanged() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        boolean powered = level.hasNeighborSignal(worldPosition);
        if (powered && !poweredPrevious) {
            tryAutoCraft();
        }
        poweredPrevious = powered;
    }

    /**
     * Crafts once if everything lines up: a recipe is selected, the grid currently matches it, the
     * machine holds its {@code rf_cost}, and the output slot has room for the result. Silently
     * does nothing otherwise — the screen's buffer gauge and ghost icons are what tell the player
     * why, there's no separate failure feedback here.
     */
    @Override
    public void autoCraftTick() {
        tryAutoCraft();
    }

    public void tryAutoCraft() {
        startCraft();
    }

    /** How many ticks crafting {@code recipe} takes; 0 means the result appears immediately, with no animation. */
    protected int craftDurationFor(AbstractFabricatorRecipe recipe) {
        return 0;
    }

    /** How many ticks the running craft takes; fixed when it starts, so it survives a recipe or config change. */
    protected final int craftDurationTicks() {
        return craftDuration;
    }

    /** Whether a craft is running right now (its ingredients are already spent, its result not yet delivered). */
    public boolean isCrafting() {
        return craftStartTick != NO_CRAFT || loadedElapsed >= 0;
    }

    /** How far through the current craft we are, 0.0 to 1.0, or -1 when idle. Works on both sides. */
    public float craftProgress(float partialTick) {
        resolveLoadedCraft();
        if (craftStartTick == NO_CRAFT || level == null || craftDurationTicks() <= 0) {
            return -1F;
        }
        float elapsed = level.getGameTime() - craftStartTick + partialTick;
        return Math.max(0F, Math.min(1F, elapsed / craftDurationTicks()));
    }

    /** The item shown inside the machine: the result in the making, otherwise whatever the selected recipe builds. */
    public ItemStack displayStack() {
        if (!craftingResult.isEmpty()) {
            return craftingResult;
        }
        AbstractFabricatorRecipe recipe = resolveSelectedRecipe();
        return recipe == null ? ItemStack.EMPTY : recipe.rawResult();
    }

    /** The selected recipe, if any — on the client too, since recipes are synced to every player. */
    @Nullable
    public AbstractFabricatorRecipe selectedRecipe() {
        return resolveSelectedRecipe();
    }

    public ItemStack craftingResult() {
        return craftingResult;
    }

    /**
     * Why a craft can or can't start right now. {@code availableEnergy} is passed in because the
     * server asks the network directly, while the screen only knows the value synced to it.
     */
    public FabricatorCraftStatus craftStatus(@Nullable AbstractFabricatorRecipe recipe, int availableEnergy) {
        if (isCrafting()) {
            return isFinishedButUndeliverable() ? FabricatorCraftStatus.OUTPUT_BLOCKED : FabricatorCraftStatus.BUSY;
        }
        if (recipe == null || level == null) {
            return FabricatorCraftStatus.NO_RECIPE;
        }
        FabricatorRecipeInput input = new FabricatorRecipeInput(grid);
        if (!recipe.matches(input, level)) {
            return FabricatorCraftStatus.MISSING_INGREDIENTS;
        }
        if (availableEnergy < recipe.rfCost()) {
            return FabricatorCraftStatus.NOT_ENOUGH_ENERGY;
        }
        if (!outputHasRoomFor(recipe.rawResult())) {
            return FabricatorCraftStatus.OUTPUT_BLOCKED;
        }
        return FabricatorCraftStatus.READY;
    }

    /** The animation has played out, but the result can't be moved to the output slot yet — the machine is stuck until it's emptied. */
    private boolean isFinishedButUndeliverable() {
        return !craftingResult.isEmpty() && craftProgress(0F) >= 1F && !outputHasRoomFor(craftingResult);
    }

    /** What this machine is doing about {@code recipe}, for the network's request view; server side only. */
    CraftActivity activityFor(AbstractFabricatorRecipe recipe, boolean selected) {
        if (!selected) {
            return CraftActivity.IDLE;
        }
        return switch (craftStatus(recipe, bufferedEnergy())) {
            case BUSY -> CraftActivity.WORKING;
            case MISSING_INGREDIENTS -> CraftActivity.WAITING_INGREDIENTS;
            case NOT_ENOUGH_ENERGY -> CraftActivity.WAITING_POWER;
            case OUTPUT_BLOCKED -> CraftActivity.OUTPUT_BLOCKED;
            case READY, NO_RECIPE -> CraftActivity.IDLE;
        };
    }

    /**
     * Spends the ingredients and RF and starts the build. The result is held inside the machine
     * until the animation has played, then moved to the output slot (see {@link #finishCraft}).
     * Does nothing unless {@link #craftStatus} says {@code READY}.
     */
    public boolean startCraft() {
        if (!(level instanceof ServerLevel)) {
            return false;
        }
        AbstractFabricatorRecipe recipe = resolveSelectedRecipe();
        if (recipe == null || craftStatus(recipe, bufferedEnergy()) != FabricatorCraftStatus.READY
                || !canAffordCraft(recipe.rfCost())) {
            return false;
        }
        craftingResult = recipe.assemble(new FabricatorRecipeInput(grid), level.registryAccess());
        consumeIngredients(recipe);
        consumeCraftEnergy(recipe.rfCost());
        craftDuration = craftDurationFor(recipe);
        if (craftDurationTicks() <= 0) {
            finishCraft();
        } else {
            craftStartTick = level.getGameTime();
            playCraftStartSound();
            syncToClients();
        }
        return true;
    }

    /** Called every server tick by the block's ticker; plays the beats of the animation and delivers the result at the end. */
    public void serverTick() {
        resolveLoadedCraft();
        if (craftStartTick == NO_CRAFT || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int elapsed = (int) (level.getGameTime() - craftStartTick);
        onCraftTick(serverLevel, elapsed);
        if (elapsed >= craftDurationTicks()) {
            finishCraft();
        }
    }

    private void finishCraft() {
        if (!outputHasRoomFor(craftingResult)) {
            return;
        }
        ItemStack existingOutput = output.get(0);
        if (existingOutput.isEmpty()) {
            output.set(0, craftingResult);
        } else {
            existingOutput.grow(craftingResult.getCount());
        }
        producedTotals.merge(craftingResult.getItem(), (long) craftingResult.getCount(), Long::sum);
        craftingResult = ItemStack.EMPTY;
        craftStartTick = NO_CRAFT;
        loadedElapsed = -1;
        if (level != null) {
            playCraftDoneSound();
        }
        syncToClients();
    }

    /** The sound when a craft starts. Fabricators with their own style (a laser, say) override this and the two below. */
    protected void playCraftStartSound() {
        level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.5F, 1.4F);
    }

    /** Called every server tick while a craft runs, to play the beats of the animation; {@code elapsed} counts ticks since the start. */
    protected void onCraftTick(ServerLevel serverLevel, int elapsed) {
        if (FabricatorAnimation.isStrokeTick(elapsed, craftDurationTicks())) {
            level.playSound(null, worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.35F, 1.5F);
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 6, 0.2, 0.05, 0.2, 0.15);
        }
    }

    protected void playCraftDoneSound() {
        level.playSound(null, worldPosition, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
    }

    private boolean outputHasRoomFor(ItemStack result) {
        ItemStack existingOutput = output.get(0);
        return existingOutput.isEmpty()
                || (ItemStack.isSameItemSameComponents(existingOutput, result)
                && existingOutput.getCount() + result.getCount() <= existingOutput.getMaxStackSize());
    }

    /** After loading from disk or a network sync we only know how long ago the craft started, so pin it to this world's clock. */
    private void resolveLoadedCraft() {
        if (loadedElapsed >= 0 && level != null) {
            craftStartTick = level.getGameTime() - loadedElapsed;
            loadedElapsed = -1;
        }
    }

    /** Ticker for the owning block: only the server advances a craft; the client just reads {@link #craftProgress}. */
    @Nullable
    public static <T extends BlockEntity> BlockEntityTicker<T> serverTicker(Level level, BlockEntityType<T> actual,
                                                                             BlockEntityType<? extends AbstractFabricatorBlockEntity> expected) {
        if (level.isClientSide || actual != expected) {
            return null;
        }
        return (tickLevel, pos, state, blockEntity) -> ((AbstractFabricatorBlockEntity) blockEntity).serverTick();
    }

    private void consumeIngredients(AbstractFabricatorRecipe recipe) {
        boolean[] used = new boolean[grid.size()];
        for (FabricatorIngredient requirement : recipe.fabricatorIngredients()) {
            for (int i = 0; i < grid.size(); i++) {
                if (used[i]) {
                    continue;
                }
                ItemStack stack = grid.get(i);
                if (!stack.isEmpty() && requirement.matches(stack)) {
                    used[i] = true;
                    stack.shrink(requirement.count());
                    if (stack.isEmpty()) {
                        grid.set(i, ItemStack.EMPTY);
                    }
                    break;
                }
            }
        }
    }

    @Nullable
    private AbstractFabricatorRecipe resolveSelectedRecipe() {
        if (selectedRecipeId == null || level == null) {
            return null;
        }
        return level.getRecipeManager().byKey(selectedRecipeId)
                .map(RecipeHolder::value)
                .filter(AbstractFabricatorRecipe.class::isInstance)
                .map(AbstractFabricatorRecipe.class::cast)
                .orElse(null);
    }

    /** Pushes the grid/selection to every client tracking this block, not just a viewer with the screen open. */
    public void syncToClients() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /**
     * The network reachable through whichever adjacent pipe this Fabricator happens to be touching
     * — same proximity rule the Power Controller itself and the Improved Crafting Grid's Request
     * pipe already use, rather than a magic "anywhere in the network" shortcut. {@code null} if no
     * pipe is attached, or the attached pipe isn't (yet) part of any network.
     */
    @Nullable
    private LogisticsNetwork attachedNetwork() {
        BlockPos pipePos = attachedPipePos();
        return pipePos == null || !(level instanceof ServerLevel serverLevel) ? null : LogisticsNetworkManager.get(serverLevel).networkAt(pipePos);
    }

    /** The adjacent pipe that belongs to a network, if any — the one this Fabricator talks to the network through. */
    @Nullable
    private BlockPos attachedPipePos() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = worldPosition.relative(dir);
            if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock
                    && LogisticsNetworkManager.get(serverLevel).networkAt(neighborPos) != null) {
                return neighborPos;
            }
        }
        return null;
    }

    /** Whether the machine holds enough RF right now to afford a craft costing {@code rfCost} — a peek, not a spend. */
    public boolean canAffordCraft(int rfCost) {
        return energy.getEnergyStored() >= rfCost;
    }

    /** Actually spends the RF; only call once a craft is really happening. */
    public boolean consumeCraftEnergy(int rfCost) {
        return energy.spend(rfCost);
    }

    /** For the screen's gauge — how much RF the machine holds right now. */
    public int bufferedEnergy() {
        return energy.getEnergyStored();
    }

    /** The receive-only RF buffer other blocks (a Power Converter's pipes, cables) fill the machine through. */
    public IEnergyStorage energyStorage() {
        return energy;
    }

    /** Receive-only from outside; the machine spends from it itself. */
    private final class FabricatorEnergy extends EnergyStorage {
        FabricatorEnergy() {
            super(ENERGY_CAPACITY, ENERGY_MAX_RECEIVE, 0);
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int received = super.receiveEnergy(toReceive, simulate);
            if (received > 0 && !simulate) {
                setChanged();
            }
            return received;
        }

        boolean spend(int amount) {
            if (amount > energy) {
                return false;
            }
            energy -= amount;
            setChanged();
            return true;
        }

        void load(int stored) {
            energy = Math.max(0, Math.min(capacity, stored));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, grid, registries);
        CompoundTag outputTag = new CompoundTag();
        ContainerHelper.saveAllItems(outputTag, output, registries);
        tag.put("Output", outputTag);
        tag.putInt("Energy", energy.getEnergyStored());
        if (selectedRecipeId != null) {
            tag.putString("SelectedRecipe", selectedRecipeId.toString());
        }
        if (!craftingResult.isEmpty()) {
            tag.put("CraftResult", craftingResult.save(registries));
        }
        if (craftStartTick != NO_CRAFT && level != null) {
            tag.putInt("CraftElapsed", (int) (level.getGameTime() - craftStartTick));
            tag.putInt("CraftDuration", craftDuration);
        } else if (loadedElapsed >= 0) {
            tag.putInt("CraftElapsed", loadedElapsed);
            tag.putInt("CraftDuration", craftDuration);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ContainerHelper.loadAllItems(tag, grid, registries);
        if (tag.contains("Output")) {
            ContainerHelper.loadAllItems(tag.getCompound("Output"), output, registries);
        }
        energy.load(tag.getInt("Energy"));
        selectedRecipeId = tag.contains("SelectedRecipe") ? ResourceLocation.tryParse(tag.getString("SelectedRecipe")) : null;
        craftingResult = tag.contains("CraftResult") ? ItemStack.parse(registries, tag.getCompound("CraftResult")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        craftStartTick = NO_CRAFT;
        loadedElapsed = tag.contains("CraftElapsed") ? tag.getInt("CraftElapsed") : -1;
        craftDuration = tag.contains("CraftDuration") ? tag.getInt("CraftDuration") : FabricatorAnimation.DURATION_TICKS;
    }
}
