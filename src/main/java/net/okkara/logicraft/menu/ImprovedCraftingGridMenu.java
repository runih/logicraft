package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.item.memory.RecipeMemory;
import net.okkara.logicraft.item.memory.RecipeMemoryItem;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Crafting grid (persistent, unlike a vanilla Crafting Table's) + a small buffer chest + the
 * player's own inventory, with a fourth section — the network search/withdraw grid — appearing
 * only when a Withdraw pipe is attached to this block. Whether that's the case is decided once,
 * server-side, when the screen opens ({@link ImprovedCraftingGridBlockEntity#findAttachedWithdrawPipe}),
 * and handed to the client through the menu's extra data so both sides agree on the layout.
 */
public class ImprovedCraftingGridMenu extends AbstractContainerMenu implements WithdrawCapableMenu {

    /** Width of the network section that sits to the left of the crafting section when a Withdraw pipe is attached. */
    public static final int NETWORK_WIDTH = 176;
    /** Height of the crafting section on its own; the window grows past it (see {@link #layoutPlayerInventory}) when the network section is taller. */
    public static final int CRAFTING_HEIGHT = 234;
    public static final int GRID_X = 36;
    public static final int GRID_Y = 17;
    public static final int BUFFER_X = 8;
    public static final int BUFFER_Y = 96;
    public static final int INSERT_X = 152;
    public static final int INSERT_Y = 76;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 150;

    public static final int GRID_SLOT_START = 1;
    public static final int GRID_SLOT_COUNT = 9;
    private static final int BUFFER_SLOT_COUNT = 18;
    /** Where the "send back to the network" slot sits in this menu's slot list — right after the buffer. */
    public static final int INSERT_SLOT_INDEX = GRID_SLOT_START + GRID_SLOT_COUNT + BUFFER_SLOT_COUNT;
    /** Where the player's own inventory (main + hotbar) starts in this menu's slot list — see {@code JeiLogiCraftPlugin}. */
    public static final int PLAYER_INVENTORY_SLOT_START = INSERT_SLOT_INDEX + 1;
    public static final int PLAYER_INVENTORY_SLOT_COUNT = 36;
    /** The Recipe Memory slot comes last, so every index above stays what it was. */
    public static final int MEMORY_SLOT_INDEX = PLAYER_INVENTORY_SLOT_START + PLAYER_INVENTORY_SLOT_COUNT;
    /** Upper right corner of the crafting section. */
    public static final int MEMORY_X = 152;
    public static final int MEMORY_Y = 6;

    private final ImprovedCraftingGridBlockEntity terminal;
    private final PersistentCraftingContainer craftingContainer;
    private final ResultContainer resultContainer = new ResultContainer();
    private final Player player;
    private final Inventory playerInventory;
    private final int craftOffsetX;
    @Nullable
    private final BlockPos withdrawPipePos;
    /** Button ids for {@link #clickMenuButton}: where a shift-clicked craft goes. */
    public static final int BUTTON_CRAFT_TO_INVENTORY = 0;
    public static final int BUTTON_CRAFT_TO_BUFFER = 1;
    /** Empties the grid: clears the pattern and moves real items to the buffer. */
    public static final int BUTTON_CLEAR_GRID = 3;
    /** Recipe Memory buttons: save the grid, or load/delete the saved recipe numbered {@code id - BASE}. */
    public static final int BUTTON_MEMORY_SAVE = 2;
    public static final int BUTTON_MEMORY_LOAD_BASE = 100;
    public static final int BUTTON_MEMORY_DELETE_BASE = 200;
    private boolean craftToBuffer;
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();
    private List<TransitInfo> requestTransits = List.of();
    private List<PendingRequestInfo> requestPending = List.of();

    public ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolveTerminal(playerInventory, extraData.readBlockPos()),
                extraData.readNullable(buf -> buf.readBlockPos()));
    }

    public ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, ImprovedCraftingGridBlockEntity terminal) {
        this(containerId, playerInventory, terminal, terminal.findAttachedWithdrawPipe());
    }

    private ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, ImprovedCraftingGridBlockEntity terminal,
                                  @Nullable BlockPos withdrawPipePos) {
        super(ModMenus.IMPROVED_CRAFTING_GRID.get(), containerId);
        this.terminal = terminal;
        this.player = playerInventory.player;
        this.playerInventory = playerInventory;
        this.withdrawPipePos = withdrawPipePos;
        this.craftingContainer = new PersistentCraftingContainer(this::onCraftingGridChanged, 3, 3, terminal.effectiveGrid());

        this.craftOffsetX = withdrawPipePos != null ? NETWORK_WIDTH : 0;
        int gridLeft = craftOffsetX + GRID_X;

        addSlot(new BufferResultSlot(terminal, craftingContainer, resultContainer, gridLeft + 95, GRID_Y + 19, this::onCraftingGridChanged));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new GridCellSlot(terminal, col + row * 3, gridLeft + col * 18, GRID_Y + row * 18));
            }
        }

        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new SlotItemHandler(terminal.buffer(), col + row * 9, craftOffsetX + BUFFER_X + col * 18, BUFFER_Y + row * 18));
            }
        }

        // Sits at the right end of the Times/Request row — the screen draws an "insert" icon in it
        // while it's empty, so it reads as "drop an item here to send it into network storage"
        // instead of looking like a second crafting output next to the result slot.
        addSlot(new SlotItemHandler(terminal.insertSlot(), 0, craftOffsetX + INSERT_X, INSERT_Y));

        addPlayerInventory(INVENTORY_Y);
        addSlot(new SlotItemHandler(terminal.memorySlot(), 0, craftOffsetX + MEMORY_X, MEMORY_Y));

        terminal.refreshEffective();
        slotsChanged(craftingContainer);
    }

    private void addPlayerInventory(int top) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, craftOffsetX + INVENTORY_X + col * 18, top + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, craftOffsetX + INVENTORY_X + col * 18, top + 58));
        }
    }

    /**
     * Client-side only: with a Withdraw pipe attached the window's height follows the game window,
     * so the player inventory moves down with it. {@code Slot#x}/{@code y} are final, so each slot
     * is swapped for one at the new position, keeping its index — the server never reads a slot's
     * position, only its index.
     */
    public void layoutPlayerInventory(int top) {
        for (int i = 0; i < PLAYER_INVENTORY_SLOT_COUNT; i++) {
            int containerSlot = i < 27 ? i + 9 : i - 27;
            int y = i < 27 ? top + (i / 9) * 18 : top + 58;
            Slot slot = new Slot(playerInventory, containerSlot, craftOffsetX + INVENTORY_X + (i % 9) * 18, y);
            slot.index = PLAYER_INVENTORY_SLOT_START + i;
            slots.set(PLAYER_INVENTORY_SLOT_START + i, slot);
        }
    }

    private static ImprovedCraftingGridBlockEntity resolveTerminal(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof ImprovedCraftingGridBlockEntity terminal) {
            return terminal;
        }
        throw new IllegalStateException("No ImprovedCraftingGridBlockEntity at " + pos);
    }

    public boolean hasWithdrawPipe() {
        return withdrawPipePos != null;
    }

    @Override
    @Nullable
    public BlockPos withdrawPipePos() {
        return withdrawPipePos;
    }

    @Override
    public void setNetworkInventory(List<ItemStack> items) {
        this.networkInventory = items;
    }

    @Override
    public List<ItemStack> networkInventory() {
        return networkInventory;
    }

    @Override
    public void setNetworkRecipes(List<NetworkRecipe> recipes) {
        this.networkRecipes = recipes;
    }

    @Override
    public List<NetworkRecipe> networkRecipes() {
        return networkRecipes;
    }

    @Override
    public void setRequests(List<TransitInfo> transits, List<PendingRequestInfo> pending) {
        this.requestTransits = transits;
        this.requestPending = pending;
    }

    @Override
    public List<TransitInfo> requestTransits() {
        return requestTransits;
    }

    @Override
    public List<PendingRequestInfo> requestPending() {
        return requestPending;
    }

    public boolean craftToBuffer() {
        return craftToBuffer;
    }

    /** Kept on both sides so the client's predicted shift-click matches the server's; the screen tells the server of its own saved choice. */
    public void setCraftToBuffer(boolean craftToBuffer) {
        this.craftToBuffer = craftToBuffer;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_CRAFT_TO_INVENTORY || id == BUTTON_CRAFT_TO_BUFFER) {
            craftToBuffer = id == BUTTON_CRAFT_TO_BUFFER;
            return true;
        }
        if (id == BUTTON_CLEAR_GRID) {
            terminal.returnRealItems(player);
            terminal.applyPattern(java.util.Collections.nCopies(GRID_SLOT_COUNT, ItemStack.EMPTY));
            terminal.syncToClients();
            onCraftingGridChanged();
            return true;
        }
        ItemStack memory = terminal.memorySlot().getStackInSlot(0);
        if (memory.isEmpty()) {
            return false;
        }
        var registries = player.level().registryAccess();
        if (id == BUTTON_MEMORY_SAVE) {
            List<ItemStack> pattern = terminal.effectiveGrid().stream().map(s -> s.isEmpty() ? ItemStack.EMPTY : s.copyWithCount(1)).toList();
            RecipeMemory.add(memory, pattern, registries);
        } else if (id >= BUTTON_MEMORY_LOAD_BASE && id < BUTTON_MEMORY_DELETE_BASE) {
            List<List<ItemStack>> saved = RecipeMemory.read(memory, registries);
            int index = id - BUTTON_MEMORY_LOAD_BASE;
            if (index >= saved.size()) {
                return false;
            }
            terminal.returnRealItems(player);
            terminal.applyPattern(saved.get(index));
            onCraftingGridChanged();
            return true;
        } else if (id >= BUTTON_MEMORY_DELETE_BASE) {
            RecipeMemory.remove(memory, id - BUTTON_MEMORY_DELETE_BASE);
        } else {
            return false;
        }
        terminal.syncToClients();
        return true;
    }

    public ImprovedCraftingGridBlockEntity terminal() {
        return terminal;
    }

    /**
     * A grid cell has two layers. A plain click places or picks up a real item the way a Crafting
     * Table does; a real item wins over the cell's phantom pattern item, which only applies while
     * the cell holds no real item. The phantom pattern is set by number-key or middle-click with an
     * item (a copy of one — the original is untouched), and cleared by clicking an empty-handed
     * cell with no real item in it.
     */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < GRID_SLOT_START || slotId >= GRID_SLOT_START + GRID_SLOT_COUNT) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        int cell = slotId - GRID_SLOT_START;
        ItemStack real = terminal.realGrid().get(cell);
        switch (clickType) {
            case PICKUP -> clickCell(cell, real, button);
            case QUICK_MOVE -> {
                if (real.isEmpty()) {
                    setPhantom(cell, ItemStack.EMPTY);
                } else {
                    ItemStack moving = real.copy();
                    boolean moved = moveItemStackTo(moving, PLAYER_INVENTORY_SLOT_START, PLAYER_INVENTORY_SLOT_START + PLAYER_INVENTORY_SLOT_COUNT, true)
                            || moveItemStackTo(moving, GRID_SLOT_START + GRID_SLOT_COUNT, INSERT_SLOT_INDEX, false);
                    if (moved) {
                        setReal(cell, moving.isEmpty() ? ItemStack.EMPTY : moving);
                    }
                }
            }
            case SWAP -> setPhantom(cell, button >= 0 && button < 9 ? playerInventory.getItem(button) : ItemStack.EMPTY);
            case CLONE -> setPhantom(cell, getCarried());
            default -> { }
        }
    }

    private void clickCell(int cell, ItemStack real, int button) {
        ItemStack carried = getCarried();
        boolean all = button == 0;
        if (carried.isEmpty()) {
            if (real.isEmpty()) {
                setPhantom(cell, ItemStack.EMPTY);
                return;
            }
            int take = all ? real.getCount() : (real.getCount() + 1) / 2;
            ItemStack taken = real.split(take);
            setCarried(taken);
            setReal(cell, real.isEmpty() ? ItemStack.EMPTY : real);
        } else if (real.isEmpty()) {
            setReal(cell, carried.split(all ? carried.getCount() : 1));
        } else if (ItemStack.isSameItemSameComponents(real, carried)) {
            int put = Math.min(all ? carried.getCount() : 1, real.getMaxStackSize() - real.getCount());
            real.grow(put);
            carried.shrink(put);
            setReal(cell, real);
        } else if (all) {
            setCarried(real.copy());
            setReal(cell, carried.copy());
        }
    }

    private void setReal(int cell, ItemStack stack) {
        terminal.realGrid().set(cell, stack);
        terminal.refreshEffective();
        onCraftingGridChanged();
    }

    private void setPhantom(int cell, ItemStack stack) {
        terminal.craftingGrid().set(cell, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        terminal.refreshEffective();
        onCraftingGridChanged();
    }

    private void onCraftingGridChanged() {
        slotsChanged(craftingContainer);
    }

    /**
     * Mirrors {@code CraftingMenu#slotChangedCraftingGrid} (that method is {@code protected
     * static} on a class we don't extend, so it isn't reachable directly) — recompute the result
     * from the current grid contents whenever a grid slot changes.
     */
    @Override
    public void slotsChanged(Container container) {
        if (container != craftingContainer || !(player.level() instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        Level level = player.level();
        ItemStack result = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, craftingContainer.asCraftInput(), level);
        if (match.isPresent()) {
            RecipeHolder<CraftingRecipe> recipe = match.get();
            if (resultContainer.setRecipeUsed(level, serverPlayer, recipe)) {
                ItemStack assembled = recipe.value().assemble(craftingContainer.asCraftInput(), level.registryAccess());
                if (assembled.isItemEnabled(level.enabledFeatures())) {
                    result = assembled;
                }
            }
        }
        resultContainer.setItem(0, result);
        terminal.syncToClients();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        int gridEnd = GRID_SLOT_START + GRID_SLOT_COUNT;
        int bufferEnd = INSERT_SLOT_INDEX;
        int invStart = INSERT_SLOT_INDEX + 1;
        int invEnd = invStart + 36;

        if (slot != null && slot.hasItem()) {
            if (index == MEMORY_SLOT_INDEX) {
                ItemStack memory = slot.getItem();
                ItemStack memoryCopy = memory.copy();
                if (!moveItemStackTo(memory, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
                slot.set(memory.isEmpty() ? ItemStack.EMPTY : memory);
                return memoryCopy;
            }
            if (index >= invStart && slot.getItem().getItem() instanceof RecipeMemoryItem
                    && !slots.get(MEMORY_SLOT_INDEX).hasItem()) {
                ItemStack chip = slot.getItem();
                slots.get(MEMORY_SLOT_INDEX).set(chip.copyWithCount(1));
                chip.shrink(1);
                slot.setChanged();
                return ItemStack.EMPTY;
            }
            if (index == 0) {
                return quickCraft(player, slot, gridEnd, bufferEnd, invStart, invEnd);
            }
            if (index < gridEnd) {
                return ItemStack.EMPTY;
            }
            ItemStack stackInSlot = slot.getItem();
            copy = stackInSlot.copy();
            if (index < bufferEnd) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index == INSERT_SLOT_INDEX) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, gridEnd, bufferEnd, false)) {
                // Player-inventory shift-click never auto-fills the insert slot (bufferEnd is its
                // index, excluded as an upper bound here) — only grid/buffer, so a quick-stash of
                // unrelated items never silently gets routed back out into the network.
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

    /**
     * Shift-clicking the result crafts once (the click handler repeats it while the buffer lasts),
     * sending it to the buffer or the player's inventory per {@link #craftToBuffer}, falling back to
     * the other when full. Deliberately skips the insert slot so a result doesn't land somewhere it'd immediately get
     * pushed back out of the block; whatever fits neither the buffer nor the inventory is dropped.
     */
    private ItemStack quickCraft(Player player, Slot slot, int gridEnd, int bufferEnd, int invStart, int invEnd) {
        if (!slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack crafted = slot.getItem().copy();
        ItemStack moving = crafted.copy();
        boolean moved = craftToBuffer
                ? moveItemStackTo(moving, gridEnd, bufferEnd, false) || moveItemStackTo(moving, invStart, invEnd, true)
                : moveItemStackTo(moving, invStart, invEnd, true) || moveItemStackTo(moving, gridEnd, bufferEnd, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (!moving.isEmpty()) {
            player.drop(moving, false);
        }
        slot.onTake(player, crafted);
        return crafted;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(terminal.getLevel(), terminal.getBlockPos()),
                player, terminal.getBlockState().getBlock());
    }
}
