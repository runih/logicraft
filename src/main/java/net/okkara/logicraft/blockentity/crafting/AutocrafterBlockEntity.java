package net.okkara.logicraft.blockentity.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.crafting.AutocrafterBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.CraftActivity;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeTransferLogic;
import net.okkara.logicraft.blockentity.redstone.SignalBroadcaster;
import net.okkara.logicraft.item.RedstoneUpgradeItem;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.logistics.CraftTrace;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.menu.AutocrafterMenu;
import net.okkara.logicraft.menu.PersistentCraftingContainer;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A single-purpose, standalone auto-crafter: a bare 3x3 grid (no buffer, no output slot) that
 * keeps reproducing whatever vanilla crafting recipe its grid last matched, exactly the way
 * {@code ImprovedCraftingGridBlockEntity} remembers its pattern ({@link #slotTemplate}). Entirely
 * passive on its own — it never crafts by itself; a craft only ever happens when triggered
 * externally, either by a player's right-click ({@link #tryManualCollect}) or by a Crafting
 * Pipe/module deciding something in the network actually wants its output ({@link #autoCraftTick},
 * driven by {@code PipeTransferLogic#tryCraftOnDemand}). Its one designated {@link
 * Every face of this glass-walled block exposes {@link #networkHandler()} as a capability (see
 * {@code ModCapabilities}), so a pipe attached on any side can feed it raw ingredients or reach
 * its output. A finished result
 * lands in {@link #outputBuffer} — real, extractable network supply, so a Request/Request pipe
 * elsewhere can pull it on its own, the same way it would from any ordinary chest — or, failing
 * that, directly at whatever in the network still wants it or the network's Basic pipe; it never
 * falls any further than that, so it can never end up dropped in the world or stuck in a hopper.
 */
public class AutocrafterBlockEntity extends BlockEntity implements MenuProvider, NetworkCraftable {

    public static final int GRID_SIZE = 9;
    private static final int DROP_INTERVAL_TICKS = 10;

    private final NonNullList<ItemStack> grid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);

    /**
     * Per grid slot, a 1-count copy of the last item type that sat there — never cleared when the
     * real slot empties out. Same role as {@code ImprovedCraftingGridBlockEntity#slotTemplate}: the
     * ghost icon the screen renders over an empty slot, and the only thing a Crafting Pipe/Module is
     * allowed to refill that slot with (see {@link AutocrafterItemHandler#isItemValid}).
     */
    private final NonNullList<ItemStack> slotTemplate = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);

    private final AutocrafterItemHandler itemHandler = new AutocrafterItemHandler(this);

    /**
     * Where a freshly-crafted result actually lands (see {@link #ejectResult}) — a single real,
     * extractable slot, unlike the grid's own capability view, so the item is genuine network
     * supply the instant it's made: discoverable by {@link
     * net.okkara.logicraft.logistics.LogisticsNetwork#aggregatedInventory()} and pullable by any
     * ordinary Request/Request pipe, with no standing "want" needed first.
     */
    private final ItemStackHandler outputBuffer = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    private final AutocrafterNetworkHandler networkHandler = new AutocrafterNetworkHandler(this);
    private final PersistentCraftingContainer craftingView = new PersistentCraftingContainer(() -> { }, 3, 3, grid);

    /**
     * Read-only view over {@link #slotTemplate} rather than the real {@link #grid} — lets {@link
     * #displayedResult()} show what the locked-in pattern is *designed* to produce even when the
     * grid itself is currently short an ingredient, which is the whole point of showing it off for a
     * demo: the recipe should read clearly whether or not the network has gotten around to feeding it yet.
     */
    private final PersistentCraftingContainer templateView = new PersistentCraftingContainer(() -> { }, 3, 3, slotTemplate);
    private final NonNullList<ItemStack> lastDisplayedSnapshot = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private ItemStack cachedDisplayedResult = ItemStack.EMPTY;

    /**
     * {@code level.getGameTime()} at the moment a craft last actually succeeded — {@code -1} if
     * never. Purely a visual cue: {@code AutocrafterRenderer} reads this (synced to the client the
     * same way everything else here is, via {@link #syncToClients}) to play a brief "new item"
     * animation for a few ticks after it changes, rather than driving any real game logic.
     */
    private long lastCraftGameTime = -1;

    /**
     * Nothing crafts, pulls ingredients, or even accepts manual grid edits while this is false —
     * see {@link #tryAutoCraft}, {@link #pendingIngredientNeed}, and {@code AutocrafterGridSlot}.
     * Locking snapshots whatever's physically in the grid into {@link #slotTemplate} (on top of
     * anything already set there by {@link #applyJeiPattern}), then freezes the grid; unlocking
     * just lifts that freeze without touching the template, so the pattern survives a pause.
     */
    private boolean locked;

    /**
     * Where a finished craft goes — see {@link AutocrafterOutputMode}. In {@code COLLECT}, a
     * Crafting Pipe/Module is never allowed to trigger a craft here either — {@link #autoCraftTick}
     * becomes a no-op, so a fully-satisfied grid just sits there ready and waiting. A plain
     * right-click is then the only thing that crafts it, skipping the GUI entirely and handing the
     * result straight to whoever clicked — see {@link AutocrafterBlock#useWithoutItem} and {@link
     * #tryManualCollect}. Shift-right-click always still opens the GUI regardless, since that's the
     * only way to reach the button that changes the mode. In {@code DROP}, {@link #serverTick}
     * crafts by itself and {@link #autoCraftTick} is ignored, so a Crafting Pipe only feeds ingredients.
     */
    private AutocrafterOutputMode outputMode = AutocrafterOutputMode.NETWORK;

    private int dropCooldown;

    /**
     * How many quarter turns, counter-clockwise seen from above, the recipe layout drawn inside the
     * block is turned from its default (top row towards north). Purely visual — the grid slots and
     * the recipe are unaffected — so the layout can be made to read correctly from wherever you
     * stand, however the block was placed. See {@code AutocrafterRenderer}.
     */
    private int layoutTurns;

    private record PlannedOutput(int units, long expiresAt, long producedAtOrder) {
    }

    /** Build orders currently steering this crafter, per originating request; transient and self-expiring. */
    private final Map<BlockPos, PlannedOutput> plannedOutputs = new HashMap<>();

    /** Items made through the network since loading — what build orders count down against. */
    private long producedTotal;

    /** Tracing only, never saved: crafts finished and ingredients consumed since this block loaded. */
    private long craftsDone;
    private final Map<Item, Long> consumedTotal = new LinkedHashMap<>();

    /** Length of the creation animation a manual collect waits out — keep in step with {@code AutocrafterRenderer}'s scan sweep. */
    private static final int COLLECT_ANIMATION_TICKS = 16;
    /** How long a manual collect keeps waiting for requested ingredients to arrive from the network. */
    private static final int COLLECT_REQUEST_TIMEOUT_TICKS = 1200;
    /**
     * Who right-clicked to collect, and what stage it's at; transient, so a reload simply cancels
     * it. While {@link #awaitingItems} the grid is still short and {@link #collectDueTick} is the
     * give-up deadline; afterwards it's the moment the creation animation ends and the result is due.
     */
    @Nullable
    private UUID pendingCollector;
    private boolean awaitingItems;
    private long collectDueTick;

    /**
     * Game time a network- or drop-triggered craft currently animating will actually complete at,
     * or {@code -1} if none is in progress — same idea as {@link #collectDueTick}, but for a craft
     * nobody right-clicked for. Set by {@link #startAutoCraftAnimation}, consumed by {@link
     * #serverTick}; see {@link #finishAutoCraft} for why the grid is only touched once this is due.
     */
    private long pendingAutoCraftDueTick = -1;

    public AutocrafterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUTOCRAFTER.get(), pos, state);
    }

    // ---- Redstone Upgrade: reports what the crafter is doing as a redstone level ----

    public static final int STATE_CRAFTING = 0;
    public static final int STATE_MISSING = 1;
    public static final int STATE_OUTPUT_FULL = 2;
    public static final int STATE_READY = 3;
    public static final int STATE_COUNT = 4;
    public static final int MAX_LEVEL = 15;
    private static final int STATE_CHECK_INTERVAL_TICKS = 4;

    /** The level each state contributes while it is true; the defaults are 1, 2, 4 and 8 so one signal can be read back bit by bit. */
    private final int[] signalLevels = {1, 2, 4, 8};
    /** Bit per state that was true at the last check. */
    private int activeStates;
    private int outputSignal;
    private int stateCheckCooldown;
    private boolean broadcasting;
    /** The channel a blank Signal Key in the key slot is stamped with. */
    private UUID signalId = UUID.randomUUID();

    private final ItemStackHandler upgradeSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof RedstoneUpgradeItem;
        }

        @Override
        protected int getStackLimit(int slot, ItemStack stack) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    private final ItemStackHandler keySlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!(stack.getItem() instanceof SignalKeyItem)) {
                return false;
            }
            UUID channel = SignalLink.get(stack);
            return channel == null || channel.equals(signalId);
        }

        @Override
        protected int getStackLimit(int slot, ItemStack stack) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            stampKey();
            syncToClients();
        }
    };

    private final SignalBroadcaster broadcaster = new SignalBroadcaster(this, () -> signalId, this::stampKey);

    public ItemStackHandler upgradeSlot() {
        return upgradeSlot;
    }

    public ItemStackHandler keySlot() {
        return keySlot;
    }

    public boolean hasRedstoneUpgrade() {
        return upgradeSlot.getStackInSlot(0).getItem() instanceof RedstoneUpgradeItem;
    }

    public int signalLevel(int state) {
        return signalLevels[state];
    }

    public boolean isStateActive(int state) {
        return (activeStates & (1 << state)) != 0;
    }

    /** The level this crafter powers its neighbours with — 0 without the upgrade. */
    public int redstoneOutput() {
        return hasRedstoneUpgrade() ? outputSignal : 0;
    }

    public UUID signalId() {
        return signalId;
    }

    /** Raises or lowers the level {@code state} contributes, within 0-15. */
    public boolean adjustSignalLevel(int state, int delta) {
        if (state < 0 || state >= STATE_COUNT) {
            return false;
        }
        signalLevels[state] = Math.max(0, Math.min(MAX_LEVEL, signalLevels[state] + delta));
        syncToClients();
        return true;
    }

    /** The bitwise OR of the levels of every active state, so with levels like 1/2/4/8 the single signal tells which states are true. */
    public static int combineLevels(int activeMask, int[] levels) {
        int combined = 0;
        for (int state = 0; state < levels.length; state++) {
            if ((activeMask & (1 << state)) != 0) {
                combined |= levels[state];
            }
        }
        return combined & MAX_LEVEL;
    }

    private void stampKey() {
        ItemStack stack = keySlot.getStackInSlot(0);
        if (!stack.isEmpty()) {
            SignalLink.stamp(stack, signalId);
        }
    }

    private boolean isCrafting() {
        return pendingAutoCraftDueTick >= 0 || (pendingCollector != null && !awaitingItems);
    }

    private int computeActiveStates() {
        boolean crafting = isCrafting();
        boolean missing = locked && !missingIngredients().isEmpty();
        boolean full = !outputBuffer.getStackInSlot(0).isEmpty();
        boolean ready = locked && !crafting && !missing && !full && !matchCurrentGrid().isEmpty();
        return (crafting ? 1 << STATE_CRAFTING : 0) | (missing ? 1 << STATE_MISSING : 0)
                | (full ? 1 << STATE_OUTPUT_FULL : 0) | (ready ? 1 << STATE_READY : 0);
    }

    /** Server tick: refreshes the state bits, powers the neighbours and sends the level down the key's channel. */
    public void tickRedstone() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        if (!hasRedstoneUpgrade()) {
            if (broadcasting || outputSignal != 0 || activeStates != 0) {
                stopRedstone();
            }
            return;
        }
        if (--stateCheckCooldown <= 0) {
            stateCheckCooldown = STATE_CHECK_INTERVAL_TICKS;
            int states = computeActiveStates();
            if (states != activeStates) {
                activeStates = states;
                syncToClients();
            }
        }
        int signal = combineLevels(activeStates, signalLevels);
        if (signal != outputSignal) {
            outputSignal = signal;
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            syncToClients();
        }
        if (keySlot.getStackInSlot(0).isEmpty()) {
            if (broadcasting) {
                broadcaster.release();
                broadcasting = false;
            }
            return;
        }
        broadcasting = true;
        broadcaster.setColor(SignalKeyItem.colorOf(keySlot.getStackInSlot(0)));
        broadcaster.update(signal);
    }

    /** Goes quiet: the upgrade was removed or the block is being broken. */
    public void stopRedstone() {
        broadcaster.release();
        broadcasting = false;
        activeStates = 0;
        if (outputSignal != 0 && level != null) {
            outputSignal = 0;
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
        outputSignal = 0;
        syncToClients();
    }

    /** Everything the Redstone Upgrade holds, for dropping when the block is broken. */
    public List<ItemStack> upgradeContents() {
        return List.of(upgradeSlot.getStackInSlot(0), keySlot.getStackInSlot(0));
    }

    public NonNullList<ItemStack> grid() {
        return grid;
    }

    public NonNullList<ItemStack> slotTemplate() {
        return slotTemplate;
    }

    /** The grid's own insert-only view — used internally by {@link #networkHandler()}, and by nothing else. */
    IItemHandler itemHandler() {
        return itemHandler;
    }

    /** @see #outputBuffer */
    ItemStackHandler outputBuffer() {
        return outputBuffer;
    }

    /** Whatever's currently parked in {@link #outputBuffer} — exposed publicly only so {@code AutocrafterBlock#onRemove} can drop it like the grid. */
    public ItemStack outputStack() {
        return outputBuffer.getStackInSlot(0);
    }

    /** @see #layoutTurns */
    public int layoutTurns() {
        return layoutTurns;
    }

    public void setLayoutTurns(int turns) {
        int normalized = Math.floorMod(turns, 4);
        if (normalized != layoutTurns) {
            layoutTurns = normalized;
            syncToClients();
        }
    }

    public void rotateLayout() {
        setLayoutTurns(layoutTurns + 1);
    }

    /**
     * The sides a pipe currently reaches this block from: the neighbour is a pipe whose arm towards
     * us is drawn. Readable on the client too, since it only looks at blockstates — the renderer
     * uses it to dress each connection, and the delivery checks below use it to find the network.
     */
    public List<Direction> linkedPipeSides() {
        if (level == null) {
            return List.of();
        }
        List<Direction> sides = new ArrayList<>(2);
        for (Direction dir : Direction.values()) {
            BlockState neighbour = level.getBlockState(worldPosition.relative(dir));
            if (neighbour.getBlock() instanceof PipeBlock && neighbour.getValue(PipeBlock.propertyFor(dir.getOpposite()))) {
                sides.add(dir);
            }
        }
        return sides;
    }

    // ---- Client-only render bookkeeping; never saved, never read by game logic ----

    private float shownTurns = Float.NaN;
    private float shownTurnsTime;

    /**
     * {@link #layoutTurns} as the renderer should draw it right now: eases forward (counter-clockwise)
     * towards the real value over a few ticks instead of snapping, so rotating from the GUI plays as a
     * smooth turn. {@code time} is the client's game time plus partial tick.
     */
    public float animatedLayoutTurns(float time) {
        if (Float.isNaN(shownTurns)) {
            shownTurns = layoutTurns;
        } else {
            float remaining = Math.floorMod(Math.round((layoutTurns - shownTurns) * 1024F), 4096) / 1024F;
            float dt = Math.max(0F, Math.min(time - shownTurnsTime, 4F));
            shownTurns += remaining * (1F - (float) Math.exp(-dt * 0.45F));
            if (remaining < 0.003F) {
                shownTurns = layoutTurns;
            }
        }
        shownTurnsTime = time;
        return shownTurns;
    }

    /** @see #lastCraftGameTime */
    public long lastCraftGameTime() {
        return lastCraftGameTime;
    }

    /** The capability view registered in {@code ModCapabilities}, exposed on every face. */
    public IItemHandler networkHandler() {
        return networkHandler;
    }

    /** Called whenever the grid changes, whether from the player's own menu or a pipe inserting through {@link #itemHandler()}. */
    public void onGridChanged() {
        refreshSlotTemplate();
        syncToClients();
    }

    /**
     * The item the current locked-in pattern ({@link #slotTemplate}) would produce, for the
     * renderer to show floating inside the block — recomputed only when the template has actually
     * changed since the last call, since this scans every registered crafting recipe and gets read
     * every render frame. Empty if the pattern isn't (yet) a complete, valid recipe.
     */
    @Override
    public ItemStack displayedResult() {
        if (level == null) {
            return cachedDisplayedResult;
        }
        boolean changed = false;
        for (int i = 0; i < GRID_SIZE; i++) {
            if (!ItemStack.matches(slotTemplate.get(i), lastDisplayedSnapshot.get(i))) {
                changed = true;
                break;
            }
        }
        if (!changed) {
            return cachedDisplayedResult;
        }
        for (int i = 0; i < GRID_SIZE; i++) {
            lastDisplayedSnapshot.set(i, slotTemplate.get(i).copy());
        }
        Optional<RecipeHolder<CraftingRecipe>> match =
                level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, templateView.asCraftInput(), level);
        cachedDisplayedResult = match.map(holder -> holder.value().assemble(templateView.asCraftInput(), level.registryAccess())).orElse(ItemStack.EMPTY);
        return cachedDisplayedResult;
    }

    public boolean isLocked() {
        return locked;
    }

    public AutocrafterOutputMode outputMode() {
        return outputMode;
    }

    public void cycleOutputMode() {
        this.outputMode = outputMode.next();
        syncToClients();
    }

    /** Only "locking" actually snapshots the grid; unlocking is a plain flip, see the field's own doc. */
    public void setLocked(boolean locked) {
        if (locked) {
            refreshSlotTemplate();
        }
        this.locked = locked;
        syncToClients();
    }

    /**
     * Wipes the grid back to empty and forgets the pattern entirely, unlocking in the process —
     * the "start over" action, distinct from a plain unlock which keeps the template so the player
     * can tweak one ingredient and relock. Real items go back to {@code player} where there's room,
     * otherwise drop at this block's position exactly like breaking it would.
     */
    public void resetGrid(ServerPlayer player) {
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = grid.get(i);
            if (!stack.isEmpty()) {
                ItemStack leftover = player.getInventory().add(stack.copy()) ? ItemStack.EMPTY : stack;
                if (!leftover.isEmpty() && level != null) {
                    Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, leftover);
                }
                grid.set(i, ItemStack.EMPTY);
            }
            slotTemplate.set(i, ItemStack.EMPTY);
        }
        locked = false;
        syncToClients();
    }

    /**
     * Sets {@link #slotTemplate} straight from a recipe's own ingredients, independent of whether
     * the player actually owns any of them — this is what lets JEI's recipe-transfer button define
     * this block's pattern from scratch. A shaped recipe is anchored top-left in the 3x3 grid, same
     * convention the vanilla recipe book's own ghost preview uses; a shapeless recipe just fills
     * slots in reading order, since it has no fixed shape to place by. Does nothing while locked.
     */
    public void applyJeiPattern(CraftingRecipe recipe) {
        if (locked) {
            return;
        }
        Map<Integer, Ingredient> slotIngredients = slotIngredientsFor(recipe);
        for (int i = 0; i < GRID_SIZE; i++) {
            Ingredient ingredient = slotIngredients.get(i);
            if (ingredient == null || ingredient.isEmpty()) {
                slotTemplate.set(i, ItemStack.EMPTY);
                continue;
            }
            ItemStack[] options = ingredient.getItems();
            slotTemplate.set(i, options.length == 0 ? ItemStack.EMPTY : options[0].copyWithCount(1));
        }
        syncToClients();
    }

    /**
     * Every item that can stand in for {@code slot}'s remembered item without changing which recipe
     * the pattern makes (any glass pane for a pane slot, say), the current one first. Empty unless there
     * is a real choice. Works on either side, since both know the recipes.
     */
    public List<ItemStack> alternativesFor(int slot) {
        ItemStack current = slotTemplate.get(slot);
        if (level == null || slot < 0 || slot >= GRID_SIZE || current.isEmpty()) {
            return List.of();
        }
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, templateView.asCraftInput(), level);
        if (match.isEmpty()) {
            return List.of();
        }
        List<ItemStack> result = new ArrayList<>();
        result.add(current.copyWithCount(1));
        try {
            for (Ingredient ingredient : match.get().value().getIngredients()) {
                if (!ingredient.test(current)) {
                    continue;
                }
                for (ItemStack option : ingredient.getItems()) {
                    ItemStack candidate = option.copyWithCount(1);
                    if (result.stream().anyMatch(known -> ItemStack.isSameItemSameComponents(known, candidate))) {
                        continue;
                    }
                    slotTemplate.set(slot, candidate);
                    Optional<RecipeHolder<CraftingRecipe>> still = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, templateView.asCraftInput(), level);
                    if (still.isPresent() && still.get().id().equals(match.get().id())) {
                        result.add(candidate);
                    }
                }
            }
        } finally {
            slotTemplate.set(slot, current);
        }
        return result.size() > 1 ? result : List.of();
    }

    /** Swaps the remembered item of an empty {@code slot} for one of its {@link #alternativesFor}; returns whether it was one. */
    public boolean chooseAlternative(int slot, ItemStack choice) {
        if (slot < 0 || slot >= GRID_SIZE || !grid.get(slot).isEmpty()) {
            return false;
        }
        for (ItemStack option : alternativesFor(slot)) {
            if (ItemStack.isSameItemSameComponents(option, choice)) {
                slotTemplate.set(slot, option.copyWithCount(1));
                syncToClients();
                return true;
            }
        }
        return false;
    }

    public static Map<Integer, Ingredient> slotIngredientsFor(CraftingRecipe recipe) {
        Map<Integer, Ingredient> map = new LinkedHashMap<>();
        if (recipe instanceof ShapedRecipe shaped) {
            int width = shaped.getWidth();
            NonNullList<Ingredient> ingredients = shaped.getIngredients();
            for (int i = 0; i < ingredients.size(); i++) {
                Ingredient ingredient = ingredients.get(i);
                int col = i % width;
                int row = i / width;
                if (!ingredient.isEmpty() && col < 3 && row < 3) {
                    map.put(row * 3 + col, ingredient);
                }
            }
        } else {
            int slot = 0;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (!ingredient.isEmpty() && slot < GRID_SIZE) {
                    map.put(slot, ingredient);
                }
                slot++;
            }
        }
        return map;
    }

    private void refreshSlotTemplate() {
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = grid.get(i);
            if (!stack.isEmpty()) {
                slotTemplate.set(i, stack.copyWithCount(1));
            }
        }
    }

    @Override
    public boolean isIdleAndEmpty() {
        return slotTemplate.stream().allMatch(ItemStack::isEmpty)
                && grid.stream().allMatch(ItemStack::isEmpty)
                && outputBuffer.getStackInSlot(0).isEmpty();
    }

    /**
     * The grid is meant to sit empty until something actually wants what it makes: only while a
     * request is steering it (see {@link #plannedOutput}) does it ask the network for anything, and
     * then for every missing slot at once.
     */
    @Override
    public boolean usesPipeBuffer() {
        return true;
    }

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        if (level == null || plannedOutput(level.getGameTime()) <= 0) {
            return Map.of();
        }
        return missingIngredients();
    }

    /** Every item the locked pattern still lacks in the grid, one per empty slot, whether or not anything's asking for it. */
    private Map<Item, Integer> missingIngredients() {
        if (!locked) {
            return Map.of();
        }
        refreshSlotTemplate();
        Map<Item, Integer> need = new LinkedHashMap<>();
        for (int i = 0; i < GRID_SIZE; i++) {
            if (grid.get(i).isEmpty() && !slotTemplate.get(i).isEmpty()) {
                need.merge(slotTemplate.get(i).getItem(), 1, Integer::sum);
            }
        }
        return need;
    }

    @Override
    public CraftActivity craftActivity() {
        if (isCrafting()) {
            return CraftActivity.WORKING;
        }
        return locked && !missingIngredients().isEmpty() ? CraftActivity.WAITING_INGREDIENTS : CraftActivity.IDLE;
    }

    @Override
    public void setPlannedOutput(BlockPos source, int units, long expiresAtGameTime) {
        if (units <= 0) {
            plannedOutputs.remove(source);
        } else {
            plannedOutputs.put(source, new PlannedOutput(units, expiresAtGameTime, producedTotal));
        }
    }

    @Override
    public void clearPlannedOutputs() {
        plannedOutputs.clear();
    }

    @Override
    public int plannedOutput(long gameTime) {
        plannedOutputs.values().removeIf(order -> order.expiresAt() <= gameTime);
        int largest = 0;
        for (PlannedOutput order : plannedOutputs.values()) {
            largest = Math.max(largest, order.units() - (int) Math.min(Integer.MAX_VALUE, producedTotal - order.producedAtOrder()));
        }
        return largest;
    }

    @Override
    public Map<Item, Integer> recipeIngredients() {
        if (!locked) {
            return Map.of();
        }
        Map<Item, Integer> recipe = new LinkedHashMap<>();
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack template = slotTemplate.get(i);
            if (!template.isEmpty() && !isCatalyst(i)) {
                recipe.merge(template.getItem(), 1, Integer::sum);
            }
        }
        return recipe;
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

    /** Only in Network mode does a finished result land where the rest of the network can draw on it. */
    @Override
    public boolean suppliesNetwork() {
        return outputMode == AutocrafterOutputMode.NETWORK;
    }

    @Override
    public IItemHandler outputInventory() {
        return outputBuffer;
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return itemHandler;
    }

    @Override
    public List<ItemStack> displayedIngredients() {
        List<ItemStack> ingredients = new ArrayList<>();
        for (ItemStack template : slotTemplate) {
            if (!template.isEmpty() && ingredients.stream().noneMatch(existing -> ItemStack.isSameItemSameComponents(existing, template))) {
                ingredients.add(template.copyWithCount(1));
            }
        }
        return ingredients;
    }

    @Override
    public void autoCraftTick() {
        if (outputMode == AutocrafterOutputMode.NETWORK) {
            tryAutoCraft();
        }
    }

    /** Only does anything in {@code DROP} mode: starts the creation animation by itself every {@value #DROP_INTERVAL_TICKS} ticks; the craft itself happens when it finishes ({@link #finishAutoCraft}). */
    public void serverTick() {
        if (pendingCollector != null && level instanceof ServerLevel pendingLevel) {
            if (awaitingItems) {
                tickManualRequest(pendingLevel);
            } else if (pendingLevel.getGameTime() >= collectDueTick) {
                finishManualCollect(pendingLevel);
            }
        }
        if (level instanceof ServerLevel serverLevel && pendingAutoCraftDueTick >= 0) {
            if (serverLevel.getGameTime() >= pendingAutoCraftDueTick) {
                finishAutoCraft(serverLevel);
            }
            return;
        }
        if (outputMode != AutocrafterOutputMode.DROP || !locked || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (--dropCooldown > 0) {
            return;
        }
        dropCooldown = DROP_INTERVAL_TICKS;
        if (matchCurrentGrid().isEmpty()) {
            return;
        }
        startAutoCraftAnimation(serverLevel);
    }

    /**
     * Hands the result to an inventory directly below (a hopper, chest, ...) if there is one;
     * whatever it can't take — or everything, with nothing there — is spawned just under the block
     * with no initial velocity, so it simply falls out.
     */
    private void dropBelow(ServerLevel serverLevel, ItemStack result) {
        BlockPos below = worldPosition.below();
        IItemHandler target = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, below, Direction.UP);
        if (target != null) {
            result = ItemHandlerHelper.insertItem(target, result, false);
            if (result.isEmpty()) {
                return;
            }
        }
        ItemEntity entity = new ItemEntity(serverLevel, worldPosition.getX() + 0.5, worldPosition.getY() - 0.3, worldPosition.getZ() + 0.5, result);
        entity.setDeltaMovement(0, 0, 0);
        entity.setDefaultPickUpDelay();
        serverLevel.addFreshEntity(entity);
    }

    /**
     * Only ever reached externally (see {@link #autoCraftTick}) — this block never calls it on its
     * own. Checked *before* starting the animation: the output buffer is where a result normally
     * lands (see {@link #ejectResult}) and almost always has room, but if it's backed up — the
     * previous result hasn't been collected yet — this also checks whether the network itself
     * currently has anywhere else willing to take the whole result (a Request/Request pipe's
     * outstanding want, or a Basic pipe). If neither does, the craft is held off entirely rather
     * than starting an animation for a result that would have nowhere to go once it finished — this
     * block never drops anything into a hopper or the world on its own. A no-op while a previous
     * auto-craft is still animating, so repeated calls (this runs inside {@code
     * PipeTransferLogic#tryCraftOnDemand}'s own loop) don't restart or stack the wait.
     */
    private void tryAutoCraft() {
        if (!locked || pendingAutoCraftDueTick >= 0 || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ItemStack result = matchCurrentGrid();
        if (result.isEmpty()) {
            CraftTrace.logOnChange(worldPosition, "nomatch:" + CraftTrace.describe(stagedIngredients()),
                    "autocrafter {} asked to craft but the grid is incomplete or matches no recipe (grid holds {}, still missing {})",
                    worldPosition, CraftTrace.describe(stagedIngredients()), CraftTrace.describe(missingIngredients()));
            return;
        }
        if (!outputBuffer.insertItem(0, result, true).isEmpty() && !hasNetworkRoomFor(serverLevel, result)) {
            CraftTrace.logOnChange(worldPosition, "noroom:" + CraftTrace.describe(result),
                    "autocrafter {} holds off crafting {}: output buffer is full ({}) and nothing in the network will take the result",
                    worldPosition, CraftTrace.describe(result), CraftTrace.describe(outputBuffer.getStackInSlot(0)));
            return;
        }
        startAutoCraftAnimation(serverLevel);
    }

    /** Starts the creation animation for a network- or drop-triggered craft; the craft itself happens when it finishes ({@link #finishAutoCraft}). */
    private void startAutoCraftAnimation(ServerLevel serverLevel) {
        pendingAutoCraftDueTick = serverLevel.getGameTime() + COLLECT_ANIMATION_TICKS;
        lastCraftGameTime = serverLevel.getGameTime();
        CraftTrace.resetState(worldPosition);
        CraftTrace.log("autocrafter {} starts a craft ({} mode), finishes at tick {}; plannedOutput={}, grid {}",
                worldPosition, outputMode, pendingAutoCraftDueTick, plannedOutput(serverLevel.getGameTime()), CraftTrace.describe(stagedIngredients()));
        syncToClients();
    }

    /**
     * Re-checks the grid and, for Network mode, the delivery room — both may have changed during
     * the wait — then crafts and sends the result on its way: dropped below in {@code DROP} mode,
     * or through {@link #ejectResult} otherwise. A no-op, quietly abandoning the animation, if
     * either check now fails; the next {@link #tryAutoCraft}/{@link #serverTick} call starts a
     * fresh one once conditions are right again.
     */
    private void finishAutoCraft(ServerLevel serverLevel) {
        pendingAutoCraftDueTick = -1;
        ItemStack result = matchCurrentGrid();
        if (result.isEmpty()) {
            CraftTrace.log("autocrafter {} abandoned its craft: the grid no longer matches a recipe (grid holds {})", worldPosition, CraftTrace.describe(stagedIngredients()));
            return;
        }
        if (outputMode == AutocrafterOutputMode.DROP) {
            traceCraft("drop", consumeGrid(), result);
            dropBelow(serverLevel, result);
            syncToClients();
            return;
        }
        if (!outputBuffer.insertItem(0, result, true).isEmpty() && !hasNetworkRoomFor(serverLevel, result)) {
            CraftTrace.log("autocrafter {} abandoned its craft of {}: output buffer full and no room in the network any more", worldPosition, CraftTrace.describe(result));
            return;
        }
        traceCraft("network", consumeGrid(), result);
        producedTotal += result.getCount();
        ejectResult(serverLevel, result);
        syncToClients();
    }

    /** @see #tryAutoCraft */
    private boolean hasNetworkRoomFor(ServerLevel serverLevel, ItemStack result) {
        for (Direction face : linkedPipeSides()) {
            BlockPos neighborPos = worldPosition.relative(face);
            LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(neighborPos);
            if (network != null && PipeTransferLogic.canDeliverCrafted(neighborPos, network, result)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The manual counterpart to {@link #tryAutoCraft}, triggered by a plain right-click while
     * the output mode is {@code COLLECT} (see {@link AutocrafterBlock#useWithoutItem}): crafts once
     * if the locked pattern is fully satisfied, and hands the result straight to {@code player}
     * instead of running it through {@link #ejectResult} — the whole point is to skip needing a
     * pipe or a hopper underneath at all.
     */
    public void tryManualCollect(ServerPlayer player) {
        if (pendingCollector != null || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // Anything already finished and waiting in the done buffer comes first.
        ItemStack done = outputBuffer.getStackInSlot(0);
        if (!done.isEmpty()) {
            hand(serverLevel, player, outputBuffer.extractItem(0, done.getCount(), false), 1.1);
            return;
        }
        if (!locked) {
            return;
        }
        if (!matchCurrentGrid().isEmpty()) {
            pendingCollector = player.getUUID();
            startCollectAnimation(serverLevel);
            return;
        }
        if (missingIngredients().isEmpty()) {
            // Nothing missing — the pattern just doesn't make anything.
            return;
        }
        // Short of ingredients: only an attached Crafting pipe/module can fetch them (see
        // PipeTransferLogic#keepGridStocked); this just leaves your click waiting on it.
        if (!hasCraftingPipe(serverLevel)) {
            player.displayClientMessage(Component.translatable("message.logicraft.autocrafter.no_crafter"), true);
            return;
        }
        pendingCollector = player.getUUID();
        awaitingItems = true;
        collectDueTick = serverLevel.getGameTime() + COLLECT_REQUEST_TIMEOUT_TICKS;
        player.displayClientMessage(Component.translatable("message.logicraft.autocrafter.requesting"), true);
    }

    private void hand(ServerLevel serverLevel, @Nullable ServerPlayer player, ItemStack stack, double dropHeight) {
        if (player == null || player.level() != serverLevel || !player.getInventory().add(stack)) {
            Containers.dropItemStack(serverLevel, worldPosition.getX() + 0.5, worldPosition.getY() + dropHeight, worldPosition.getZ() + 0.5, stack);
        }
    }

    /** Whether a Crafting pipe, or a Modular pipe with a Crafting module, sits on any side and is driving this block. */
    private boolean hasCraftingPipe(ServerLevel serverLevel) {
        for (Direction dir : Direction.values()) {
            if (serverLevel.getBlockEntity(worldPosition.relative(dir)) instanceof PipeBlockEntity pipe && pipe.networkCraftable() == this) {
                return true;
            }
        }
        return false;
    }

    /** Starts the creation animation; the craft itself happens when it finishes ({@link #finishManualCollect}). */
    private void startCollectAnimation(ServerLevel serverLevel) {
        awaitingItems = false;
        collectDueTick = serverLevel.getGameTime() + COLLECT_ANIMATION_TICKS;
        lastCraftGameTime = serverLevel.getGameTime();
        syncToClients();
    }

    /** Waits on the Crafting pipe/module to bring in what's missing; starts the creation animation once the grid is complete, or gives up on timeout. */
    private void tickManualRequest(ServerLevel serverLevel) {
        if (!locked) {
            cancelCollect(serverLevel, null);
        } else if (!matchCurrentGrid().isEmpty()) {
            startCollectAnimation(serverLevel);
        } else if (serverLevel.getGameTime() >= collectDueTick) {
            cancelCollect(serverLevel, Component.translatable("message.logicraft.autocrafter.unavailable"));
        }
    }

    /**
     * In Collect and Drop mode nothing on the network ever "wants" the result, so the pipe keeps
     * the grid stocked regardless: ready and waiting for a right-click, or feeding its own timer.
     * Network mode stays empty until something requests the result.
     */
    @Override
    public boolean keepsGridStocked() {
        return locked && (outputMode == AutocrafterOutputMode.COLLECT || outputMode == AutocrafterOutputMode.DROP);
    }

    /** Extractable view of the grid's ingredients; catalysts (never consumed) are left out so they stay put. */
    private final IItemHandler returnView = new IItemHandler() {
        @Override
        public int getSlots() {
            return GRID_SIZE;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return isCatalyst(slot) ? ItemStack.EMPTY : grid.get(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack stack = grid.get(slot);
            if (stack.isEmpty() || isCatalyst(slot) || amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack out = stack.copyWithCount(Math.min(amount, stack.getCount()));
            if (!simulate) {
                stack.shrink(out.getCount());
                if (stack.isEmpty()) {
                    grid.set(slot, ItemStack.EMPTY);
                }
                onGridChanged();
            }
            return out;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    };

    /** Only a locked grid in Network mode: a hand-filled, unlocked grid is the player's own, and Collect/Drop keep theirs stocked on purpose. */
    @Override
    @Nullable
    public IItemHandler returnableIngredients() {
        return locked && !keepsGridStocked() ? returnView : null;
    }

    /** Unlike the automatic return, a manual reset also empties a grid that Collect/Drop mode keeps stocked (it refills on its own). */
    @Override
    @Nullable
    public IItemHandler resettableIngredients() {
        return locked ? returnView : null;
    }

    @Override
    public void failManualRequest(Component message) {
        if (awaitingItems && level instanceof ServerLevel serverLevel) {
            cancelCollect(serverLevel, message);
        }
    }

    private void cancelCollect(ServerLevel serverLevel, @Nullable Component message) {
        CraftTrace.log("autocrafter {}: manual collect cancelled ({})", worldPosition, message == null ? "grid unlocked" : message.getString());
        UUID collector = pendingCollector;
        pendingCollector = null;
        awaitingItems = false;
        if (message != null && collector != null) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(collector);
            if (player != null) {
                player.displayClientMessage(message, true);
            }
        }
    }

    /** Second half of {@link #tryManualCollect}: re-checks the grid (it may have changed meanwhile), then crafts and hands over the result. */
    private void finishManualCollect(ServerLevel serverLevel) {
        UUID collector = pendingCollector;
        pendingCollector = null;
        if (!locked) {
            return;
        }
        ItemStack result = matchCurrentGrid();
        if (result.isEmpty()) {
            return;
        }
        traceCraft("manual collect", consumeGrid(), result);
        syncToClients();
        hand(serverLevel, serverLevel.getServer().getPlayerList().getPlayer(collector), result, 1.1);
    }

    /**
     * Refreshes the template, confirms every slot the locked pattern needs is actually present, and
     * returns the assembled result if a recipe matches — {@link ItemStack#EMPTY} the moment any of
     * that fails. Never mutates the grid itself; {@link #consumeGrid} does that separately, only
     * once the caller has decided the craft is actually going ahead.
     */
    private ItemStack matchCurrentGrid() {
        refreshSlotTemplate();
        // Belt-and-suspenders on top of the recipe match below: bail the moment any slot the locked
        // pattern actually needs is still empty, rather than relying solely on vanilla's own
        // match-or-nothing recipe lookup to notice a partial grid.
        for (int i = 0; i < GRID_SIZE; i++) {
            if (!slotTemplate.get(i).isEmpty() && grid.get(i).isEmpty()) {
                return ItemStack.EMPTY;
            }
        }
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, craftingView.asCraftInput(), level);
        return match.map(holder -> holder.value().assemble(craftingView.asCraftInput(), level.registryAccess())).orElse(ItemStack.EMPTY);
    }

    private List<ItemStack> catalystKey = List.of();
    private boolean[] catalystSlots = new boolean[GRID_SIZE];

    /**
     * Whether the item in {@code slot} stays put when the pattern is crafted — a tool or wand (e.g.
     * a MineColonies builder's wand) that the recipe itself hands back, so it is present but never
     * consumed, slot for slot until the whole grid is unlocked (see the class doc on {@link #locked}).
     * A damageable item the recipe does not hand back, like the bow in a Dispenser, is an ordinary
     * ingredient. Without a matching recipe to ask, any damageable item counts as a catalyst.
     */
    private boolean isCatalyst(int slot) {
        if (!sameTemplate(catalystKey)) {
            catalystKey = slotTemplate.stream().map(ItemStack::copy).toList();
            catalystSlots = computeCatalystSlots();
        }
        return catalystSlots[slot];
    }

    private boolean sameTemplate(List<ItemStack> key) {
        if (key.size() != GRID_SIZE) {
            return false;
        }
        for (int i = 0; i < GRID_SIZE; i++) {
            if (!ItemStack.isSameItemSameComponents(key.get(i), slotTemplate.get(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean[] computeCatalystSlots() {
        boolean[] result = new boolean[GRID_SIZE];
        CraftingInput input = CraftingInput.of(3, 3, slotTemplate);
        Optional<RecipeHolder<CraftingRecipe>> match = level == null ? Optional.empty()
                : level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        List<ItemStack> remaining = match.map(holder -> (List<ItemStack>) holder.value().getRemainingItems(input)).orElse(null);
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack template = slotTemplate.get(i);
            if (template.isEmpty() || !template.isDamageableItem()) {
                continue;
            }
            result[i] = remaining == null || !remaining.get(i).isEmpty();
        }
        return result;
    }

    /** Removes one of each consumed ingredient and returns what was taken, for tracing and the lifetime totals. */
    private Map<Item, Integer> consumeGrid() {
        Map<Item, Integer> consumed = new LinkedHashMap<>();
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = grid.get(i);
            if (!stack.isEmpty() && !isCatalyst(i)) {
                consumed.merge(stack.getItem(), 1, Integer::sum);
                consumedTotal.merge(stack.getItem(), 1L, Long::sum);
                stack.shrink(1);
                if (stack.isEmpty()) {
                    grid.set(i, ItemStack.EMPTY);
                }
            }
        }
        craftsDone++;
        return consumed;
    }

    /** One line per finished craft: what went in, what came out, and the lifetime totals so over-consumption stands out. */
    private void traceCraft(String via, Map<Item, Integer> consumed, ItemStack result) {
        if (!CraftTrace.enabled()) {
            return;
        }
        Map<Item, Integer> expected = recipeIngredients();
        if (!expected.isEmpty() && !expected.equals(consumed)) {
            CraftTrace.warn("autocrafter {}: consumed {} but its pattern calls for {}", worldPosition, CraftTrace.describe(consumed), CraftTrace.describe(expected));
        }
        Map<Item, Integer> totals = new LinkedHashMap<>();
        consumedTotal.forEach((item, count) -> totals.put(item, (int) Math.min(Integer.MAX_VALUE, count)));
        CraftTrace.log("autocrafter {} crafted {} ({}): consumed {}; left in grid {}; craft #{} since load, lifetime consumed {}",
                worldPosition, CraftTrace.describe(result), via, CraftTrace.describe(consumed), CraftTrace.describe(stagedIngredients()),
                craftsDone, CraftTrace.describe(totals));
    }

    /**
     * Parks the freshly-assembled stack in {@link #outputBuffer} first — real, extractable network
     * supply the moment it lands there, exactly like a chest a Provider pipe is attached to, so a
     * Request/Request pipe elsewhere can pull it on its own with no explicit want registered up
     * front; this is the normal case and almost always has room. Only when the buffer itself is
     * backed up (the previous result hasn't been collected yet) does this fall back to the pipe
     * network's own active delivery — a Request/Request pipe's outstanding want, or the network's
     * Basic pipe. Nothing falls any further than that: {@link #tryAutoCraft}'s own pre-check
     * already confirmed one of these two has room before any ingredient was consumed, so this never
     * needs — and never has — a hopper-below or world-drop fallback.
     */
    private void ejectResult(ServerLevel serverLevel, ItemStack result) {
        int total = result.getCount();
        result = outputBuffer.insertItem(0, result, false);
        if (result.isEmpty()) {
            CraftTrace.log("autocrafter {}: {}x result parked in the output buffer (now {})", worldPosition, total, CraftTrace.describe(outputBuffer.getStackInSlot(0)));
            return;
        }
        for (Direction face : linkedPipeSides()) {
            BlockPos neighborPos = worldPosition.relative(face);
            LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(neighborPos);
            if (network != null && PipeTransferLogic.tryDeliverCrafted(neighborPos, network, result).isEmpty()) {
                CraftTrace.log("autocrafter {}: output buffer full, delivered {} through the pipe at {}", worldPosition, CraftTrace.describe(result), neighborPos);
                return;
            }
        }
        CraftTrace.warn("autocrafter {}: {} was crafted and its ingredients consumed, but it could be neither buffered nor delivered — the result is lost",
                worldPosition, CraftTrace.describe(result));
    }

    /** Pushes the grid to every client tracking this block, not just a viewer with the screen open. */
    public void syncToClients() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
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
        CompoundTag templateTag = new CompoundTag();
        ContainerHelper.saveAllItems(templateTag, slotTemplate, registries);
        tag.put("SlotTemplate", templateTag);
        tag.put("OutputBuffer", outputBuffer.serializeNBT(registries));
        tag.putLong("LastCraftGameTime", lastCraftGameTime);
        tag.putBoolean("Locked", locked);
        tag.putInt("LayoutTurns", layoutTurns);
        tag.putInt("OutputMode", outputMode.ordinal());
        tag.put("UpgradeSlot", upgradeSlot.serializeNBT(registries));
        tag.put("KeySlot", keySlot.serializeNBT(registries));
        tag.putIntArray("SignalLevels", signalLevels);
        tag.putInt("ActiveStates", activeStates);
        tag.putInt("OutputSignal", outputSignal);
        tag.putUUID("SignalId", signalId);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // ContainerHelper.loadAllItems only overwrites slots actually present in the saved "Items"
        // list — a slot that's become empty since the last sync is simply absent from that list, so
        // without clearing first, a slot that used to hold something (e.g. right after Reset) would
        // never actually go empty on a client that already had the old item loaded.
        for (int i = 0; i < GRID_SIZE; i++) {
            grid.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, grid, registries);
        for (int i = 0; i < GRID_SIZE; i++) {
            slotTemplate.set(i, ItemStack.EMPTY);
        }
        if (tag.contains("SlotTemplate")) {
            ContainerHelper.loadAllItems(tag.getCompound("SlotTemplate"), slotTemplate, registries);
        }
        if (tag.contains("OutputBuffer")) {
            outputBuffer.deserializeNBT(registries, tag.getCompound("OutputBuffer"));
        }
        lastCraftGameTime = tag.contains("LastCraftGameTime") ? tag.getLong("LastCraftGameTime") : -1;
        locked = tag.getBoolean("Locked");
        layoutTurns = Math.floorMod(tag.getInt("LayoutTurns"), 4);
        if (tag.contains("OutputMode")) {
            outputMode = AutocrafterOutputMode.byOrdinal(tag.getInt("OutputMode"));
        } else {
            outputMode = tag.getBoolean("CollectOnRightClick") ? AutocrafterOutputMode.COLLECT : AutocrafterOutputMode.NETWORK;
        }
        upgradeSlot.setStackInSlot(0, ItemStack.EMPTY);
        keySlot.setStackInSlot(0, ItemStack.EMPTY);
        if (tag.contains("UpgradeSlot")) {
            upgradeSlot.deserializeNBT(registries, tag.getCompound("UpgradeSlot"));
        }
        if (tag.contains("KeySlot")) {
            keySlot.deserializeNBT(registries, tag.getCompound("KeySlot"));
        }
        int[] savedLevels = tag.getIntArray("SignalLevels");
        for (int i = 0; i < STATE_COUNT && i < savedLevels.length; i++) {
            signalLevels[i] = Math.max(0, Math.min(MAX_LEVEL, savedLevels[i]));
        }
        activeStates = tag.getInt("ActiveStates");
        outputSignal = tag.getInt("OutputSignal");
        if (tag.hasUUID("SignalId")) {
            signalId = tag.getUUID("SignalId");
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.autocrafter");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new AutocrafterMenu(containerId, playerInventory, this);
    }
}
