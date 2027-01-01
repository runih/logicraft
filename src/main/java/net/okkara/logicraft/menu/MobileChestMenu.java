package net.okkara.logicraft.menu;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.okkara.logicraft.item.MobileChestItem;
import net.okkara.logicraft.logistics.MobileChestFilters;
import net.okkara.logicraft.logistics.MobileChestLidSync;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.List;

/** An inventory of 3 rows (Mobile Chest) or 6 rows (Large Mobile Chest) stored on the chest item. */
public class MobileChestMenu extends AbstractContainerMenu implements DrawerMenu {

    public static final int FILTER_X = 182;
    public static final int FILTER_Y = 18;
    public static final int LOCK_X = 182;
    public static final int BUTTON_TOGGLE_LOCK = 0;
    public static final int BUTTON_TOGGLE_DRAWER = 1;
    public static final int BUTTON_TOGGLE_ENABLED = 2;

    private final int rows;
    private final int size;
    private final int filterCount;
    private final Player player;
    @Nullable
    private final InteractionHand hand;
    /** The chest stack this menu was opened on. Everything is saved to it directly, so moving it between slots can't send items to the wrong stack. */
    @Nullable
    private final ItemStack chest;
    private final SimpleContainer container;
    private final SimpleContainer filters = new SimpleContainer(MobileChestFilters.COUNT);
    /** While locked (the default each time the window opens) the filters can't be changed. */
    private final DataSlot unlocked = DataSlot.standalone();
    private final DataSlot drawerOpen = DataSlot.standalone();
    private final DataSlot enabled = DataSlot.standalone();
    private boolean drawerSlotsVisible = true;

    /** Client-side constructor; the server sends the slot contents. */
    public MobileChestMenu(int containerId, Inventory inventory, int rows) {
        this(containerId, inventory, rows, null);
    }

    public MobileChestMenu(int containerId, Inventory inventory, int rows, @Nullable InteractionHand hand) {
        super(ModMenus.MOBILE_CHEST.get(), containerId);
        this.rows = rows;
        this.size = rows * 9;
        this.filterCount = rows > 3 ? MobileChestFilters.COUNT : MobileChestFilters.SMALL_COUNT;
        this.container = new SimpleContainer(size);
        this.player = inventory.player;
        this.hand = hand;
        this.chest = hand == null ? null : player.getItemInHand(hand);

        if (hand != null && player instanceof ServerPlayer serverPlayer) {
            MobileChestLidSync.broadcast(serverPlayer, hand);
        }
        drawerOpen.set(chest == null || DrawerMenu.readOpen(chest) ? 1 : 0);
        enabled.set(chest == null || MobileChestFilters.isEnabled(chest) ? 1 : 0);
        if (chest != null) {
            NonNullList<ItemStack> saved = NonNullList.withSize(size, ItemStack.EMPTY);
            chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(saved);
            for (int i = 0; i < size; i++) {
                container.setItem(i, saved.get(i));
            }
            List<ItemStack> savedFilters = MobileChestFilters.read(chest, player.level().registryAccess());
            for (int i = 0; i < MobileChestFilters.COUNT; i++) {
                filters.setItem(i, savedFilters.get(i));
            }
        }

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(container, col + row * 9, 8 + col * 18, 18 + row * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return !(stack.getItem() instanceof MobileChestItem);
                    }
                });
            }
        }
        int selected = inventory.selected;
        int inventoryY = 30 + rows * 18;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, inventoryY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new HeldAwareSlot(inventory, col, 8 + col * 18, inventoryY + 58, hand == InteractionHand.MAIN_HAND && col == selected));
        }

        for (int i = 0; i < filterCount; i++) {
            addSlot(new Slot(filters, i, FILTER_X, FILTER_Y + i * 18) {
                @Override
                public boolean isActive() {
                    return drawerSlotsVisible;
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean mayPickup(Player player) {
                    return false;
                }
            });
        }

        addDataSlot(unlocked);
        addDataSlot(drawerOpen);
        addDataSlot(enabled);
        container.addListener(c -> save());
    }

    public int rows() {
        return rows;
    }

    public int filterCount() {
        return filterCount;
    }

    public int lockY() {
        return FILTER_Y + filterCount * 18 + 2;
    }

    public int filterSlotStart() {
        return size + 36;
    }

    private void save() {
        if (chest != null) {
            chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(container.getItems()));
        }
    }

    public boolean isUnlocked() {
        return unlocked.get() != 0;
    }

    public boolean isEnabled() {
        return enabled.get() != 0;
    }

    @Override
    public boolean isDrawerOpen() {
        return drawerOpen.get() != 0;
    }

    @Override
    public void setDrawerSlotsVisible(boolean visible) {
        drawerSlotsVisible = visible;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_LOCK) {
            unlocked.set(isUnlocked() ? 0 : 1);
            return true;
        }
        if (id == BUTTON_TOGGLE_ENABLED) {
            enabled.set(isEnabled() ? 0 : 1);
            if (chest != null) {
                MobileChestFilters.setEnabled(chest, isEnabled());
            }
            return true;
        }
        if (id == BUTTON_TOGGLE_DRAWER) {
            drawerOpen.set(isDrawerOpen() ? 0 : 1);
            if (chest != null) {
                DrawerMenu.writeOpen(chest, isDrawerOpen());
            }
            return true;
        }
        return false;
    }

    private void saveFilters() {
        if (chest != null) {
            MobileChestFilters.write(chest, filters.getItems(), player.level().registryAccess());
        }
    }

    /** Filter slots are ghost slots: an item on the cursor sets the filter, an empty cursor clears it. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= filterSlotStart() && slotId < filterSlotStart() + filterCount) {
            if (clickType == ClickType.PICKUP && isUnlocked()) {
                setFilter(slotId - filterSlotStart(), getCarried());
            }
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    private void setFilter(int index, ItemStack carried) {
        if (carried.isEmpty()) {
            filters.setItem(index, ItemStack.EMPTY);
        } else if (carried.getMaxStackSize() > 1 && !(carried.getItem() instanceof MobileChestItem)) {
            for (int i = 0; i < MobileChestFilters.COUNT; i++) {
                if (i != index && ItemStack.isSameItemSameComponents(filters.getItem(i), carried)) {
                    return;
                }
            }
            filters.setItem(index, carried.copyWithCount(1));
        } else {
            return;
        }
        saveFilters();
    }

    @Nullable
    public InteractionHand hand() {
        return hand;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (hand != null && player instanceof ServerPlayer serverPlayer) {
            MobileChestLidSync.broadcast(serverPlayer, null);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (chest == null) {
            return true;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i) == chest) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        if (index >= size + 36) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            copy = stack.copy();
            if (index < size) {
                if (!moveItemStackTo(stack, size, size + 36, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, 0, size, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return copy;
    }

    /** The hotbar slot holding the open chest can't be touched, so the chest can't be moved while it is open. */
    private static final class HeldAwareSlot extends Slot {
        private final boolean locked;

        HeldAwareSlot(Inventory inventory, int index, int x, int y, boolean locked) {
            super(inventory, index, x, y);
            this.locked = locked;
        }

        @Override
        public boolean mayPickup(Player player) {
            return !locked;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !locked;
        }
    }
}
