package net.okkara.logicraft.blockentity.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.block.crafting.ImprovedCraftingGridBlock;
import net.okkara.logicraft.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logicraft.item.LinkAccess;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.RemoteLinkTarget;
import net.okkara.logicraft.item.memory.RecipeMemoryItem;
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;
import net.okkara.logicraft.menu.PersistentCraftingContainer;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Block entity of the Improved Crafting Grid: a crafting table with a persistent buffer that
 * also acts as a network crafting source ({@link NetworkCraftable}).
 */
public class ImprovedCraftingGridBlockEntity extends BlockEntity implements MenuProvider, NetworkCraftable, RemoteLinkTarget {

    public static final int GRID_SIZE = 9;
    public static final int BUFFER_SIZE = 18;

    /**
     * The 3x3 recipe pattern. Phantom: each entry is a 1-count marker of which item belongs in that
     * cell — nothing in here is ever a real item, so it's never dropped, consumed or inserted
     * into. Crafting takes the real ingredients from the {@link #buffer} instead.
     */
    private final NonNullList<ItemStack> craftingGrid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    /**
     * Real items placed straight into the grid, like in a Crafting Table: a cell holding one uses it
     * up when crafting, instead of taking its pattern item from the {@link #buffer}.
     */
    private final NonNullList<ItemStack> realGrid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    /** What each cell actually crafts with: the real item if there is one, else the pattern item. Rebuilt by {@link #refreshEffective}. */
    private final NonNullList<ItemStack> effectiveGrid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    /** Holds a Recipe Memory chip; the saved recipes live on the chip itself, so it can move between grids. */
    private final ItemStackHandler memorySlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof RecipeMemoryItem;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };
    private final LinkAccess linkAccess = new LinkAccess();
    /** Names of the players who have this grid open from afar (a Logistics Tablet). Never saved; it rides along in the update tag. */
    private final List<String> remoteViewers = new ArrayList<>();
    /** Holds a Remote Key Card: a blank one is stamped with this grid's key on the way in. */
    private final ItemStackHandler stampSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof RemoteKeyCardItem;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            ItemStack key = getStackInSlot(0);
            if (!key.isEmpty() && level != null && RemoteLink.get(key) == null) {
                RemoteLink.stamp(key, linkAccess.id(), GlobalPos.of(level.dimension(), worldPosition));
            }
            setChanged();
        }
    };
    private List<ItemStack> pendingRemainders = List.of();
    private final ItemStackHandler buffer = new ItemStackHandler(BUFFER_SIZE) {
        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    /**
     * Not exposed as a generic {@code ITEM_HANDLER} capability like {@link #buffer} — reaching the
     * network from here requires a Request pipe specifically, which looks this slot up by
     * instanceof check ({@code RequestPipeBlockEntity#tick}) rather than through the capability any
     * pipe type could grab. Items placed here stay put, untouched by normal gameplay, until that
     * attached pipe finds the network has room for them — see {@link
     * net.okkara.logicraft.blockentity.pipe.PipeTransferLogic#tryPush}.
     */
    private final ItemStackHandler insertSlot = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    /**
     * Read-only view of {@link #craftingGrid} used purely to match/assemble a recipe for the
     * hovering result item — never mutated, so its {@code onChange} callback is a no-op. Cached
     * alongside the last grid snapshot it was computed from, recomputed only when that changes.
     */
    private final PersistentCraftingContainer matchingView = new PersistentCraftingContainer(() -> { }, 3, 3, effectiveGrid);
    private final NonNullList<ItemStack> lastMatchedSnapshot = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private ItemStack cachedResult = ItemStack.EMPTY;

    /** Game time a Request pipe last attached; only drives the client's link flash. */
    private long linkGameTime = -1;

    /** Client-only: the last attach-animation tick whose particles were already spawned. */
    public int lastFxTick = -1;

    /** Game time the Request pipe last detached; only drives the client's un-link morph. */
    private long unlinkGameTime = -1;

    /** Client-only: the last detach-animation tick whose particles were already spawned. */
    public int lastUnlinkFxTick = -1;

    public ImprovedCraftingGridBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.IMPROVED_CRAFTING_GRID.get(), pos, state);
    }

    public long linkGameTime() {
        return linkGameTime;
    }

    public long unlinkGameTime() {
        return unlinkGameTime;
    }

    /** Server-side: keeps the block's {@code LINKED} state in step with whether a Request pipe is attached. */
    public void serverTick() {
        if (level == null || level.getGameTime() % 5 != 0) {
            return;
        }
        boolean linked = findAttachedRequestPipe() != null;
        BlockState state = getBlockState();
        if (linked == state.getValue(ImprovedCraftingGridBlock.LINKED)) {
            return;
        }
        if (linked) {
            linkGameTime = level.getGameTime();
        } else {
            unlinkGameTime = level.getGameTime();
        }
        level.setBlock(worldPosition, state.setValue(ImprovedCraftingGridBlock.LINKED, linked), Block.UPDATE_ALL);
        syncToClients();
    }

    /** The persistent 3x3 phantom pattern — see {@link #craftingGrid}. */
    public NonNullList<ItemStack> craftingGrid() {
        return craftingGrid;
    }

    /** The real items sitting in the grid cells — see {@link #realGrid}. */
    public NonNullList<ItemStack> realGrid() {
        return realGrid;
    }

    /** What each cell crafts with — see {@link #effectiveGrid}. */
    public NonNullList<ItemStack> effectiveGrid() {
        return effectiveGrid;
    }

    public boolean isRealCell(int cell) {
        return !realGrid.get(cell).isEmpty();
    }

    /** Must be called after any change to {@link #craftingGrid} or {@link #realGrid}. */
    public void refreshEffective() {
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack real = realGrid.get(i);
            effectiveGrid.set(i, real.isEmpty() ? craftingGrid.get(i) : real.copyWithCount(1));
        }
    }

    public ItemStackHandler memorySlot() {
        return memorySlot;
    }

    public ItemStackHandler stampSlot() {
        return stampSlot;
    }

    @Override
    public LinkAccess linkAccess() {
        return linkAccess;
    }

    /** Swaps the key, so every card handed out so far stops working, and re-stamps the card waiting in the slot. */
    public void regenerateKey() {
        linkAccess.regenerate();
        ItemStack key = stampSlot.getStackInSlot(0);
        if (!key.isEmpty() && level != null) {
            RemoteLink.stamp(key, linkAccess.id(), GlobalPos.of(level.dimension(), worldPosition));
        }
        setChanged();
    }

    /** Hands every real grid item to the buffer, or failing that to {@code player} / the world. */
    public void returnRealItems(@Nullable Player player) {
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack real = realGrid.get(i);
            if (real.isEmpty()) {
                continue;
            }
            realGrid.set(i, ItemStack.EMPTY);
            ItemStack overflow = ItemHandlerHelper.insertItemStacked(buffer, real, false);
            if (overflow.isEmpty()) {
                continue;
            }
            if (player != null) {
                player.getInventory().placeItemBackInInventory(overflow);
            } else if (level != null) {
                Block.popResource(level, worldPosition, overflow);
            }
        }
        refreshEffective();
    }

    /** The small chest storage pipes can attach to. */
    public ItemStackHandler buffer() {
        return buffer;
    }

    /** The "send back to the network" slot — see {@link #insertSlot}. */
    public ItemStackHandler insertSlot() {
        return insertSlot;
    }

    /**
     * The item the current grid contents would craft, for the renderer to show hovering above the
     * block — recomputed only when the grid has actually changed since the last call, since recipe
     * matching scans every registered crafting recipe and this is read every render frame.
     */
    public ItemStack cachedCraftingResult() {
        if (level == null) {
            return cachedResult;
        }
        boolean changed = false;
        for (int i = 0; i < GRID_SIZE; i++) {
            if (!ItemStack.matches(effectiveGrid.get(i), lastMatchedSnapshot.get(i))) {
                changed = true;
                break;
            }
        }
        if (!changed) {
            return cachedResult;
        }
        for (int i = 0; i < GRID_SIZE; i++) {
            lastMatchedSnapshot.set(i, effectiveGrid.get(i).copy());
        }
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
        cachedResult = match.map(holder -> holder.value().assemble(matchingView.asCraftInput(), level.registryAccess())).orElse(ItemStack.EMPTY);
        return cachedResult;
    }

    /** How many of each item one craft of the pattern consumes. */
    private Map<Item, Integer> requiredPerCraft() {
        Map<Item, Integer> required = new LinkedHashMap<>();
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = craftingGrid.get(i);
            if (!stack.isEmpty() && realGrid.get(i).isEmpty()) {
                required.merge(stack.getItem(), 1, Integer::sum);
            }
        }
        return required;
    }

    private int countInBuffer(Item item) {
        int total = 0;
        for (int slot = 0; slot < buffer.getSlots(); slot++) {
            ItemStack stack = buffer.getStackInSlot(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        Map<Item, Integer> need = new LinkedHashMap<>();
        requiredPerCraft().forEach((item, required) -> {
            int missing = required - countInBuffer(item);
            if (missing > 0) {
                need.put(item, missing);
            }
        });
        return need;
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return buffer;
    }

    @Override
    public List<ItemStack> displayedIngredients() {
        List<ItemStack> ingredients = new ArrayList<>();
        for (ItemStack stack : effectiveGrid) {
            if (!stack.isEmpty() && ingredients.stream().noneMatch(existing -> ItemStack.isSameItemSameComponents(existing, stack))) {
                ingredients.add(stack.copyWithCount(1));
            }
        }
        return ingredients;
    }

    /** Whether the buffer currently holds every ingredient for one craft of the pattern. */
    public boolean hasIngredientsInBuffer() {
        return takeIngredients(true);
    }

    /**
     * Removes one craft's worth of ingredients, cell by cell, matching each pattern item exactly.
     * A real item in the grid is used first, but its last one is kept while the buffer has the same
     * item, so the buffer is used up before the grid cell empties. All-or-nothing: with
     * {@code simulate} it only reports whether everything is there.
     */
    public boolean takeIngredients(boolean simulate) {
        int[] left = new int[buffer.getSlots()];
        int[] used = new int[buffer.getSlots()];
        for (int slot = 0; slot < left.length; slot++) {
            left[slot] = buffer.getStackInSlot(slot).getCount();
        }
        boolean[] realUsed = new boolean[GRID_SIZE];
        for (int cell = 0; cell < GRID_SIZE; cell++) {
            ItemStack real = realGrid.get(cell);
            ItemStack wanted = real.isEmpty() ? craftingGrid.get(cell) : real;
            if (wanted.isEmpty()) {
                continue;
            }
            boolean lastReal = !real.isEmpty() && real.getCount() <= 1;
            if (!real.isEmpty() && !lastReal) {
                realUsed[cell] = true;
                continue;
            }
            boolean found = false;
            for (int slot = 0; slot < left.length && !found; slot++) {
                if (left[slot] > 0 && ItemStack.isSameItemSameComponents(buffer.getStackInSlot(slot), wanted)) {
                    left[slot]--;
                    used[slot]++;
                    found = true;
                }
            }
            if (!found) {
                if (!lastReal) {
                    return false;
                }
                realUsed[cell] = true;
            }
        }
        if (!simulate) {
            // Worked out before anything is consumed, since using up a real item changes what the grid matches.
            pendingRemainders = craftingRemainders();
            for (int slot = 0; slot < used.length; slot++) {
                if (used[slot] > 0) {
                    buffer.extractItem(slot, used[slot], false);
                }
            }
            for (int cell = 0; cell < GRID_SIZE; cell++) {
                if (realUsed[cell]) {
                    realGrid.get(cell).shrink(1);
                    if (realGrid.get(cell).isEmpty()) {
                        realGrid.set(cell, ItemStack.EMPTY);
                    }
                }
            }
            refreshEffective();
        }
        return true;
    }

    /** What crafting the pattern leaves behind (empty buckets and the like). */
    private List<ItemStack> craftingRemainders() {
        if (level == null) {
            return List.of();
        }
        return level.getRecipeManager().getRemainingItemsFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
    }

    /** Puts a craft's leftover items in the buffer, or — if that's full — hands them to {@code player} or drops them. */
    public void keepRemainders(@Nullable Player player) {
        List<ItemStack> remainders = pendingRemainders;
        pendingRemainders = List.of();
        for (ItemStack remainder : remainders) {
            if (remainder.isEmpty()) {
                continue;
            }
            ItemStack overflow = ItemHandlerHelper.insertItemStacked(buffer, remainder.copy(), false);
            if (overflow.isEmpty()) {
                continue;
            }
            if (player != null) {
                player.getInventory().placeItemBackInInventory(overflow);
            } else if (level != null) {
                Block.popResource(level, worldPosition, overflow);
            }
        }
    }

    /**
     * Matches the pattern against every crafting-table recipe and — only if the buffer holds the
     * ingredients and has room for the result — consumes them and deposits the result in the
     * buffer. A silent no-op otherwise, so a Crafting Pipe can call this every tick without
     * worrying about partial state.
     */
    @Override
    public void autoCraftTick() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
        if (match.isEmpty()) {
            return;
        }
        ItemStack result = match.get().value().assemble(matchingView.asCraftInput(), level.registryAccess());
        if (result.isEmpty() || !ItemHandlerHelper.insertItemStacked(buffer, result, true).isEmpty() || !takeIngredients(true)) {
            return;
        }
        takeIngredients(false);
        ItemHandlerHelper.insertItemStacked(buffer, result, false);
        keepRemainders(null);
        syncToClients();
    }

    /** Makes {@code grid} (a Crafting Pipe's phantom pattern) this block's pattern. */
    @Override
    public void applyPattern(List<ItemStack> grid) {
        boolean changed = false;
        for (int i = 0; i < GRID_SIZE && i < grid.size(); i++) {
            ItemStack wanted = grid.get(i).isEmpty() ? ItemStack.EMPTY : grid.get(i).copyWithCount(1);
            if (!ItemStack.isSameItemSameComponents(craftingGrid.get(i), wanted)) {
                craftingGrid.set(i, wanted);
                changed = true;
            }
        }
        if (changed) {
            refreshEffective();
            syncToClients();
        }
    }

    /**
     * Every item that can stand in for pattern cell {@code cell} without changing which recipe the grid
     * makes (any planks, any glass pane), the current one first. Empty unless there is a real choice, or
     * the cell holds a real item. Works on either side, since both know the recipes.
     */
    public List<ItemStack> alternativesFor(int cell) {
        if (level == null || cell < 0 || cell >= GRID_SIZE || craftingGrid.get(cell).isEmpty() || isRealCell(cell)) {
            return List.of();
        }
        ItemStack current = craftingGrid.get(cell);
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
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
                    effectiveGrid.set(cell, candidate);
                    Optional<RecipeHolder<CraftingRecipe>> still = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
                    if (still.isPresent() && still.get().id().equals(match.get().id())) {
                        result.add(candidate);
                    }
                }
            }
        } finally {
            effectiveGrid.set(cell, current);
        }
        return result.size() > 1 ? result : List.of();
    }

    /**
     * Swaps pattern cell {@code cell} for one of its {@link #alternativesFor}; returns whether {@code choice} was one.
     * With {@code all}, every other pattern-only cell holding the same item as {@code cell} changes too, as long
     * as the grid still makes the same recipe.
     */
    public boolean chooseAlternative(int cell, ItemStack choice, boolean all) {
        for (ItemStack option : alternativesFor(cell)) {
            if (ItemStack.isSameItemSameComponents(option, choice)) {
                ItemStack previous = craftingGrid.get(cell);
                List<Integer> cells = new ArrayList<>();
                cells.add(cell);
                for (int other = 0; all && other < GRID_SIZE; other++) {
                    if (other != cell && !isRealCell(other) && ItemStack.isSameItemSameComponents(craftingGrid.get(other), previous)) {
                        cells.add(other);
                    }
                }
                Optional<RecipeHolder<CraftingRecipe>> before = level == null ? Optional.empty()
                        : level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level);
                for (int changed : cells) {
                    craftingGrid.set(changed, option.copyWithCount(1));
                }
                refreshEffective();
                if (cells.size() > 1 && !before.equals(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, matchingView.asCraftInput(), level))) {
                    for (int changed : cells) {
                        craftingGrid.set(changed, previous);
                    }
                    craftingGrid.set(cell, option.copyWithCount(1));
                }
                refreshEffective();
                syncToClients();
                return true;
            }
        }
        return false;
    }

    /** Sets the pattern from a recipe, the way JEI's transfer button does; see {@link AutocrafterBlockEntity#slotIngredientsFor}. */
    public void applyRecipePattern(CraftingRecipe recipe) {
        Map<Integer, Ingredient> slotIngredients = AutocrafterBlockEntity.slotIngredientsFor(recipe);
        List<ItemStack> pattern = new ArrayList<>();
        for (int i = 0; i < GRID_SIZE; i++) {
            Ingredient ingredient = slotIngredients.get(i);
            ItemStack[] options = ingredient == null || ingredient.isEmpty() ? new ItemStack[0] : ingredient.getItems();
            pattern.add(options.length == 0 ? ItemStack.EMPTY : options[0]);
        }
        applyPattern(pattern);
    }

    /** Pushes the grid/buffer contents to every client tracking this block, not just a viewer with the screen open. */
    public void syncToClients() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    public List<String> remoteViewers() {
        return remoteViewers;
    }

    public void addRemoteViewer(String name) {
        if (!remoteViewers.contains(name)) {
            remoteViewers.add(name);
            syncToClients();
        }
    }

    public void removeRemoteViewer(String name) {
        if (remoteViewers.remove(name)) {
            syncToClients();
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        ListTag viewers = new ListTag();
        remoteViewers.forEach(name -> viewers.add(StringTag.valueOf(name)));
        tag.put("RemoteViewers", viewers);
        // Clients nearby don't need the key (nor a card stamped with it), and anyone who read it could forge a card.
        LinkAccess.strip(tag);
        tag.remove("StampKey");
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * Which adjacent pipe (if any) is a Request pipe attached specifically to this block —
     * checked once, server-side, when the screen opens, and handed to the client via the menu's
     * extra data rather than recomputed there, since a pipe's {@code inventorySide} is
     * server-only state the client has no reliable way to re-derive.
     */
    @Nullable
    public BlockPos findAttachedRequestPipe() {
        if (level == null) {
            return null;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = worldPosition.relative(dir);
            if (level.getBlockEntity(neighborPos) instanceof RequestPipeBlockEntity pipe
                    && dir.getOpposite().equals(pipe.inventorySide())) {
                return neighborPos;
            }
        }
        return null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, craftingGrid, registries);
        CompoundTag realTag = new CompoundTag();
        ContainerHelper.saveAllItems(realTag, realGrid, registries);
        tag.put("RealGrid", realTag);
        tag.put("Memory", memorySlot.serializeNBT(registries));
        tag.put("Buffer", buffer.serializeNBT(registries));
        tag.put("InsertSlot", insertSlot.serializeNBT(registries));
        tag.putLong("LinkGameTime", linkGameTime);
        tag.putLong("UnlinkGameTime", unlinkGameTime);
        tag.put("StampKey", stampSlot.serializeNBT(registries));
        linkAccess.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // loadAllItems skips empty slots, so clear first or a client would keep stale cells.
        craftingGrid.clear();
        realGrid.clear();
        ContainerHelper.loadAllItems(tag, craftingGrid, registries);
        if (tag.contains("RealGrid")) {
            ContainerHelper.loadAllItems(tag.getCompound("RealGrid"), realGrid, registries);
        }
        memorySlot.setStackInSlot(0, ItemStack.EMPTY);
        if (tag.contains("Memory")) {
            memorySlot.deserializeNBT(registries, tag.getCompound("Memory"));
        }
        if (tag.contains("Buffer")) {
            buffer.deserializeNBT(registries, tag.getCompound("Buffer"));
        }
        if (tag.contains("InsertSlot")) {
            insertSlot.deserializeNBT(registries, tag.getCompound("InsertSlot"));
        }
        // Update tags to clients leave the card out (see getUpdateTag), so only a full save resets it.
        if (tag.contains("StampKey")) {
            stampSlot.deserializeNBT(registries, tag.getCompound("StampKey"));
        }
        linkAccess.load(tag);
        // Only update tags carry this; a client copy takes whatever the server sent, a server one is never loaded with it.
        if (tag.contains("RemoteViewers")) {
            remoteViewers.clear();
            ListTag viewers = tag.getList("RemoteViewers", Tag.TAG_STRING);
            for (int i = 0; i < viewers.size(); i++) {
                remoteViewers.add(viewers.getString(i));
            }
        }
        linkGameTime = tag.contains("LinkGameTime") ? tag.getLong("LinkGameTime") : -1;
        unlinkGameTime = tag.contains("UnlinkGameTime") ? tag.getLong("UnlinkGameTime") : -1;
        if (tag.contains("SlotTemplate")) {
            // Saves from before the grid was phantom: the remembered template becomes the pattern.
            NonNullList<ItemStack> legacy = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag.getCompound("SlotTemplate"), legacy, registries);
            for (int i = 0; i < GRID_SIZE; i++) {
                if (craftingGrid.get(i).isEmpty()) {
                    craftingGrid.set(i, legacy.get(i));
                }
            }
        }
        for (ItemStack stack : craftingGrid) {
            if (!stack.isEmpty()) {
                stack.setCount(1);
            }
        }
        refreshEffective();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.improved_crafting_grid");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ImprovedCraftingGridMenu(containerId, playerInventory, this);
    }
}
