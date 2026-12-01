package net.okkara.logicraft.menu;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.blockentity.pipe.RoutingPipeBlockEntity;

/**
 * Shared menu for the pipes whose GUI is the Power Upgrade slot, one row of phantom filter slots,
 * a priority stepper and a single on/off toggle — {@link BasicPipeMenu} and {@link
 * RequestPipeMenu}. Slot order is fixed (upgrade, filters, player inventory), so the index
 * constants below are valid for every subclass. Filter slots only ever hold markers: clicking one
 * with an item in hand sets it to {@link #markerFor(ItemStack)}, clicking with an empty hand (or
 * shift-clicking it) clears it, and nothing is taken from or given to the player. Positions must
 * match {@code FilterRowPipeScreen}.
 */
public abstract class FilterRowPipeMenu extends RoutingPipeMenu {

    public static final int UPGRADE_SLOT = 0;
    public static final int FILTER_SLOTS_START = 1;

    private final int filterSlots;
    private final int playerInvStart;
    private final int hotbarEnd;

    protected FilterRowPipeMenu(MenuType<?> type, int containerId, Inventory playerInventory,
                                RoutingPipeBlockEntity pipeBlockEntity, ItemStackHandler filters) {
        super(type, containerId, pipeBlockEntity);
        this.filterSlots = filters.getSlots();
        this.playerInvStart = FILTER_SLOTS_START + filterSlots;
        this.hotbarEnd = playerInvStart + 36;
        addUpgradeSlot(152, 5);
        for (int i = 0; i < filterSlots; i++) {
            addSlot(new PhantomSlot(filters, i, 8 + i * 18, 25));
        }
        addPlayerInventory(playerInventory, 107);
    }

    public final int filterSlotCount() {
        return filterSlots;
    }

    /** The button id {@link #clickMenuButton} handles for the toggle. */
    public abstract int toggleButtonId();

    public abstract boolean toggleState();

    /** Pipes with a second switch return its button id here (and its state from {@link #secondToggleState}); -1 means none. */
    public int secondToggleButtonId() {
        return -1;
    }

    public boolean secondToggleState() {
        return false;
    }

    /** Same for a third switch, shown on the toggle row's left side. */
    public int thirdToggleButtonId() {
        return -1;
    }

    public boolean thirdToggleState() {
        return false;
    }

    /** What a filter slot is set to when marked with {@code held}. */
    protected abstract ItemStack markerFor(ItemStack held);

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < FILTER_SLOTS_START || slotId >= playerInvStart) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        if (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE) {
            ItemStack carried = getCarried();
            Slot slot = slots.get(slotId);
            if (clickType == ClickType.PICKUP && !carried.isEmpty()) {
                slot.set(markerFor(carried));
            } else {
                slot.set(ItemStack.EMPTY);
            }
        }
    }

    /**
     * Shift-clicking the Power Upgrade moves it to the player's inventory, same as every other
     * Routing-descendant menu. Shift-clicking an item from the player's inventory marks it in the
     * first free filter slot instead of moving it.
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index == UPGRADE_SLOT) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = slot.getItem();
            ItemStack original = stack.copy();
            if (!moveItemStackTo(stack, playerInvStart, hotbarEnd, true)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            return original;
        }
        if (index < playerInvStart || index >= hotbarEnd) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slots.get(index).getItem();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int firstFree = -1;
        for (int i = 0; i < filterSlots; i++) {
            ItemStack marked = slots.get(FILTER_SLOTS_START + i).getItem();
            if (marked.isEmpty()) {
                if (firstFree < 0) {
                    firstFree = i;
                }
            } else if (ItemStack.isSameItemSameComponents(marked, stack)) {
                return ItemStack.EMPTY;
            }
        }
        if (firstFree >= 0) {
            slots.get(FILTER_SLOTS_START + firstFree).set(markerFor(stack));
        }
        return ItemStack.EMPTY;
    }
}
