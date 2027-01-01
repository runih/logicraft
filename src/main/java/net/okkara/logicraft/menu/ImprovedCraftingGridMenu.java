package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.item.TabletPower;
import net.okkara.logicraft.item.LogisticsTabletItem;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.network.RemoteGridPacket;
import net.okkara.logicraft.registry.ModBlocks;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.memory.RecipeMemory;
import net.okkara.logicraft.item.memory.RecipeMemoryItem;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.RemoteOrdering;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Crafting grid (persistent, unlike a vanilla Crafting Table's) + a small buffer chest + the
 * player's own inventory, with a fourth section — the network search/request grid — appearing
 * only when a Request pipe is attached to this block. Whether that's the case is decided once,
 * server-side, when the screen opens ({@link ImprovedCraftingGridBlockEntity#findAttachedRequestPipe}),
 * and handed to the client through the menu's extra data so both sides agree on the layout.
 */
public class ImprovedCraftingGridMenu extends AbstractContainerMenu implements RequestCapableMenu, TabletDockView, TabletPoweredMenu {

    /** Width of the network section that sits to the left of the crafting section when a Request pipe is attached. */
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
    /** Upper right corner of the crafting section, with the settings gear to its left. */
    public static final int MEMORY_X = 152;
    public static final int MEMORY_Y = 6;
    /** The Remote Key Card slot sits in the gap between the buffer and the inventory, on the right; it comes last of all, again to leave every index above untouched. */
    public static final int STAMP_SLOT_INDEX = MEMORY_SLOT_INDEX + 1;
    /** The link slot lives in the settings panel to the right of the window; this is its offset inside that panel. */
    public static final int SETTINGS_SLOT_X = 8;
    public static final int STAMP_Y = 20;
    /** Gap between the window and a panel beside it; the settings panel and the recipe memory share it. */
    public static final int SIDE_PANEL_GAP = 2;
    private boolean settingsOpen;

    private final ImprovedCraftingGridBlockEntity terminal;
    private final PersistentCraftingContainer craftingContainer;
    private final ResultContainer resultContainer = new ResultContainer();
    private final Player player;
    /** What the insert slot held last tick: putting more in costs the tablet power, the pipe taking it away doesn't. */
    private int insertedCount;
    private final Inventory playerInventory;
    private final int craftOffsetX;
    private final String ownerName;
    private final boolean remote;
    @Nullable
    private final TabletDock dock;
    private boolean clientManage;
    private int clientKeyId;
    @Nullable
    private final BlockPos requestPipePos;
    /** Button ids for {@link #clickMenuButton}: where a shift-clicked craft goes. */
    public static final int BUTTON_CRAFT_TO_INVENTORY = 0;
    public static final int BUTTON_CRAFT_TO_BUFFER = 1;
    /** Empties the grid: clears the pattern and moves real items to the buffer. */
    public static final int BUTTON_CLEAR_GRID = 3;
    /** Makes every real item without a pattern its own cell's pattern, so the buffer keeps that cell supplied once the real stack runs out. */
    public static final int BUTTON_PIN_REAL_ITEMS = 4;
    /** Recipe Memory buttons: save the grid, or load/delete the saved recipe numbered {@code id - BASE}. */
    public static final int BUTTON_MEMORY_SAVE = 2;
    /** Swaps the block's link key, so every Remote Key Card linked to it stops working. */
    public static final int BUTTON_REGENERATE_KEY = 5;
    public static final int BUTTON_MEMORY_LOAD_BASE = 100;
    public static final int BUTTON_MEMORY_DELETE_BASE = 200;
    private boolean craftToBuffer;
    private final java.util.Set<Integer> dragCells = new java.util.LinkedHashSet<>();
    private int dragType;
    /** The grid as of the last result computation, so changes made outside a click (JEI, memory chip, pipe) are noticed. */
    private final List<ItemStack> lastGrid = new java.util.ArrayList<>(java.util.Collections.nCopies(GRID_SLOT_COUNT, ItemStack.EMPTY));
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();
    private List<TransitInfo> requestTransits = List.of();
    private List<PendingRequestInfo> requestPending = List.of();

    public ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBoolean(), extraData);
    }

    private ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, boolean remote, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, remote ? detachedTerminal(playerInventory, extraData) : resolveTerminal(playerInventory, extraData.readBlockPos()),
                extraData.readNullable(buf -> buf.readBlockPos()), extraData.readUtf(),
                remote ? (extraData.readBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND) : null);
    }

    public ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, ImprovedCraftingGridBlockEntity terminal) {
        this(containerId, playerInventory, terminal, terminal.findAttachedRequestPipe(), terminal.linkAccess().ownerName(), null);
    }

    /** Opened from a Logistics Tablet: the grid may be far away (even unseen by the client), so the client works on a copy kept up to date by packets. */
    public ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, ImprovedCraftingGridBlockEntity terminal, InteractionHand hand) {
        this(containerId, playerInventory, terminal, remoteRequestPipe(playerInventory.player, terminal), terminal.linkAccess().ownerName(), hand);
    }

    /** The grid's attached Request pipe; a tablet reaches it from any dimension (see {@link #requestLevel}). */
    @Nullable
    public static BlockPos remoteRequestPipe(Player player, ImprovedCraftingGridBlockEntity terminal) {
        return terminal.findAttachedRequestPipe();
    }

    @Override
    public ServerLevel requestLevel(ServerPlayer player) {
        return terminal.getLevel() instanceof ServerLevel gridLevel ? gridLevel : player.serverLevel();
    }

    /** How far the tablet's dock moves right when the network panel widens the window. */
    public static int dockShift(boolean withNetwork) {
        return withNetwork ? NETWORK_WIDTH - 18 : 0;
    }

    /** What the client needs to open a grid window that isn't tied to a block it can see. */
    public static void writeRemoteData(RegistryFriendlyByteBuf buf, ImprovedCraftingGridBlockEntity terminal, InteractionHand hand,
                                       @Nullable BlockPos requestPipe) {
        buf.writeBoolean(true);
        buf.writeBlockPos(terminal.getBlockPos());
        buf.writeNbt(terminal.getUpdateTag(terminal.getLevel().registryAccess()));
        buf.writeNullable(requestPipe, (b, pos) -> b.writeBlockPos(pos));
        buf.writeUtf(terminal.linkAccess().ownerName());
        buf.writeBoolean(hand == InteractionHand.MAIN_HAND);
    }

    private static ImprovedCraftingGridBlockEntity detachedTerminal(Inventory inventory, RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        ImprovedCraftingGridBlockEntity copy = new ImprovedCraftingGridBlockEntity(pos, ModBlocks.IMPROVED_CRAFTING_GRID.get().defaultBlockState());
        copy.setLevel(inventory.player.level());
        copy.handleUpdateTag(buf.readNbt(), inventory.player.level().registryAccess());
        return copy;
    }

    public boolean isRemote() {
        return remote;
    }

    @Override
    public int cardCount() {
        return dock == null ? 0 : dock.cardCount();
    }

    @Override
    public ItemStack card(int index) {
        return dock == null ? ItemStack.EMPTY : dock.card(index);
    }

    @Override
    public int activeCard() {
        return dock == null ? 0 : dock.activeCard();
    }

    @Override
    public int signalCount() {
        return dock == null ? 0 : dock.signalCount();
    }

    @Override
    public ItemStack signalKey(int index) {
        return dock == null ? ItemStack.EMPTY : dock.signalKey(index);
    }

    @Override
    public boolean signalOn(int index) {
        return dock != null && dock.signalOn(index);
    }

    @Override
    public boolean online() {
        return true;
    }

    @Override
    public void renameCard(int index, String name) {
        if (dock != null) {
            dock.renameCard(index, name);
        }
    }

    /** The Logistics Tablet's card dock, when the window was opened from a tablet. */
    @Nullable
    public TabletDock dock() {
        return dock;
    }

    private String lastRemoteSync = "";
    private int remoteSnapshotCooldown;

    private ImprovedCraftingGridMenu(int containerId, Inventory playerInventory, ImprovedCraftingGridBlockEntity terminal,
                                  @Nullable BlockPos requestPipePos, String ownerName, @Nullable InteractionHand remoteHand) {
        super(ModMenus.IMPROVED_CRAFTING_GRID.get(), containerId);
        this.remote = remoteHand != null;
        this.dock = remoteHand == null ? null : new TabletDock(playerInventory.player, remoteHand);
        this.ownerName = ownerName;
        this.terminal = terminal;
        this.player = playerInventory.player;
        this.playerInventory = playerInventory;
        this.requestPipePos = requestPipePos;
        this.craftingContainer = new PersistentCraftingContainer(this::onCraftingGridChanged, 3, 3, terminal.effectiveGrid());
        if (remote && player instanceof ServerPlayer) {
            terminal.addRemoteViewer(player.getGameProfile().getName());
        }

        this.craftOffsetX = requestPipePos != null ? NETWORK_WIDTH : 0;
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
        addSlot(new SlotItemHandler(terminal.insertSlot(), 0, craftOffsetX + INSERT_X, INSERT_Y) {
            @Override
            public boolean isActive() {
                return requestPipePos != null;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return requestPipePos != null && super.mayPlace(stack) && (!remote || TabletPower.stored(TabletPower.find(player)) >= TabletPower.ITEM_COST);
            }
        });

        addPlayerInventory(INVENTORY_Y);
        // The tablet has no Recipe Memory slot for now; they stay in the list so every index is the same.
        addSlot(new SlotItemHandler(terminal.memorySlot(), 0, craftOffsetX + MEMORY_X, MEMORY_Y) {
            @Override
            public boolean isActive() {
                return !remote;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return !remote && super.mayPlace(stack);
            }
        });
        addSlot(new StampSlot(terminal.stampSlot(), craftOffsetX + 176 + SIDE_PANEL_GAP + SETTINGS_SLOT_X, STAMP_Y));
        if (dock != null) {
            dock.addSlots(this::addSlot, slots.size(), dockShift(requestPipePos != null));
            dock.addDataSlots(this::addDataSlot);
        }
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return terminal.linkAccess().canManage(player) ? 1 : 0;
            }

            @Override
            public void set(int value) {
                clientManage = value != 0;
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return terminal.linkAccess().shortId();
            }

            @Override
            public void set(int value) {
                clientKeyId = value & 0xFFFF;
            }
        });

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
     * Client-side only: with a Request pipe attached the window's height follows the game window,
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

    /** Client side: whether the settings panel beside the window is showing, which is the only time its link slot is. */
    public void setSettingsOpen(boolean open) {
        settingsOpen = open;
    }

    public boolean settingsOpen() {
        return settingsOpen;
    }

    /** How wide the panel left of the crafting section is (0 when there is none). */
    public int leftWidth() {
        return craftOffsetX;
    }

    public String ownerName() {
        return ownerName;
    }

    /** Whether this player may stamp and take Remote Key Cards and regenerate the key; the client knows from what the server syncs. */
    public boolean canManage() {
        return player.level().isClientSide ? clientManage : terminal.linkAccess().canManage(player);
    }

    /** A few hex digits that change whenever the key does. */
    public int keyId() {
        return player.level().isClientSide ? clientKeyId : terminal.linkAccess().shortId();
    }

    public boolean hasRequestPipe() {
        return requestPipePos != null;
    }

    @Override
    @Nullable
    public BlockPos requestPipePos() {
        return requestPipePos;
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
        if (dock != null && dock.isDockButton(id)) {
            if (dock.clickButton(id) && player instanceof ServerPlayer serverPlayer) {
                LogisticsTabletItem.open(serverPlayer, dock.hand());
            }
            return true;
        }
        if (id == BUTTON_REGENERATE_KEY) {
            if (!player.level().isClientSide && terminal.linkAccess().canManage(player)) {
                terminal.linkAccess().claim(player);
                terminal.regenerateKey();
            }
            return true;
        }
        if (id == BUTTON_PIN_REAL_ITEMS) {
            for (int cell = 0; cell < GRID_SLOT_COUNT; cell++) {
                ItemStack real = terminal.realGrid().get(cell);
                if (!real.isEmpty() && terminal.craftingGrid().get(cell).isEmpty()) {
                    terminal.craftingGrid().set(cell, real.copyWithCount(1));
                }
            }
            terminal.refreshEffective();
            terminal.syncToClients();
            onCraftingGridChanged();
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
        if (clickType == ClickType.QUICK_CRAFT && dragAcrossGrid(slotId, button, player)) {
            return;
        }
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

    /**
     * Click-and-drag a stack over grid cells. The cells refuse items through {@code mayPlace}, so
     * vanilla's drag ignores them; this tracks the cells itself and spreads the carried stack over
     * them when the button is released. Returns false for anything that isn't part of a grid drag.
     */
    private boolean dragAcrossGrid(int slotId, int button, Player player) {
        int header = getQuickcraftHeader(button);
        if (header == 0) {
            dragCells.clear();
            dragType = getQuickcraftType(button);
            return false;
        }
        boolean onGrid = slotId >= GRID_SLOT_START && slotId < GRID_SLOT_START + GRID_SLOT_COUNT;
        if (header == 1) {
            if (!onGrid) {
                return false;
            }
            int cell = slotId - GRID_SLOT_START;
            ItemStack carried = getCarried();
            ItemStack real = terminal.realGrid().get(cell);
            if (!carried.isEmpty() && (real.isEmpty() || ItemStack.isSameItemSameComponents(real, carried))
                    && (dragType != 2 || player.hasInfiniteMaterials())) {
                dragCells.add(cell);
            }
            return true;
        }
        if (dragCells.isEmpty()) {
            return false;
        }
        ItemStack carried = getCarried();
        int targets = dragCells.size();
        int share = switch (dragType) {
            case 0 -> carried.getCount() / targets;
            case 1 -> 1;
            default -> carried.getMaxStackSize();
        };
        for (int cell : dragCells) {
            ItemStack real = terminal.realGrid().get(cell);
            int room = carried.getMaxStackSize() - real.getCount();
            int put = Math.min(Math.min(share, room), dragType == 2 ? Integer.MAX_VALUE : carried.getCount());
            if (put <= 0) {
                continue;
            }
            if (real.isEmpty()) {
                terminal.realGrid().set(cell, carried.copyWithCount(put));
            } else {
                real.grow(put);
            }
            if (dragType != 2) {
                carried.shrink(put);
            }
        }
        dragCells.clear();
        resetQuickCraft();
        terminal.refreshEffective();
        onCraftingGridChanged();
        return true;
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
        rememberGrid();
        terminal.syncToClients();
    }

    private void rememberGrid() {
        List<ItemStack> grid = terminal.effectiveGrid();
        for (int i = 0; i < GRID_SLOT_COUNT; i++) {
            lastGrid.set(i, grid.get(i).copy());
        }
    }

    private boolean gridChangedSinceLastResult() {
        List<ItemStack> grid = terminal.effectiveGrid();
        for (int i = 0; i < GRID_SLOT_COUNT; i++) {
            if (!ItemStack.matches(grid.get(i), lastGrid.get(i))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (remote && player instanceof ServerPlayer) {
            terminal.removeRemoteViewer(player.getGameProfile().getName());
        }
    }

    /** The players with this grid open from afar, apart from this window's own player. */
    public List<String> otherRemoteViewers() {
        String self = player.getGameProfile().getName();
        return terminal.remoteViewers().stream().filter(name -> !name.equals(self)).toList();
    }

    /** Recomputes the result first when the grid was changed behind the menu's back, so it never lags until the screen is reopened. */
    @Override
    public void broadcastChanges() {
        if (player.level() instanceof ServerLevel && gridChangedSinceLastResult()) {
            onCraftingGridChanged();
        }
        if (remote && player instanceof ServerPlayer serverPlayer) {
            ItemStack inserted = terminal.insertSlot().getStackInSlot(0);
            TabletPower.payForItems(serverPlayer, inserted.getCount() - insertedCount);
            insertedCount = inserted.getCount();
            CompoundTag state = terminal.getUpdateTag(player.level().registryAccess());
            String snapshot = state.toString();
            if (!snapshot.equals(lastRemoteSync)) {
                lastRemoteSync = snapshot;
                PacketDistributor.sendToPlayer(serverPlayer, new RemoteGridPacket(state));
            }
            // The Request pipe only refreshes players in its own dimension, so a tablet in another one is fed from here.
            if (requestPipePos != null && terminal.getLevel() != serverPlayer.level() && --remoteSnapshotCooldown <= 0) {
                remoteSnapshotCooldown = 10;
                if (terminal.getLevel().getBlockEntity(requestPipePos) instanceof PipeBlockEntity pipe) {
                    RemoteOrdering.sendInventorySnapshot(serverPlayer, pipe);
                }
            }
        }
        super.broadcastChanges();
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
            if (dock != null && dock.isDockSlot(index)) {
                if (!slot.mayPickup(player)) {
                    return ItemStack.EMPTY;
                }
                ItemStack moving = slot.getItem();
                ItemStack movingCopy = moving.copy();
                if (!moveItemStackTo(moving, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
                slot.set(moving.isEmpty() ? ItemStack.EMPTY : moving);
                return movingCopy;
            }
            if (dock != null && index >= invStart && index < invEnd
                    && (slot.getItem().getItem() instanceof RemoteKeyCardItem || slot.getItem().getItem() instanceof PairedSignalKeyItem)
                    && moveItemStackTo(slot.getItem(), dock.firstSlot(), dock.firstSlot() + dock.slotCount(), false)) {
                slot.setChanged();
                return ItemStack.EMPTY;
            }
            if (index == STAMP_SLOT_INDEX) {
                if (!slot.mayPickup(player)) {
                    return ItemStack.EMPTY;
                }
                ItemStack key = slot.getItem();
                ItemStack keyCopy = key.copy();
                if (!moveItemStackTo(key, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
                slot.set(key.isEmpty() ? ItemStack.EMPTY : key);
                return keyCopy;
            }
            if (index >= invStart && index < invEnd && slot.getItem().getItem() instanceof RemoteKeyCardItem
                    && slots.get(STAMP_SLOT_INDEX).mayPlace(slot.getItem()) && !slots.get(STAMP_SLOT_INDEX).hasItem()) {
                slots.get(STAMP_SLOT_INDEX).set(slot.getItem().copyWithCount(1));
                slot.getItem().shrink(1);
                slot.setChanged();
                return ItemStack.EMPTY;
            }
            if (!remote && index >= invStart && slot.getItem().getItem() instanceof RecipeMemoryItem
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
        // The click handler repeats this while the result matches. The client's buffer can run ahead of the server's,
        // so predicting here flashes crafts in every free slot until the server's slot sync corrects it.
        if (player.level().isClientSide || !slot.mayPickup(player)) {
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

    /** Takes Remote Key Cards, blank or already linked here, but only from the block's owner. */
    private final class StampSlot extends SlotItemHandler {

        StampSlot(net.neoforged.neoforge.items.IItemHandler handler, int x, int y) {
            super(handler, 0, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!(stack.getItem() instanceof RemoteKeyCardItem) || !canManage() || !isActive()) {
                return false;
            }
            RemoteLink.Link link = RemoteLink.get(stack);
            return link == null || player.level().isClientSide || link.id().equals(terminal.linkAccess().id());
        }

        @Override
        public boolean mayPickup(Player who) {
            return canManage();
        }

        /**
         * The tablet keeps linking to the block itself, and cards are only handed out where a Request pipe is attached, from the settings panel.
         * Only the client knows whether that panel is showing, so the server can't require it or it would refuse every card.
         */
        @Override
        public boolean isActive() {
            return !remote && requestPipePos != null && (settingsOpen || !player.level().isClientSide);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (!player.level().isClientSide && hasItem()) {
                terminal.linkAccess().claim(player);
            }
        }
    }

    @Override
    public boolean drawsTabletPower() {
        return remote;
    }

    @Nullable
    @Override
    public net.minecraft.resources.ResourceKey<Level> remoteDimension() {
        return remote && terminal.getLevel() != null ? terminal.getLevel().dimension() : null;
    }

    @Override
    public boolean stillValid(Player player) {
        if (remote) {
            return !terminal.isRemoved() && dock.stillHolding(player) && TabletPower.online(player);
        }
        return stillValid(ContainerLevelAccess.create(terminal.getLevel(), terminal.getBlockPos()),
                player, terminal.getBlockState().getBlock());
    }
}
