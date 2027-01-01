package net.okkara.logicraft.logistics;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.okkara.logicraft.item.MobileChestItem;

/** Pours a Mobile Chest's contents into an inventory (sneak + right-click on a block). */
public final class MobileChestTransfer {

    private MobileChestTransfer() {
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
}
