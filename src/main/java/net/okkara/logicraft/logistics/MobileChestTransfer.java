package net.okkara.logicraft.logistics;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logicraft.item.MobileChestItem;
import net.okkara.logicraft.menu.MobileChestMenu;

import java.util.ArrayList;
import java.util.List;

/** Shift-clicking a Mobile Chest in the inventory while another container is open pours the chest's contents into that container. */
public final class MobileChestTransfer {

    private MobileChestTransfer() {
    }

    /** Returns true if the click was handled (the chest itself must then not be moved). */
    public static boolean quickMove(AbstractContainerMenu menu, int slotId, Player player) {
        if (slotId < 0 || slotId >= menu.slots.size() || menu instanceof MobileChestMenu) {
            return false;
        }
        Slot source = menu.slots.get(slotId);
        ItemStack chest = source.getItem();
        if (!(source.container instanceof Inventory) || !(chest.getItem() instanceof MobileChestItem item)) {
            return false;
        }
        List<Slot> targets = new ArrayList<>();
        for (Slot slot : menu.slots) {
            Container container = slot.container;
            if (!(container instanceof Inventory) && !(container instanceof CraftingContainer) && !(container instanceof ResultContainer)) {
                targets.add(slot);
            }
        }
        if (targets.isEmpty()) {
            return false;
        }
        if (player.level().isClientSide) {
            return true;
        }

        NonNullList<ItemStack> contents = NonNullList.withSize(item.size(), ItemStack.EMPTY);
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(contents);
        boolean changed = false;
        for (int i = 0; i < contents.size(); i++) {
            ItemStack stack = contents.get(i);
            if (!stack.isEmpty()) {
                int before = stack.getCount();
                insert(targets, stack);
                changed |= stack.getCount() != before;
            }
        }
        if (changed) {
            chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
            menu.broadcastChanges();
        }
        return true;
    }

    /** Moves as much of the chest's contents as fits into {@code handler}; the rest stays in the chest. */
    public static void pour(ItemStack chest, IItemHandler handler) {
        if (!(chest.getItem() instanceof MobileChestItem item)) {
            return;
        }
        NonNullList<ItemStack> contents = NonNullList.withSize(item.size(), ItemStack.EMPTY);
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(contents);
        boolean changed = false;
        for (int i = 0; i < contents.size(); i++) {
            ItemStack stack = contents.get(i);
            if (!stack.isEmpty()) {
                ItemStack left = ItemHandlerHelper.insertItem(handler, stack, false);
                changed |= left.getCount() != stack.getCount();
                contents.set(i, left);
            }
        }
        if (changed) {
            chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        }
    }

    private static void insert(List<Slot> targets, ItemStack stack) {
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (Slot slot : targets) {
                if (stack.isEmpty()) {
                    return;
                }
                ItemStack existing = slot.getItem();
                boolean merge = pass == 0;
                if (!slot.mayPlace(stack) || merge == existing.isEmpty() || merge && !ItemStack.isSameItemSameComponents(existing, stack)) {
                    continue;
                }
                int limit = Math.min(slot.getMaxStackSize(stack), stack.getMaxStackSize());
                if (existing.isEmpty()) {
                    slot.setByPlayer(stack.split(limit));
                } else {
                    int room = limit - existing.getCount();
                    if (room > 0) {
                        int moved = Math.min(room, stack.getCount());
                        existing.grow(moved);
                        stack.shrink(moved);
                        slot.setChanged();
                    }
                }
            }
        }
    }
}
