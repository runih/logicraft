package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;
import net.okkara.logicraft.blockentity.storage.VaultSort;
import net.okkara.logicraft.item.storage.StorageCardItem;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * A scrollable 9x6 window onto up to 864 vault slots. Only the visible 54 are real menu slots, so
 * scrolling just changes which vault slots they point at (the scroll row is sent as a menu button)
 * and a huge vault costs no more to keep in sync than a double chest.
 *
 * <p>On the client there is no vault behind the window: its slots keep whatever the server last sent.
 */
public class StorageVaultMenu extends AbstractContainerMenu {

    public static final int COLUMNS = 9;
    public static final int VISIBLE_ROWS = 6;
    public static final int VIEW_X = 8;
    public static final int VIEW_Y = 18;
    public static final int CARD_X = 8;
    public static final int CARD_Y = 130;
    public static final int INVENTORY_Y = 158;
    public static final int MAX_QUERY_LENGTH = 32;
    /** Menu button ids from here up apply a {@link VaultSort} (the mode is the offset); lower ids are scroll rows. */
    public static final int SORT_BUTTON_BASE = 1000;

    private static final int VIEW_SLOTS = COLUMNS * VISIBLE_ROWS;
    private static final int CARD_SLOT = VIEW_SLOTS;
    protected static final int PLAYER_START = CARD_SLOT + 1;
    protected static final int PLAYER_SLOTS = 36;
    private static final int DATA_TIER = 0;
    private static final int DATA_USED = 1;

    @Nullable
    private StorageVaultBlockEntity vault;
    private final ContainerData data;
    private final ViewContainer view;
    private final ContainerLevelAccess access;
    private int scrollRow;
    private String[] filterTokens = new String[0];
    @Nullable
    private int[] matches;
    private int matchesVersion;
    /** Client side only: how many vault slots the server says are visible (all of them, or just the search matches). */
    private int clientVisible;

    public StorageVaultMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(ModMenus.STORAGE_VAULT.get(), containerId, playerInventory, null, extraData.readBlockPos());
    }

    public StorageVaultMenu(int containerId, Inventory playerInventory, StorageVaultBlockEntity vault) {
        this(ModMenus.STORAGE_VAULT.get(), containerId, playerInventory, vault, vault.getBlockPos());
    }

    /** For variants of the window (the remote vault); {@code vault} is null on the client, and on a server when the vault is out of reach. */
    protected StorageVaultMenu(MenuType<?> type, int containerId, Inventory playerInventory, @Nullable StorageVaultBlockEntity vault, BlockPos pos) {
        super(type, containerId);
        this.vault = vault;
        this.data = new ContainerData() {
            private final int[] synced = new int[2];

            @Override
            public int get(int index) {
                StorageVaultBlockEntity current = StorageVaultMenu.this.vault;
                return current == null ? synced[index] : index == DATA_TIER ? current.tier() : current.usedSlots();
            }

            @Override
            public void set(int index, int value) {
                synced[index] = value;
            }

            @Override
            public int getCount() {
                return 2;
            }
        };
        this.access = ContainerLevelAccess.create(playerInventory.player.level(), pos);
        addDataSlots(data);
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return visibleCount();
            }

            @Override
            public void set(int value) {
                clientVisible = value;
            }
        });

        ViewContainer viewContainer = new ViewContainer();
        this.view = viewContainer;
        for (int i = 0; i < VIEW_SLOTS; i++) {
            addSlot(new ViewSlot(viewContainer, i, VIEW_X + (i % COLUMNS) * 18, VIEW_Y + (i / COLUMNS) * 18));
        }
        addSlot(new CardSlot(new CardContainer(), CARD_X, CARD_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, INVENTORY_Y + 58));
        }
    }

    /** Whether there is a vault to work on; false only for a remote window whose vault is out of reach. */
    public boolean online() {
        return true;
    }

    /** The vault behind the window; null on the client, and on a server when a remote vault is out of reach. */
    @Nullable
    protected StorageVaultBlockEntity vault() {
        return vault;
    }

    /** Server side: points the window at another vault (or none), back at the top of its contents. */
    protected void bindVault(@Nullable StorageVaultBlockEntity newVault) {
        vault = newVault;
        filterTokens = new String[0];
        matches = null;
        scrollRow = 0;
    }

    public int tier() {
        return data.get(DATA_TIER);
    }

    public int used() {
        return data.get(DATA_USED);
    }

    public int capacity() {
        return StorageCardItem.capacityOfTier(tier());
    }

    /** Whether the vault view takes this item from the player; a Remote Vault window refuses Logistics Tablets. */
    protected boolean acceptsItem(ItemStack stack) {
        return true;
    }

    /** Whether a Creative Card is in the vault, which makes the slots work differently (see {@link #creativeClick}). */
    public boolean creative() {
        return StorageCardItem.isCreative(tier());
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        boolean onView = slotId >= 0 && slotId < VIEW_SLOTS;
        if (onView && creative() && (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE
                || clickType == ClickType.SWAP || clickType == ClickType.THROW)) {
            // The server decides; the client just waits for the slots and cursor it sends back.
            if (vault != null) {
                creativeClick(slotId, button, clickType, player);
            }
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    /**
     * Clicks on the infinite slots of a Creative Card. The slot's stack is a stand-in for "endless", so it is never moved by the
     * normal click code: taking gives a copy, dropping an item on an empty slot makes it infinite, and Shift + right click clears it.
     */
    private void creativeClick(int slotId, int button, ClickType clickType, Player player) {
        int vaultSlot = view.vaultSlot(slotId);
        if (vaultSlot < 0) {
            return;
        }
        ItemStack held = vault.itemHandler().getStackInSlot(vaultSlot);
        ItemStack carried = getCarried();
        switch (clickType) {
            case PICKUP -> {
                if (carried.isEmpty()) {
                    if (!held.isEmpty()) {
                        int amount = button == 1 ? Math.max(1, held.getMaxStackSize() / 2) : held.getMaxStackSize();
                        setCarried(held.copyWithCount(amount));
                    }
                } else if (held.isEmpty()) {
                    if (acceptsItem(carried) && vault.creativeAccept(vaultSlot, carried)) {
                        if (button == 1 && carried.getCount() > 1) {
                            carried.shrink(1);
                        } else {
                            setCarried(ItemStack.EMPTY);
                        }
                    }
                } else if (ItemStack.isSameItemSameComponents(held, carried)) {
                    carried.setCount(carried.getMaxStackSize());
                }
            }
            case QUICK_MOVE -> {
                if (button == 1) {
                    vault.creativeClear(vaultSlot);
                } else if (!held.isEmpty()) {
                    moveItemStackTo(held.copyWithCount(held.getMaxStackSize()), PLAYER_START, slots.size(), true);
                }
            }
            case THROW -> {
                if (!held.isEmpty() && carried.isEmpty()) {
                    player.drop(held.copyWithCount(button == 1 ? held.getMaxStackSize() : 1), true);
                }
            }
            default -> {
            }
        }
    }
    /** Slots currently shown: the whole vault, or only those matching the search. */
    public int visibleCount() {
        if (vault == null) {
            return clientVisible;
        }
        return filterTokens.length == 0 ? capacity() : matches().length;
    }

    public int totalRows() {
        return (visibleCount() + COLUMNS - 1) / COLUMNS;
    }

    /** Server side: restricts the view to stacks matching {@code query}; "@mod" words match the mod id, others the name. */
    public void setFilter(String query) {
        String normalized = query.toLowerCase(Locale.ROOT).replace('_', ' ').trim();
        if (normalized.length() > MAX_QUERY_LENGTH) {
            normalized = normalized.substring(0, MAX_QUERY_LENGTH);
        }
        filterTokens = normalized.isEmpty() ? new String[0] : normalized.split("\\s+");
        matches = null;
        scrollRow = 0;
    }

    private int[] matches() {
        int version = vault.contentVersion();
        if (matches == null || version != matchesVersion) {
            matchesVersion = version;
            int capacity = capacity();
            int[] found = new int[capacity];
            int count = 0;
            for (int i = 0; i < capacity; i++) {
                ItemStack stack = vault.itemHandler().getStackInSlot(i);
                if (!stack.isEmpty() && matchesFilter(stack)) {
                    found[count++] = i;
                }
            }
            matches = java.util.Arrays.copyOf(found, count);
        }
        return matches;
    }

    private boolean matchesFilter(ItemStack stack) {
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath().replace('_', ' ');
        for (String token : filterTokens) {
            if (token.startsWith("@")) {
                if (!id.getNamespace().contains(token.substring(1))) {
                    return false;
                }
            } else if (!name.contains(token) && !path.contains(token)) {
                return false;
            }
        }
        return true;
    }

    public int maxScroll() {
        return Math.max(0, totalRows() - VISIBLE_ROWS);
    }

    public int scrollRow() {
        return scrollRow;
    }

    /** Clamps and applies a scroll position; returns whether it changed. */
    public boolean setScroll(int row) {
        int clamped = Math.max(0, Math.min(row, maxScroll()));
        if (clamped == scrollRow) {
            return false;
        }
        scrollRow = clamped;
        return true;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id >= SORT_BUTTON_BASE) {
            if (vault != null) {
                vault.sort(VaultSort.byIndex(id - SORT_BUTTON_BASE));
            }
            return true;
        }
        setScroll(id);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < PLAYER_START) {
            if (creative()) {
                return ItemStack.EMPTY;
            }
            if (!moveItemStackTo(stack, PLAYER_START, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (vault == null) {
                return ItemStack.EMPTY;
            }
            if (!(stack.getItem() instanceof StorageCardItem) && !acceptsItem(stack)) {
                return ItemStack.EMPTY;
            }
            if (stack.getItem() instanceof StorageCardItem && !slots.get(CARD_SLOT).hasItem() && slots.get(CARD_SLOT).mayPlace(stack)) {
                slots.get(CARD_SLOT).setByPlayer(stack.split(1));
            } else if (vault.creative()) {
                if (!vault.creativeAccept(stack)) {
                    return ItemStack.EMPTY;
                }
                stack.setCount(0);
            } else {
                // The handler may keep the instance it is given, so never hand it the live slot stack.
                ItemStack remainder = stack.copy();
                var handler = vault.itemHandler();
                for (int i = 0; i < handler.getSlots() && !remainder.isEmpty(); i++) {
                    remainder = handler.insertItem(i, remainder, false);
                }
                if (remainder.getCount() == stack.getCount()) {
                    return ItemStack.EMPTY;
                }
                stack.setCount(remainder.getCount());
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.STORAGE_VAULT.get());
    }

    /** The 54 visible cells; the client copy is a plain array filled in by server packets. */
    private final class ViewContainer implements Container {

        private final ItemStack[] local = new ItemStack[VIEW_SLOTS];

        ViewContainer() {
            java.util.Arrays.fill(local, ItemStack.EMPTY);
        }

        /** The vault slot behind a window cell, or -1 when there is none (past the card, or past the last search match). */
        int vaultSlot(int index) {
            int position = scrollRow * COLUMNS + index;
            if (vault == null) {
                return position;
            }
            if (filterTokens.length == 0) {
                return position < capacity() ? position : -1;
            }
            int[] found = matches();
            return position < found.length ? found[position] : -1;
        }

        boolean exists(int index) {
            return vaultSlot(index) >= 0;
        }

        @Override
        public int getContainerSize() {
            return VIEW_SLOTS;
        }

        @Override
        public boolean isEmpty() {
            return used() == 0;
        }

        @Override
        public ItemStack getItem(int index) {
            if (vault == null) {
                return local[index];
            }
            return exists(index) ? vault.itemHandler().getStackInSlot(vaultSlot(index)) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int index, int amount) {
            if (vault == null) {
                ItemStack taken = local[index].split(amount);
                return taken;
            }
            return exists(index) ? vault.itemHandler().extractItem(vaultSlot(index), amount, false) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            if (vault == null) {
                ItemStack old = local[index];
                local[index] = ItemStack.EMPTY;
                return old;
            }
            if (!exists(index)) {
                return ItemStack.EMPTY;
            }
            ItemStack old = vault.itemHandler().getStackInSlot(vaultSlot(index));
            vault.itemHandler().extractItem(vaultSlot(index), old.getCount(), false);
            return old;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            if (vault == null) {
                local[index] = stack;
            } else if (exists(index)) {
                ((net.neoforged.neoforge.items.IItemHandlerModifiable) vault.itemHandler()).setStackInSlot(vaultSlot(index), stack);
            }
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
        }
    }

    private final class ViewSlot extends Slot {

        private final int cell;

        ViewSlot(Container container, int cell, int x, int y) {
            super(container, cell, x, y);
            this.cell = cell;
        }

        @Override
        public boolean isActive() {
            return scrollRow * COLUMNS + cell < visibleCount();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive() && !creative() && acceptsItem(stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return isActive();
        }
    }

    /** The card in the vault: the server reads and writes it straight on the vault, the client keeps a local copy. */
    private final class CardContainer implements Container {

        private ItemStack local = ItemStack.EMPTY;

        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return getItem(0).isEmpty();
        }

        @Override
        public ItemStack getItem(int index) {
            return vault == null ? local : vault.card();
        }

        @Override
        public ItemStack removeItem(int index, int amount) {
            return removeItemNoUpdate(index);
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            ItemStack old = getItem(0);
            if (vault == null) {
                local = ItemStack.EMPTY;
            } else if (!old.isEmpty()) {
                vault.setCard(ItemStack.EMPTY);
            }
            return old;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            if (vault == null) {
                local = stack;
            } else {
                vault.setCard(stack);
            }
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            removeItemNoUpdate(0);
        }
    }

    private final class CardSlot extends Slot {

        CardSlot(Container container, int x, int y) {
            super(container, 0, x, y);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean isActive() {
            return online() && cardSlotAvailable();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive() && acceptsCard(stack);
        }
    }

    /** Whether the card slot takes {@code stack}; a Remote Vault window also takes a Key Card, which makes the vault a mirror. */
    protected boolean acceptsCard(ItemStack stack) {
        return stack.getItem() instanceof StorageCardItem;
    }

    /** Whether the card slot can be used at all; a Remote Chest window keeps it out of reach. */
    protected boolean cardSlotAvailable() {
        return true;
    }
}
